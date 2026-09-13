/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Selects between Create's stock horizontal axes and integer rational primitives. */
public final class TrackAngleResolver {
  private static final double EPSILON = 1.0e-9;
  private static final Axis[] VANILLA_AXES = {
    new Axis(1, 0), new Axis(1, 1), new Axis(0, 1), new Axis(-1, 1)
  };

  private static final java.util.List<Result> CANDIDATES = buildCandidates();

  public static java.util.List<Result> candidates() {
    return CANDIDATES;
  }

  private static java.util.List<Result> buildCandidates() {
    var values = new java.util.ArrayList<Result>();
    for (Axis axis : VANILLA_AXES) values.add(vanilla(axis, 1));
    for (RationalAxis axis : RationalAxis.values()) values.add(rational(axis, 1));
    values.sort(java.util.Comparator.comparingDouble(Result::axisAngleDegrees));
    return java.util.List.copyOf(values);
  }

  public static int indexOf(Vec3 axis) {
    var result = resolve(axis);
    var list = candidates();
    for (int i = 0; i < list.size(); i++)
      if (Math.abs(list.get(i).axisAngleDegrees() - result.axisAngleDegrees()) < 1e-7) return i;
    throw new IllegalArgumentException("Unknown axis");
  }

  private TrackAngleResolver() {}

  public static Result resolve(Vec3 look) {
    Vec3 horizontal = new Vec3(look.x, 0, look.z);
    if (horizontal.lengthSqr() <= EPSILON) {
      return vanilla(VANILLA_AXES[0], 1);
    }
    horizontal = horizontal.normalize();

    Axis bestVanilla = VANILLA_AXES[0];
    double bestVanillaAlignment = Double.NEGATIVE_INFINITY;
    for (Axis axis : VANILLA_AXES) {
      double alignment = Math.abs(horizontal.dot(axis.unit()));
      if (alignment > bestVanillaAlignment) {
        bestVanilla = axis;
        bestVanillaAlignment = alignment;
      }
    }

    RationalAxis bestRational = RationalAxis.X2_Z1;
    double bestRationalAlignment = Double.NEGATIVE_INFINITY;
    for (RationalAxis axis : RationalAxis.values()) {
      double alignment = Math.abs(horizontal.dot(axis.unit(1)));
      if (alignment > bestRationalAlignment) {
        bestRational = axis;
        bestRationalAlignment = alignment;
      }
    }

    // Exact boundaries deliberately retain Create's stock direction.
    if (bestRationalAlignment <= bestVanillaAlignment + EPSILON) {
      int sign = horizontal.dot(bestVanilla.unit()) < 0 ? -1 : 1;
      return vanilla(bestVanilla, sign);
    }
    int sign = horizontal.dot(bestRational.unit(1)) < 0 ? -1 : 1;
    return rational(bestRational, sign);
  }

  public static Target snap(BlockPos start, BlockPos rawTarget, Result result) {
    if (!result.isRational()) {
      throw new IllegalArgumentException("Cannot rational-snap a vanilla angle");
    }
    int deltaX = rawTarget.getX() - start.getX();
    int deltaZ = rawTarget.getZ() - start.getZ();
    // View chooses an unoriented axis; displacement chooses which way to extend it.
    int signedK =
        (int)
            Math.round(
                (deltaX * result.rationalAxis().dx() + deltaZ * result.rationalAxis().dz())
                    / (double) result.rationalAxis().lengthSquared());
    BlockPos target = result.rationalAxis().offset(start, signedK, rawTarget.getY());
    return new Target(result.rationalAxis(), signedK, target);
  }

  private static Result vanilla(Axis axis, int sign) {
    return new Result(Kind.VANILLA, null, sign, sign * axis.dx(), sign * axis.dz());
  }

  private static Result rational(RationalAxis axis, int sign) {
    return new Result(Kind.RATIONAL, axis, sign, sign * axis.dx(), sign * axis.dz());
  }

  public enum Kind {
    VANILLA,
    RATIONAL
  }

  public record Result(
      Kind kind, @Nullable RationalAxis rationalAxis, int sign, int stepX, int stepZ) {
    public boolean isRational() {
      return kind == Kind.RATIONAL;
    }

    public double axisAngleDegrees() {
      double angle = Math.toDegrees(Math.atan2(stepZ, stepX)) % 180;
      return angle < 0 ? angle + 180 : angle;
    }
  }

  public record Target(RationalAxis axis, int k, BlockPos position) {
    public boolean validLength() {
      return k != 0;
    }
  }

  private record Axis(int dx, int dz) {
    Vec3 unit() {
      double length = Math.hypot(dx, dz);
      return new Vec3(dx / length, 0, dz / length);
    }
  }
}
