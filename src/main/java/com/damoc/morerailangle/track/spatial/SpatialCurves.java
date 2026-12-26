/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track.spatial;

import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.track.BezierConnection;
import java.util.Collections;
import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;
import net.createmod.catnip.data.Couple;
import net.minecraft.world.phys.Vec3;

/**
 * Reversal-symmetric rotation-minimizing frames (double reflection RMF + smoothstep end twist) and
 * local-normal curve iteration for spatial track connections. Ground curves (both normals world-UP)
 * bypass this class completely.
 */
public final class SpatialCurves {
  private static final double RAIL_OFFSET_Y = 3.0 / 16.0;
  private static final Map<BezierConnection, Table> TABLES =
      Collections.synchronizedMap(new WeakHashMap<>());

  public interface TwistRateHolder {
    double morerailangle$twistRateFirst();

    double morerailangle$twistRateSecond();

    void morerailangle$setTwistRates(double firstRate, double secondRate);
  }

  public record CurveMetrics(double totalArc, double totalTwist) {}

  private record Stamp(
      Vec3 s1,
      Vec3 s2,
      Vec3 a1,
      Vec3 a2,
      Vec3 n1,
      Vec3 n2,
      double handleLength,
      int segments,
      double twistRate1,
      double twistRate2) {
    static Stamp of(BezierConnection bc) {
      return new Stamp(
          bc.starts.getFirst(),
          bc.starts.getSecond(),
          bc.axes.getFirst(),
          bc.axes.getSecond(),
          bc.normals.getFirst(),
          bc.normals.getSecond(),
          bc.getHandleLength(),
          bc.getSegmentCount(),
          twistRateFirst(bc),
          twistRateSecond(bc));
    }
  }

  public static double twistRateFirst(BezierConnection bc) {
    return bc instanceof TwistRateHolder h ? h.morerailangle$twistRateFirst() : 0.0;
  }

  public static double twistRateSecond(BezierConnection bc) {
    return bc instanceof TwistRateHolder h ? h.morerailangle$twistRateSecond() : 0.0;
  }

  public static void setTwistRates(BezierConnection bc, double firstRate, double secondRate) {
    if (bc instanceof TwistRateHolder h) {
      h.morerailangle$setTwistRates(firstRate, secondRate);
    }
  }

  public static int estimateSegmentCount(
      Vec3 p0, Vec3 p1, Vec3 unitA0, Vec3 unitA1, double handleLength) {
    Vec3 c0 = p0.add(unitA0.scale(handleLength));
    Vec3 c1 = p1.add(unitA1.scale(handleLength));
    double len = 0.0;
    Vec3 prev = p0;
    for (int i = 1; i <= 16; i++) {
      Vec3 curr = bezier(p0, p1, c0, c1, i / 16.0);
      len += curr.distanceTo(prev);
      prev = curr;
    }
    return Math.max(1, (int) (len * 2.0));
  }

  public static CurveMetrics metrics(
      Vec3 s1, Vec3 s2, Vec3 a1, Vec3 a2, Vec3 n1, Vec3 n2, double handleLength, int segments) {
    Table t = new Table(new Stamp(s1, s2, a1, a2, n1, n2, handleLength, segments, 0.0, 0.0));
    return new CurveMetrics(t.totalArc, t.totalTwist);
  }

  public static Vec3 evaluateNormal(
      Vec3 s1,
      Vec3 s2,
      Vec3 a1,
      Vec3 a2,
      Vec3 n1,
      Vec3 n2,
      double handleLength,
      int segments,
      double t) {
    return evaluateNormal(s1, s2, a1, a2, n1, n2, handleLength, segments, 0.0, 0.0, t);
  }

  public static Vec3 evaluateNormal(
      Vec3 s1,
      Vec3 s2,
      Vec3 a1,
      Vec3 a2,
      Vec3 n1,
      Vec3 n2,
      double handleLength,
      int segments,
      double twistRate1,
      double twistRate2,
      double t) {
    return new Table(
            new Stamp(s1, s2, a1, a2, n1, n2, handleLength, segments, twistRate1, twistRate2))
        .evalNormal(t);
  }

