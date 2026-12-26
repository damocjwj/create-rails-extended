/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.damoc.morerailangle.track.spatial.SpatialPlane;
import com.simibubi.create.content.trains.track.BezierConnection;
import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Center -> half-unit collar -> native primary Bezier -> collar -> center. Geometry is inferred
 * from native saved/networked data, never world lookups on moving trains.
 */
public final class CenteredCurve {
  // Values deliberately do not retain their weak keys (or a secondary referring to them).
  private static final Map<BezierConnection, Geometry> CACHE =
      Collections.synchronizedMap(new WeakHashMap<>());

  private CenteredCurve() {}

  public static boolean hasCollar(BezierConnection curve, boolean first) {
    if (curve == null) return false;
    Direction face = SpatialPlane.normalFromVector(curve.normals.get(first));
    if (face == null) return false;
    Vec3 localAxis = SpatialPlane.toLocalVector(face, curve.axes.get(first));
    if (RationalAxis.fromDirection(localAxis) == null) return false;
    return curve
            .starts
            .get(first)
            .distanceToSqr(
                SpatialPlane.corePort(curve.bePositions.get(first), face, curve.axes.get(first)))
        < 1e-10;
  }

  public static @Nullable TrackLane collarLane(BezierConnection curve, boolean first) {
    if (!hasCollar(curve, first)) return null;
    Direction face = SpatialPlane.normalFromVector(curve.normals.get(first));
    return face == null ? null : SpatialPlane.matchLane(face, curve.axes.get(first));
  }

  public static double collar(BezierConnection c, boolean first) {
    return hasCollar(c, first) ? RationalTrackGeometry.CORE_HALF_LENGTH : 0;
  }

  public static boolean active(BezierConnection c) {
    return hasCollar(c, true) || hasCollar(c, false);
  }

  public static Vec3 graphEnd(BezierConnection c, boolean first) {
    if (!hasCollar(c, first)) return c.starts.get(first);
    Direction face = SpatialPlane.normalFromVector(c.normals.get(first));
    return face == null
        ? Vec3.atBottomCenterOf(c.bePositions.get(first))
        : SpatialPlane.faceCenter(c.bePositions.get(first), face);
  }

  private static Geometry geometry(BezierConnection c) {
    return CACHE.computeIfAbsent(c, Geometry::new);
  }

  public static double length(BezierConnection c) {
    return geometry(c).length();
  }

  public static Vec3 position(BezierConnection c, double fraction) {
    var g = geometry(c);
    return g.position(Math.clamp(c.isPrimary() ? fraction : 1 - fraction, 0, 1) * g.length());
  }

  public static Vec3 normal(BezierConnection c, double fraction) {
    var g = geometry(c);
    double t =
        g.curveT(Math.clamp(c.isPrimary() ? fraction : 1 - fraction, 0, 1) * g.length() - g.first);
    if (SpatialCurves.isSpatial(c)) {
      return SpatialCurves.normal(c, c.isPrimary() ? t : 1.0 - t);
    }
    Vec3 tangent = g.derivative(t).normalize();
    Vec3 face =
        g.normal1.equals(g.normal2)
            ? g.normal1
            : net.createmod.catnip.math.VecHelper.slerp((float) t, g.normal1, g.normal2);
    return tangent.cross(face.cross(tangent).normalize());
  }

  private static final class Geometry {
    final Vec3 origin, end, control1, control2, axis1, axis2, center1, center2, normal1, normal2;
    final double first, last, curveLength;
    final double[] arc;

    Geometry(BezierConnection input) {
      // Match the curve that Create renders, including on secondary graph edges.
      BezierConnection c = input.isPrimary() ? input : input.secondary();
      origin = c.starts.getFirst();
      end = c.starts.getSecond().subtract(origin);
      axis1 = c.axes.getFirst().normalize();
      axis2 = c.axes.getSecond().normalize();
      double handle = c.getHandleLength();
      control1 = axis1.scale(handle);
      control2 = end.add(axis2.scale(handle));
      normal1 = c.normals.getFirst();
      normal2 = c.normals.getSecond();
      first = collar(c, true);
      last = collar(c, false);
      center1 = graphEnd(c, true);
      center2 = graphEnd(c, false);
      curveLength =
          c.getLength(); // Native pricing, segment target offsets and curve length stay compatible.
      int steps = Math.max(64, c.getSegmentCount() * 8);
      arc = new double[steps + 1];
      Vec3 previous = point(0);
      for (int i = 1; i <= steps; i++) {
        Vec3 p = point(i / (double) steps);
        arc[i] = arc[i - 1] + p.distanceTo(previous);
        previous = p;
      }
      double measured = arc[steps];
      for (int i = 1; i <= steps; i++) arc[i] = arc[i] / measured * curveLength;
    }

    double length() {
      return first + curveLength + last;
    }

    // Same native cubic and native control handles, evaluated locally in double precision:
    // world-space float weights otherwise lose sub-block accuracy millions of blocks from spawn.
    Vec3 point(double t) {
      double s = 1 - t;
      return origin
          .add(control1.scale(3 * s * s * t))
          .add(control2.scale(3 * s * t * t))
          .add(end.scale(t * t * t));
    }

    Vec3 derivative(double t) {
      double s = 1 - t;
      return control1
          .scale(3 * s * s)
          .add(control2.subtract(control1).scale(6 * s * t))
          .add(end.subtract(control2).scale(3 * t * t));
    }

    double curveT(double distance) {
      distance = Math.clamp(distance, 0, curveLength);
      int i = Arrays.binarySearch(arc, distance);
      if (i >= 0) return i / (double) (arc.length - 1);
      int hi = Math.clamp(-i - 1, 1, arc.length - 1), lo = hi - 1;
      return (lo + (distance - arc[lo]) / Math.max(1e-12, arc[hi] - arc[lo])) / (arc.length - 1);
    }

    Vec3 position(double distance) {
      if (first > 0 && distance <= first) return center1.add(axis1.scale(distance));
      distance -= first;
      if (distance <= curveLength) return point(curveT(distance));
      return center2.add(axis2.scale(length() - first - distance));
    }
  }
}
