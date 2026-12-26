/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track.spatial;

import com.damoc.morerailangle.track.RationalCurveHandles;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Order-independent 3D cubic Bezier handle solver for wall, ceiling, and twisting curves. */
public final class SpatialCurveHandles {
  private static final ThreadLocal<Integer> SPATIAL_RESOLVE_DEPTH =
      ThreadLocal.withInitial(() -> 0);

  private SpatialCurveHandles() {}

  public static void enterSpatialResolve() {
    SPATIAL_RESOLVE_DEPTH.set(SPATIAL_RESOLVE_DEPTH.get() + 1);
  }

  public static void exitSpatialResolve() {
    int depth = SPATIAL_RESOLVE_DEPTH.get() - 1;
    if (depth <= 0) {
      SPATIAL_RESOLVE_DEPTH.remove();
    } else {
      SPATIAL_RESOLVE_DEPTH.set(depth);
    }
  }

  private static final double MIN_ARC_RADIUS = 5.5;
  private static final double INV_PHI = (Math.sqrt(5.0) - 1.0) / 2.0;

  public static @Nullable RationalCurveHandles.Fit fit(
      Vec3 start, Vec3 end, Vec3 axis1, Vec3 axis2) {
    if (SPATIAL_RESOLVE_DEPTH.get() <= 0
        && Math.abs(axis1.y) <= 1e-8
        && Math.abs(axis2.y) <= 1e-8) {
      return null;
    }
    return fitSpatial(start, end, axis1, axis2);
  }

  public static RationalCurveHandles.Fit fitSpatial(Vec3 start, Vec3 end, Vec3 axis1, Vec3 axis2) {
    if (start.distanceToSqr(end) < 1e-12
        || axis1.lengthSqr() < 1e-12
        || axis2.lengthSqr() < 1e-12) {
      return new RationalCurveHandles.Fit(0.0, 0.0);
    }
    Vec3 u1 = axis1.normalize();
    Vec3 u2 = axis2.normalize();
    boolean swap = SpatialCurves.compareEndpoints(start, u1, end, u2) > 0;
    Vec3 p0 = swap ? end : start;
    Vec3 p1 = swap ? start : end;
    Vec3 a0 = swap ? u2 : u1;
    Vec3 a1 = swap ? u1 : u2;

    Vec3 delta = p1.subtract(p0);
    double d = delta.length();
    Vec3 crossVec = a0.cross(a1);
    double crossLen = crossVec.length();
    double dot = Math.clamp(a0.dot(a1), -1.0, 1.0);

    // Exact perpendicular 180-degree spatial U-loop (inward axes point in the same direction).
    if (crossLen < 1e-4 && dot >= 0.0 && Math.abs(delta.dot(a0)) <= 1e-3 * d) {
      double radius = d / 2.0;
      double handle = (4.0 / 3.0) * radius;
      return new RationalCurveHandles.Fit(radius, handle);
    }

    // Exact coplanar circular-arc turn.
    if (crossLen >= 1e-4) {
      double denom = 1.0 - dot * dot;
      double pA = delta.dot(a0);
      double pB = -delta.dot(a1);
      double s0 = (pA + dot * pB) / denom;
      double s1 = (pB + dot * pA) / denom;
      double skew = Math.abs(delta.dot(crossVec)) / crossLen;
      // a0 and a1 point INTO the curve; for turn angle theta, cos(theta) = -a0.dot(a1).
      double sinHalf = Math.sqrt(Math.max(0.0, (1.0 + dot) / 2.0));
      double cosHalf = Math.sqrt(Math.max(0.0, (1.0 - dot) / 2.0));
      double factor = (4.0 / 3.0) * sinHalf / (1.0 + cosHalf);
      if (skew <= 1e-4 * d && s0 > 1e-5 && s1 > 1e-5 && factor > 1e-6) {
        double arcHandle = Math.min(2.0 * d / (3.0 * (1.0 + cosHalf)), Math.min(s0, s1));
        if (arcHandle >= 1.0
            && SpatialCurves.minimumRadius(p0, p1, a0, a1, arcHandle, 32) >= MIN_ARC_RADIUS) {
          return new RationalCurveHandles.Fit(arcHandle / factor, arcHandle);
        }
      }
    }

    // General 3D curvature-maximizing handle solver for skew, helical, outer-wrap, parallel-tangent
    // S-bends (including 0-degree helices), skewed U-turns, and collapsed-projection curves.
    double bestHandle = maximizeMinimumRadius(p0, p1, a0, a1, d);
    return new RationalCurveHandles.Fit(0.0, bestHandle);
  }

  private static double maximizeMinimumRadius(Vec3 p0, Vec3 p1, Vec3 a0, Vec3 a1, double d) {
    double hMin = Math.max(0.5, 0.18 * d);
    double hMax = Math.max(hMin + 0.25, 0.68 * d);
    int steps = 16;
    double step = (hMax - hMin) / steps;
    int bestK = 0;
    double bestR = -1.0;
    for (int k = 0; k <= steps; k++) {
      double h = hMin + step * k;
      double r = SpatialCurves.minimumRadius(p0, p1, a0, a1, h, 32);
      if (r > bestR) {
        bestR = r;
        bestK = k;
      }
    }
    double lo = hMin + step * Math.max(0, bestK - 1);
    double hi = hMin + step * Math.min(steps, bestK + 1);
    double c = hi - INV_PHI * (hi - lo);
    double e = lo + INV_PHI * (hi - lo);
    double rc = SpatialCurves.minimumRadius(p0, p1, a0, a1, c, 32);
    double re = SpatialCurves.minimumRadius(p0, p1, a0, a1, e, 32);
    for (int i = 0; i < 10; i++) {
      if (rc < re) {
        lo = c;
        c = e;
        rc = re;
        e = lo + INV_PHI * (hi - lo);
        re = SpatialCurves.minimumRadius(p0, p1, a0, a1, e, 32);
      } else {
        hi = e;
        e = c;
        re = rc;
        c = hi - INV_PHI * (hi - lo);
        rc = SpatialCurves.minimumRadius(p0, p1, a0, a1, c, 32);
      }
    }
    double bestH = rc >= re ? c : e;
    double finalR = Math.max(rc, re);
    if (bestR > finalR) {
      return hMin + step * bestK;
    }
    return bestH;
  }

  public record RayIntersection(double s1, double s2, double skew, boolean parallel) {}

  public static RayIntersection intersectRays(Vec3 start, Vec3 end, Vec3 axis1, Vec3 axis2) {
    Vec3 a = axis1.normalize();
    Vec3 b = axis2.normalize();
    Vec3 delta = end.subtract(start);
    Vec3 crossVec = a.cross(b);
    double crossLen = crossVec.length();
    if (crossLen < 1e-6) {
      return new RayIntersection(0.0, 0.0, delta.subtract(a.scale(delta.dot(a))).length(), true);
    }
    double dot = Math.clamp(a.dot(b), -1.0, 1.0);
    double denom = 1.0 - dot * dot;
    double p1 = delta.dot(a);
    double p2 = -delta.dot(b);
    double s1 = (p1 + dot * p2) / denom;
    double s2 = (p2 + dot * p1) / denom;
    double skew = Math.abs(delta.dot(crossVec)) / crossLen;
    return new RayIntersection(s1, s2, skew, false);
  }
}
