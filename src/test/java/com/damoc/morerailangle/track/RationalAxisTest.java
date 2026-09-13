/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class RationalAxisTest {
  @Test
  void selectsAllThirtyTwoDirectedRationalAngles() {
    for (RationalAxis axis : RationalAxis.values()) {
      for (int sign : new int[] {-1, 1}) {
        TrackAngleResolver.Result result = TrackAngleResolver.resolve(axis.unit(sign));
        assertTrue(result.isRational());
        assertEquals(axis, result.rationalAxis());
        assertEquals(sign, result.sign());
        assertEquals(sign * axis.dx(), result.stepX());
        assertEquals(sign * axis.dz(), result.stepZ());
      }
    }
  }

  @Test
  void preservesCardinalAndDiagonalCreateAngles() {
    Vec3[] stockDirections = {
      new Vec3(1, 0, 0), new Vec3(1, 0, 1), new Vec3(0, 0, 1), new Vec3(-1, 0, 1),
      new Vec3(-1, 0, 0), new Vec3(-1, 0, -1), new Vec3(0, 0, -1), new Vec3(1, 0, -1)
    };
    for (Vec3 direction : stockDirections) {
      assertFalse(
          TrackAngleResolver.resolve(direction).isRational(), "Changed stock angle " + direction);
    }
  }

  @Test
  void exactBoundaryPrefersVanilla() {
    double boundary = Math.atan2(1, 6) / 2;
    Vec3 look = new Vec3(Math.cos(boundary), 0, Math.sin(boundary));
    assertFalse(TrackAngleResolver.resolve(look).isRational());
  }

  @Test
  void rationalSnapUsesDirectedPrimitiveGrid() {
    BlockPos start = new BlockPos(-31, 4, 17);
    for (RationalAxis axis : RationalAxis.values()) {
      for (int sign : new int[] {-1, 1}) {
        TrackAngleResolver.Result direction = TrackAngleResolver.resolve(axis.unit(sign));
        BlockPos exact = axis.offset(start, sign * 7, 9);
        TrackAngleResolver.Target target = TrackAngleResolver.snap(start, exact, direction);
        assertEquals(axis, target.axis());
        assertEquals(sign * 7, target.k());
        assertEquals(exact, target.position());
      }
    }
  }

  @Test
  void targetDisplacementDeterminesSignInsteadOfView() {
    TrackAngleResolver.Result direction = TrackAngleResolver.resolve(RationalAxis.X2_Z1.unit(1));
    TrackAngleResolver.Target target =
        TrackAngleResolver.snap(BlockPos.ZERO, new BlockPos(-2, 6, -1), direction);
    assertTrue(target.validLength());
    assertEquals(new BlockPos(-2, 6, -1), target.position());
  }

  @Test
  void zeroLengthRemainsInvalid() {
    var direction = TrackAngleResolver.resolve(RationalAxis.X2_Z1.unit(1));
    assertFalse(TrackAngleResolver.snap(BlockPos.ZERO, BlockPos.ZERO, direction).validLength());
  }

  @Test
  void physicalNodesMeetExactlyOnHalfGridInEveryDirection() {
    BlockPos start = new BlockPos(-31, 7, -17);
    for (var axis : RationalAxis.values())
      for (int sign : new int[] {-1, 1}) {
        for (int length : new int[] {1, 2, 3, 9}) {
          var target = axis.offset(start, sign * length, start.getY());
          assertEquals(sign * length, RationalTrackGeometry.primitiveCount(start, target, axis));
          for (int i = 0; i < length; i++) {
            var node = axis.offset(start, sign * i, start.getY());
            var next = axis.offset(start, sign * (i + 1), start.getY());
            var span = RationalTrackGeometry.span(axis, 3);
            Vec3 end = RationalTrackGeometry.modelEnd(node, axis, span, sign);
            assertEquals(
                0, end.distanceTo(RationalTrackGeometry.modelEnd(next, axis, span, -sign)), 1e-12);
            assertEquals(Math.rint(end.x * 2), end.x * 2, 1e-12);
            assertEquals(Math.rint(end.z * 2), end.z * 2, 1e-12);
            assertEquals(
                1,
                RationalTrackGeometry.port(node, axis, sign)
                    .distanceTo(RationalTrackGeometry.port(node, axis, -sign)),
                1e-12);
          }
        }
      }
  }

  @Test
  void rotatesAndMirrorsAsUnorientedAxes() {
    assertEquals(RationalAxis.XN1_Z2, RationalAxis.X2_Z1.rotate(Rotation.CLOCKWISE_90));
    assertEquals(RationalAxis.XN2_Z1, RationalAxis.X2_Z1.mirror(Mirror.FRONT_BACK));
    assertEquals(RationalAxis.XN2_Z1, RationalAxis.X2_Z1.mirror(Mirror.LEFT_RIGHT));
  }
}
