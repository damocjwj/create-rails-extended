/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import com.simibubi.create.content.trains.graph.TrackEdge;
import java.util.*;
import net.minecraft.world.phys.Vec3;

/** Arc-distance intersections including collars. Native unmodified pairs never enter this path. */
public final class CenteredIntersections {
  // Values contain only immutable geometry, never their weak edge keys or owning graphs.
  private static final Map<TrackEdge, Samples> SAMPLES =
      Collections.synchronizedMap(new WeakHashMap<>());

  private record Stamp(
      Vec3 a,
      Vec3 b,
      Object p1,
      Object p2,
      Vec3 start1,
      Vec3 start2,
      Vec3 axis1,
      Vec3 axis2,
      Vec3 normal1,
      Vec3 normal2,
      boolean primary) {
    static Stamp of(TrackEdge edge) {
      var c = edge.getTurn();
      return new Stamp(
          edge.node1.getLocation().getLocation(),
          edge.node2.getLocation().getLocation(),
          c == null ? null : c.bePositions.getFirst(),
          c == null ? null : c.bePositions.getSecond(),
          c == null ? null : c.starts.getFirst(),
          c == null ? null : c.starts.getSecond(),
          c == null ? null : c.axes.getFirst(),
          c == null ? null : c.axes.getSecond(),
          c == null ? null : c.normals.getFirst(),
          c == null ? null : c.normals.getSecond(),
          c != null && c.isPrimary());
    }
  }

  private static final class Samples {
    final Stamp stamp;
    final Vec3[] points;
    final double length;
    final Integer[] byX, byZ;

    Samples(TrackEdge edge, Stamp stamp) {
      this.stamp = stamp;
      length = edge.getLength();
      int n = edge.isTurn() ? Math.max(1, (int) Math.ceil(length * 2)) : 1;
      points = new Vec3[n + 1];
      byX = new Integer[n];
      byZ = new Integer[n];
      for (int i = 0; i <= n; i++) points[i] = edge.getPosition(null, i / (double) n);
      for (int i = 0; i < n; i++) {
        byX[i] = i;
        byZ[i] = i;
      }
      Arrays.sort(byX, Comparator.comparingDouble(i -> Math.min(points[i].x, points[i + 1].x)));
      Arrays.sort(byZ, Comparator.comparingDouble(i -> Math.min(points[i].z, points[i + 1].z)));
    }
  }

  private static Samples samples(TrackEdge edge) {
    var stamp = Stamp.of(edge);
    synchronized (SAMPLES) {
      var old = SAMPLES.get(edge);
      if (old != null && old.stamp.equals(stamp)) return old;
      var next = new Samples(edge, stamp);
      SAMPLES.put(edge, next);
      return next;
    }
  }

  private CenteredIntersections() {}

  public static Collection<double[]> find(TrackEdge a, TrackEdge b) {
    var hits = new ArrayList<double[]>();
    if (a.isInterDimensional() || b.isInterDimensional()) return hits;
    // Endpoints suffice for the height/bounds rejection; do not construct arc samples for far
    // edges.
    Vec3 a0 = end(a, true), a1 = end(a, false), b0 = end(b, true), b1 = end(b, false);
    // Preserve Create's horizontal-crossing policy, not a new grade-separated crossing feature.
    if (Math.abs(a0.y - a1.y) > 1e-7
        || Math.abs(a0.y - b0.y) > 1e-7
        || Math.abs(b0.y - b1.y) > 1e-7) return hits;
    if (!bounds(a, a0, a1).intersects(bounds(b, b0, b1))) return hits;
    var sa = samples(a);
    var sb = samples(b);
    var av = sa.points;
    var bv = sb.points;
    int na = av.length - 1, nb = bv.length - 1;
    var area = bounds(a, a0, a1).minmax(bounds(b, b0, b1));
    boolean x = area.getXsize() >= area.getZsize();
    var order = x ? sb.byX : sb.byZ;
    for (int i = 0; i < na; i++)
      for (int j : order) {
        double lo = Math.min(component(av[i], x), component(av[i + 1], x)) - 2e-7;
        double hi = Math.max(component(av[i], x), component(av[i + 1], x)) + 2e-7;
        if (Math.min(component(bv[j], x), component(bv[j + 1], x)) > hi) break;
        if (Math.max(component(bv[j], x), component(bv[j + 1], x)) < lo) continue;
        if (Math.min(component(av[i], !x), component(av[i + 1], !x))
                > Math.max(component(bv[j], !x), component(bv[j + 1], !x)) + 2e-7
            || Math.min(component(bv[j], !x), component(bv[j + 1], !x))
                > Math.max(component(av[i], !x), component(av[i + 1], !x)) + 2e-7) continue;
        Vec3 p = av[i],
            q = bv[j],
            r = av[i + 1].subtract(p),
            s = bv[j + 1].subtract(q),
            d = q.subtract(p);
        double cross = r.x * s.z - r.z * s.x;
        if (Math.abs(cross) < 1e-10) continue;
        double t = (d.x * s.z - d.z * s.x) / cross, u = (d.x * r.z - d.z * r.x) / cross;
        if (t < 0 || t > 1 || u < 0 || u > 1) continue;
        double da = (i + t) / na * sa.length, db = (j + u) / nb * sb.length;
        if (hits.stream().noneMatch(h -> Math.abs(h[0] - da) < 1e-5 && Math.abs(h[1] - db) < 1e-5))
          hits.add(new double[] {da, db});
      }
    return hits;
  }

  private static double component(Vec3 v, boolean x) {
    return x ? v.x : v.z;
  }

  private static Vec3 end(TrackEdge edge, boolean first) {
    var c = edge.getTurn();
    if (c != null) return CenteredCurve.graphEnd(c, first);
    return (first ? edge.node1 : edge.node2).getLocation().getLocation();
  }

  private static net.minecraft.world.phys.AABB bounds(TrackEdge edge, Vec3 start, Vec3 end) {
    var bounds = new net.minecraft.world.phys.AABB(start, end);
    if (edge.isTurn()) bounds = bounds.minmax(edge.getTurn().getBounds());
    return bounds.inflate(1e-7);
  }
}