  private static final class Table {
    final Stamp stamp;
    final boolean reversed;
    final Vec3 p0, p1, c0, c1;
    final Vec3[] r;
    final double[] arc;
    final double totalArc;
    final double totalTwist;
    final double m0;
    final double m1;

    Table(Stamp stamp) {
      this.stamp = stamp;
      int cmp = compareEndpoints(stamp.s1, stamp.a1, stamp.s2, stamp.a2);
      this.reversed = cmp > 0;
      this.p0 = reversed ? stamp.s2 : stamp.s1;
      this.p1 = reversed ? stamp.s1 : stamp.s2;
      Vec3 a0 = (reversed ? stamp.a2 : stamp.a1).normalize();
      Vec3 a1 = (reversed ? stamp.a1 : stamp.a2).normalize();
      Vec3 n0 = (reversed ? stamp.n2 : stamp.n1).normalize();
      Vec3 n1 = (reversed ? stamp.n1 : stamp.n2).normalize();
      double h = stamp.handleLength;
      this.c0 = p0.add(a0.scale(h));
      this.c1 = p1.add(a1.scale(h));

      int m = Math.max(64, stamp.segments * 4);
      Vec3[] x = new Vec3[m + 1];
      Vec3[] t = new Vec3[m + 1];
      this.r = new Vec3[m + 1];
      this.arc = new double[m + 1];

      for (int i = 0; i <= m; i++) {
        double u = i / (double) m;
        x[i] = bezier(p0, p1, c0, c1, u);
        Vec3 deriv = bezierDerivative(p0, p1, c0, c1, u);
        if (deriv.lengthSqr() < 1e-16) {
          t[i] = i > 0 ? t[i - 1] : a0;
        } else {
          t[i] = deriv.normalize();
        }
        if (i > 0) {
          arc[i] = arc[i - 1] + x[i].distanceTo(x[i - 1]);
        }
      }
      this.totalArc = Math.max(arc[m], 1e-12);

      // Seed initial reference normal orthogonal to starting tangent.
      r[0] = projectOrthogonal(n0, t[0]);
      // Wang et al. double reflection RMF propagation.
      for (int i = 0; i < m; i++) {
        Vec3 v1 = x[i + 1].subtract(x[i]);
        double c1Len = v1.lengthSqr();
        Vec3 rL;
        Vec3 tL;
        if (c1Len < 1e-16) {
          rL = r[i];
          tL = t[i];
        } else {
          double rDot = 2.0 * v1.dot(r[i]) / c1Len;
          double tDot = 2.0 * v1.dot(t[i]) / c1Len;
          rL = r[i].subtract(v1.scale(rDot));
          tL = t[i].subtract(v1.scale(tDot));
        }
        Vec3 v2 = t[i + 1].subtract(tL);
        double c2Len = v2.lengthSqr();
        Vec3 nextR = c2Len < 1e-16 ? rL : rL.subtract(v2.scale(2.0 * v2.dot(rL) / c2Len));
        r[i + 1] = projectOrthogonal(nextR, t[i + 1]);
      }

      Vec3 nEnd = projectOrthogonal(n1, t[m]);
      double sinTwist = r[m].cross(nEnd).dot(t[m]);
      double cosTwist = Math.clamp(r[m].dot(nEnd), -1.0, 1.0);
      this.totalTwist = Math.atan2(sinTwist, cosTwist);
      double rate0 = reversed ? stamp.twistRate2 : stamp.twistRate1;
      double rate1 = reversed ? stamp.twistRate1 : stamp.twistRate2;
      this.m0 = rate0 * this.totalArc;
      this.m1 = rate1 * this.totalArc;
    }

