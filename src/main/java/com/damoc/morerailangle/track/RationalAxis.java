/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import com.mojang.serialization.Codec;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;

/** Supported primitive integer horizontal axes. */
public enum RationalAxis implements StringRepresentable {
  X2_Z1(2, 1),
  X1_Z2(1, 2),
  XN1_Z2(-1, 2),
  XN2_Z1(-2, 1),
  X3_Z1(3, 1),
  X1_Z3(1, 3),
  XN1_Z3(-1, 3),
  XN3_Z1(-3, 1),
  X4_Z3(4, 3),
  X3_Z4(3, 4),
  XN3_Z4(-3, 4),
  XN4_Z3(-4, 3),
  X6_Z1(6, 1),
  X1_Z6(1, 6),
  XN1_Z6(-1, 6),
  XN6_Z1(-6, 1);

  public static final Codec<RationalAxis> CODEC =
      StringRepresentable.fromEnum(RationalAxis::values);
  private static final RationalAxis[] CACHED_VALUES = values();

  private final int dx;
  private final int dz;
  private final String serializedName;

  RationalAxis(int dx, int dz) {
    this.dx = dx;
    this.dz = dz;
    serializedName = name().toLowerCase(Locale.ROOT);
  }

  public int lengthSquared() {
    return dx * dx + dz * dz;
  }

  public double length() {
    return Math.sqrt(lengthSquared());
  }

  public int cost() {
    return (int) Math.floor(length());
  }

  public int segments() {
    return (int) Math.ceil(length() / 0.6);
  }

  public static RationalAxis fromDirection(Vec3 direction) {
    if (direction == null) return null;
    double length = Math.hypot(direction.x, direction.z);
    if (length < 1e-9) return null;
    for (var axis : CACHED_VALUES)
      if (Math.abs(direction.x * axis.dz - direction.z * axis.dx) < 1e-7 * length) return axis;
    return null;
  }

  public int dx() {
    return dx;
  }

  public int dz() {
    return dz;
  }

  public Vec3 vector() {
    return new Vec3(dx, 0, dz);
  }

  public Vec3 unit(int sign) {
    double direction = sign < 0 ? -1 : 1;
    return new Vec3(direction * dx / length(), 0, direction * dz / length());
  }

  public BlockPos offset(BlockPos origin, int k, int y) {
    return new BlockPos(origin.getX() + k * dx, y, origin.getZ() + k * dz);
  }

  public RationalAxis rotate(Rotation rotation) {
    int newDx = dx;
    int newDz = dz;
    switch (rotation) {
      case CLOCKWISE_90 -> {
        newDx = -dz;
        newDz = dx;
      }
      case CLOCKWISE_180 -> {
        newDx = -dx;
        newDz = -dz;
      }
      case COUNTERCLOCKWISE_90 -> {
        newDx = dz;
        newDz = -dx;
      }
      default -> {}
    }
    return fromVector(newDx, newDz);
  }

  public RationalAxis mirror(Mirror mirror) {
    return switch (mirror) {
      case LEFT_RIGHT -> fromVector(dx, -dz);
      case FRONT_BACK -> fromVector(-dx, dz);
      default -> this;
    };
  }

  public static RationalAxis fromVector(int dx, int dz) {
    for (RationalAxis axis : values()) {
      if (axis.dx == dx && axis.dz == dz || axis.dx == -dx && axis.dz == -dz) {
        return axis;
      }
    }
    throw new IllegalArgumentException("Not a supported primitive axis: " + dx + ", " + dz);
  }

  @Override
  public String getSerializedName() {
    return serializedName;
  }
}
