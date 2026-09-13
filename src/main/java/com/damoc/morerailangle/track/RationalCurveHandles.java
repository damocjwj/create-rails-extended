/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Order-independent handles for horizontal turns involving a rational axis. */
public final class RationalCurveHandles {
  private RationalCurveHandles() {}

  public record Fit(double radius, double handleLength) {}

  public static @Nullable Fit fit(Vec3 start, Vec3 end, Vec3 firstAxis, Vec3 secondAxis) {
    if (RationalAxis.fromDirection(firstAxis) == null
        && RationalAxis.fromDirection(secondAxis) == null) return null;
    if (Math.abs(start.y - end.y) > 1e-7
        || Math.abs(firstAxis.y) > 1e-8
        || Math.abs(secondAxis.y) > 1e-8)
      return null; // Native slopes and vertical smoothing are unchanged.

    Vec3 a = firstAxis.normalize(), b = secondAxis.normalize(), delta = end.subtract(start);
    double cross = cross(a, b);
    if (Math.abs(cross) < 1e-8) return null; // Keep Create's straight/S-curve branch.
    double firstDistance = cross(delta, b) / cross;
    double secondDistance = cross(delta, a) / cross;
    if (firstDistance <= 1e-8 || secondDistance <= 1e-8) return null;

    // a and b point INTO the curve. Chord and half-angle are invariant under endpoint reversal.
    // For equal tangent distances this is the usual circular-arc cubic, as used by Create.
    double sinHalf = Math.sqrt(Math.max(0, (1 + a.dot(b)) / 2));
    double cosHalf = Math.sqrt(Math.max(0, (1 - a.dot(b)) / 2));
    double factor = 4.0 / 3 * sinHalf / (1 + cosHalf);
    if (factor < 1e-8) return null;
    double handle = 2 * delta.length() / (3 * (1 + cosHalf));
    // Integer extents can leave unequal tangent distances. Keep both control points before
    // their common tangent intersection, instead of allowing the short side to overshoot it.
    handle = Math.min(handle, Math.min(firstDistance, secondDistance));
    if (!Double.isFinite(handle) || handle <= 1e-8) return null;
    // This is the construction radius, not a claim about the cubic's minimum local radius.
    return new Fit(handle / factor, handle);
  }

  private static double cross(Vec3 a, Vec3 b) {
    return a.x * b.z - a.z * b.x;
  }
}