    Vec3 evalNormal(double tParam) {
      double clamped = Math.clamp(tParam, 0.0, 1.0);
      double u = reversed ? 1.0 - clamped : clamped;
      int m = r.length - 1;
      double scaled = u * m;
      int k = Math.min(m - 1, (int) Math.floor(scaled));
      double frac = scaled - k;

      Vec3 deriv = bezierDerivative(p0, p1, c0, c1, u);
      Vec3 tan = deriv.lengthSqr() < 1e-16 ? p1.subtract(p0).normalize() : deriv.normalize();
      Vec3 rInterp = r[k].scale(1.0 - frac).add(r[k + 1].scale(frac));
      Vec3 rOrtho = projectOrthogonal(rInterp, tan);

      double s = (arc[k] * (1.0 - frac) + arc[k + 1] * frac) / totalArc;
      double s2 = s * s;
      double s3 = s2 * s;
      double phi = (s3 - 2.0 * s2 + s) * m0 + (3.0 * s2 - 2.0 * s3) * totalTwist + (s3 - s2) * m1;
      return rOrtho.scale(Math.cos(phi)).add(tan.cross(rOrtho).scale(Math.sin(phi))).normalize();
    }
  }

  private SpatialCurves() {}

  public static boolean isWorldUp(Vec3 n) {
    return n != null && Math.abs(n.x) < 1e-6 && Math.abs(n.y - 1.0) < 1e-6 && Math.abs(n.z) < 1e-6;
  }

  public static boolean isSpatial(Couple<Vec3> normals) {
    return normals != null && (!isWorldUp(normals.getFirst()) || !isWorldUp(normals.getSecond()));
  }

  public static boolean isSpatial(BezierConnection bc) {
    if (bc == null) {
      return false;
    }
    if (isSpatial(bc.normals)) {
      return true;
    }
    return bc instanceof SpatialTrackSmoothing.CurveCostHolder holder
        && holder.morerailangle$paidTrackCost() >= 0;
  }

  public static boolean isSpatialEdge(TrackEdge edge) {
    if (edge == null || edge.isInterDimensional()) {
      return false;
    }
    if (edge.isTurn()) {
      return isSpatial(edge.getTurn());
    }
    return !isWorldUp(edge.node1.getNormal()) || !isWorldUp(edge.node2.getNormal());
  }

  public static Vec3 normal(BezierConnection bc, double t) {
    return table(bc).evalNormal(t);
  }

  public static double totalTwistRadians(BezierConnection bc) {
    return table(bc).totalTwist;
  }

  public static Vec3 position(BezierConnection bc, double t) {
    double u = Math.clamp(t, 0.0, 1.0);
    double h = bc.getHandleLength();
    Vec3 p0 = bc.starts.getFirst();
    Vec3 p1 = bc.starts.getSecond();
    Vec3 c0 = p0.add(bc.axes.getFirst().normalize().scale(h));
    Vec3 c1 = p1.add(bc.axes.getSecond().normalize().scale(h));
    return bezier(p0, p1, c0, c1, u);
  }

  public static Vec3 tangent(BezierConnection bc, double t) {
    double u = Math.clamp(t, 0.0, 1.0);
    double h = bc.getHandleLength();
    Vec3 p0 = bc.starts.getFirst();
    Vec3 p1 = bc.starts.getSecond();
    Vec3 c0 = p0.add(bc.axes.getFirst().normalize().scale(h));
    Vec3 c1 = p1.add(bc.axes.getSecond().normalize().scale(h));
    Vec3 d = bezierDerivative(p0, p1, c0, c1, u);
    return d.lengthSqr() < 1e-16 ? bc.axes.getFirst().normalize() : d.normalize();
  }

  public static double minimumRadius(BezierConnection bc) {
    return minimumRadius(
        bc.starts.getFirst(),
        bc.starts.getSecond(),
        bc.axes.getFirst().normalize(),
        bc.axes.getSecond().normalize(),
        bc.getHandleLength(),
        64);
  }

