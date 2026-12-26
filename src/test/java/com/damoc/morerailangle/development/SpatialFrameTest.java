/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development;

import static org.junit.jupiter.api.Assertions.*;

import com.damoc.morerailangle.track.spatial.SpatialFrame;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class SpatialFrameTest {
  @Test
  void climbAndRollFramesHaveExactInverse() {
    for (int degree = 0; degree <= 360; degree++) {
      double a = Math.toRadians(degree);
      for (boolean roll : new boolean[] {false, true}) {
        Vec3 tangent = roll ? new Vec3(1, 0, 0) : new Vec3(Math.cos(a), Math.sin(a), 0);
        Vec3 normal =
            roll ? new Vec3(0, Math.cos(a), Math.sin(a)) : new Vec3(-Math.sin(a), Math.cos(a), 0);
        var frame = SpatialFrame.of(new Vec3(-128.5, 80, 192.5), tangent, normal);
        var point = new Vec3(-9.75, 3.25, -2.875);
        assertTrue(frame.toLocal(frame.toWorld(point)).distanceTo(point) < 1e-6);
        assertTrue(frame.rotate(new Vec3(1, 0, 0)).distanceTo(tangent) < 1e-12);
        assertTrue(frame.rotate(new Vec3(0, 1, 0)).distanceTo(normal) < 1e-12);
      }
    }
  }

  @Test
  void interpolationDoesNotFlipAtInversion() {
    SpatialFrame previous = null;
    for (int degree = 0; degree <= 360; degree++) {
      double a = Math.toRadians(degree);
      var next =
          SpatialFrame.of(Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(0, Math.cos(a), Math.sin(a)));
      if (previous != null) {
        var middle = previous.interpolate(next, .5);
        assertEquals(.5, Math.toDegrees(previous.angularDistance(middle)), 1e-9);
        assertEquals(.5, Math.toDegrees(middle.angularDistance(next)), 1e-9);
      }
      previous = next;
    }
  }

  @Test
  void invalidNormalsAreRejectedInsteadOfWorldUpFallback() {
    assertThrows(
        IllegalArgumentException.class,
        () -> SpatialFrame.of(Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(2, 0, 0)));
    assertThrows(
        IllegalArgumentException.class,
        () -> SpatialFrame.of(Vec3.ZERO, Vec3.ZERO, new Vec3(0, 1, 0)));
    assertThrows(
        IllegalArgumentException.class,
        () -> SpatialFrame.of(Vec3.ZERO, new Vec3(Double.NaN, 0, 0), new Vec3(0, 1, 0)));
  }

  @Test
  void rotatedBoundsCoverAllEightCorners() {
    var frame = SpatialFrame.of(new Vec3(-32, 80, 10), new Vec3(0, 1, 0), new Vec3(-1, 0, 0));
    var bounds = frame.bounds(new AABB(-6, 0, -1, 1, 4, 1));
    assertEquals(-36, bounds.minX, 1e-12);
    assertEquals(-32, bounds.maxX, 1e-12);
    assertEquals(74, bounds.minY, 1e-12);
    assertEquals(81, bounds.maxY, 1e-12);
  }

  @Test
  void localYawPreRotationAlignsAllFourCardinalAssemblyDirectionsToIdentity() {
    net.minecraft.core.Direction[] cardinals = {
      net.minecraft.core.Direction.EAST,
      net.minecraft.core.Direction.SOUTH,
      net.minecraft.core.Direction.WEST,
      net.minecraft.core.Direction.NORTH
    };
    Vec3[] basis = {new Vec3(1, 0, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1)};
    for (var travelDir : cardinals) {
      var assemblyDir = travelDir.getOpposite();
      float initialYaw = assemblyDir.getClockWise().toYRot();
      var frame =
          SpatialFrame.of(Vec3.ZERO, Vec3.atLowerCornerOf(travelDir.getNormal()), new Vec3(0, 1, 0))
              .withLocalYawDegrees(net.minecraft.util.Mth.wrapDegrees(initialYaw + 180.0f));
      for (Vec3 v : basis) {
        assertTrue(
            frame.rotate(v).distanceTo(v) < 1e-12,
            "Expected identity for travel dir "
                + travelDir
                + " (assemblyDir="
                + assemblyDir
                + ", initialYaw="
                + initialYaw
                + ") on "
                + v
                + ", got "
                + frame.rotate(v));
      }
    }
  }
}