  public static double minimumRadius(
      Vec3 p0, Vec3 p1, Vec3 unitA0, Vec3 unitA1, double handleLength, int samples) {
    double c0x = p0.x + unitA0.x * handleLength;
    double c0y = p0.y + unitA0.y * handleLength;
    double c0z = p0.z + unitA0.z * handleLength;
    double c1x = p1.x + unitA1.x * handleLength;
    double c1y = p1.y + unitA1.y * handleLength;
    double c1z = p1.z + unitA1.z * handleLength;

    double d0x = c0x - p0.x;
    double d0y = c0y - p0.y;
    double d0z = c0z - p0.z;
    double d1x = c1x - c0x;
    double d1y = c1y - c0y;
    double d1z = c1z - c0z;
    double d2x = p1.x - c1x;
    double d2y = p1.y - c1y;
    double d2z = p1.z - c1z;

    double dd0x = c1x - 2.0 * c0x + p0.x;
    double dd0y = c1y - 2.0 * c0y + p0.y;
    double dd0z = c1z - 2.0 * c0z + p0.z;
    double dd1x = p1.x - 2.0 * c1x + c0x;
    double dd1y = p1.y - 2.0 * c1y + c0y;
    double dd1z = p1.z - 2.0 * c1z + c0z;

    double maxCurvature = 0.0;
    for (int i = 0; i <= samples; i++) {
      double u = i / (double) samples;
      double inv = 1.0 - u;
      double k0 = 3.0 * inv * inv;
      double k1 = 6.0 * inv * u;
      double k2 = 3.0 * u * u;
      double v1x = k0 * d0x + k1 * d1x + k2 * d2x;
      double v1y = k0 * d0y + k1 * d1y + k2 * d2y;
      double v1z = k0 * d0z + k1 * d1z + k2 * d2z;
      double speedSq = v1x * v1x + v1y * v1y + v1z * v1z;
      if (speedSq < 1e-18) {
        return 0.0;
      }
      double speed = Math.sqrt(speedSq);
      double a0 = 6.0 * inv;
      double a1 = 6.0 * u;
      double v2x = a0 * dd0x + a1 * dd1x;
      double v2y = a0 * dd0y + a1 * dd1y;
      double v2z = a0 * dd0z + a1 * dd1z;
      double cx = v1y * v2z - v1z * v2y;
      double cy = v1z * v2x - v1x * v2z;
      double cz = v1x * v2y - v1y * v2x;
      double crossLen = Math.sqrt(cx * cx + cy * cy + cz * cz);
      double kappa = crossLen / (speedSq * speed);
      if (kappa > maxCurvature) {
        maxCurvature = kappa;
      }
    }
    return maxCurvature < 1e-9 ? Double.POSITIVE_INFINITY : 1.0 / maxCurvature;
  }

  public static Iterator<BezierConnection.Segment> iterator(BezierConnection bc) {
    Vec3 beOrigin = Vec3.atLowerCornerOf(bc.bePositions.getFirst());
    double h = bc.getHandleLength();
    Vec3 p0 = bc.starts.getFirst();
    Vec3 p1 = bc.starts.getSecond();
    Vec3 c0 = p0.add(bc.axes.getFirst().normalize().scale(h));
    Vec3 c1 = p1.add(bc.axes.getSecond().normalize().scale(h));
    int count = bc.getSegmentCount();
    Table table = table(bc);
    return new Iterator<>() {
      private int index = -1;
      private final BezierConnection.Segment segment = new BezierConnection.Segment();

      @Override
      public boolean hasNext() {
        return index + 1 <= count;
      }

      @Override
      public BezierConnection.Segment next() {
        index++;
        double t = bc.getSegmentT(index);
        Vec3 worldPos = bezier(p0, p1, c0, c1, t);
        Vec3 deriv = bezierDerivative(p0, p1, c0, c1, t);
        Vec3 tangent =
            deriv.lengthSqr() < 1e-16 ? bc.axes.getFirst().normalize() : deriv.normalize();
        Vec3 faceNormal = table.evalNormal(t);
        segment.index = index;
        // Shift along the local rail normal instead of hardcoded world +Y so wall/ceiling joins
        // align exactly with rotated straight tracks.
        segment.position = worldPos.subtract(beOrigin).add(faceNormal.scale(RAIL_OFFSET_Y));
        segment.derivative = tangent;
        segment.faceNormal = faceNormal;
        segment.normal = faceNormal.cross(tangent).normalize();
        return segment;
      }
    };
  }

  public static Vec3 bezier(Vec3 p0, Vec3 p1, Vec3 c0, Vec3 c1, double u) {
    double inv = 1.0 - u;
    double b0 = inv * inv * inv;
    double b1 = 3.0 * inv * inv * u;
    double b2 = 3.0 * inv * u * u;
    double b3 = u * u * u;
    return new Vec3(
        b0 * p0.x + b1 * c0.x + b2 * c1.x + b3 * p1.x,
        b0 * p0.y + b1 * c0.y + b2 * c1.y + b3 * p1.y,
        b0 * p0.z + b1 * c0.z + b2 * c1.z + b3 * p1.z);
  }

  public static Vec3 bezierDerivative(Vec3 p0, Vec3 p1, Vec3 c0, Vec3 c1, double u) {
    double inv = 1.0 - u;
    double k0 = 3.0 * inv * inv;
    double k1 = 6.0 * inv * u;
    double k2 = 3.0 * u * u;
    return new Vec3(
        k0 * (c0.x - p0.x) + k1 * (c1.x - c0.x) + k2 * (p1.x - c1.x),
        k0 * (c0.y - p0.y) + k1 * (c1.y - c0.y) + k2 * (p1.y - c1.y),
        k0 * (c0.z - p0.z) + k1 * (c1.z - c0.z) + k2 * (p1.z - c1.z));
  }

  public static Vec3 bezierSecondDerivative(Vec3 p0, Vec3 p1, Vec3 c0, Vec3 c1, double u) {
    double inv = 1.0 - u;
    double k0 = 6.0 * inv;
    double k1 = 6.0 * u;
    return new Vec3(
        k0 * (c1.x - 2.0 * c0.x + p0.x) + k1 * (p1.x - 2.0 * c1.x + c0.x),
        k0 * (c1.y - 2.0 * c0.y + p0.y) + k1 * (p1.y - 2.0 * c1.y + c0.y),
        k0 * (c1.z - 2.0 * c0.z + p0.z) + k1 * (p1.z - 2.0 * c1.z + c0.z));
  }

  private static Table table(BezierConnection bc) {
    Stamp stamp = Stamp.of(bc);
    synchronized (TABLES) {
      Table cached = TABLES.get(bc);
      if (cached != null && cached.stamp.equals(stamp)) {
        return cached;
      }
      Table fresh = new Table(stamp);
      TABLES.put(bc, fresh);
      return fresh;
    }
  }

  private static Vec3 projectOrthogonal(Vec3 candidate, Vec3 unitTangent) {
    Vec3 ortho = candidate.subtract(unitTangent.scale(candidate.dot(unitTangent)));
    if (ortho.lengthSqr() < 1e-16) {
      Vec3 fallback = Math.abs(unitTangent.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
      ortho = fallback.subtract(unitTangent.scale(fallback.dot(unitTangent)));
    }
    return ortho.normalize();
  }

  public static int compareEndpoints(Vec3 s1, Vec3 a1, Vec3 s2, Vec3 a2) {
    int c;
    if ((c = compareQuantized(s1.x, s2.x)) != 0) return c;
    if ((c = compareQuantized(s1.y, s2.y)) != 0) return c;
    if ((c = compareQuantized(s1.z, s2.z)) != 0) return c;
    if ((c = compareQuantized(a1.x, a2.x)) != 0) return c;
    if ((c = compareQuantized(a1.y, a2.y)) != 0) return c;
    return compareQuantized(a1.z, a2.z);
  }

  private static int compareQuantized(double a, double b) {
    long qa = Math.round(a * 1e6);
    long qb = Math.round(b * 1e6);
    return Long.compare(qa, qb);
  }
}
