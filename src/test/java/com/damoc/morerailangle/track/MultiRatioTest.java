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

import com.damoc.morerailangle.client.TrackAngleDisplay;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class MultiRatioTest {
  @Test
  void twentySortedAxesAndThirtyTwoRationalDirections() {
    var list = TrackAngleResolver.candidates();
    assertEquals(20, list.size());
    assertEquals(16, list.stream().filter(TrackAngleResolver.Result::isRational).count());
    for (int i = 0; i < 20; i++) {
      var c = list.get(i);
      assertEquals(i, TrackAngleResolver.indexOf(new Vec3(c.stepX(), 0, c.stepZ())));
      if (i > 0) assertTrue(c.axisAngleDegrees() > list.get(i - 1).axisAngleDegrees());
    }
  }

  @Test
  void perPrimitiveFloorCostAndLengthDependentDensity() {
    for (var axis : RationalAxis.values()) {
      int max = Math.max(Math.abs(axis.dx()), Math.abs(axis.dz()));
      int cost = max == 4 ? 5 : max;
      assertEquals(cost, axis.cost());
      assertEquals(axis.dx() * axis.dx() + axis.dz() * axis.dz(), axis.lengthSquared());
      assertEquals(1, axis.unit(1).length(), 1e-12);
      assertTrue(axis.length() / axis.segments() <= .6);
      assertTrue(axis.length() / (axis.segments() - 1) > .6);
      assertEquals(3 * cost, 3 * axis.cost());
    }
    assertNotEquals((int) Math.floor(5 * Math.sqrt(5)), 5 * RationalAxis.X2_Z1.cost());
  }

  @Test
  void allRotationsAndMirrorsRemainExact() {
    for (var axis : RationalAxis.values()) {
      assertEquals(axis, axis.rotate(Rotation.CLOCKWISE_90).rotate(Rotation.COUNTERCLOCKWISE_90));
      assertEquals(axis, axis.rotate(Rotation.CLOCKWISE_180));
      for (var mirror : Mirror.values()) assertEquals(axis, axis.mirror(mirror).mirror(mirror));
    }
  }

  @Test
  void everyStockBoundaryWinsTie() {
    var list = TrackAngleResolver.candidates();
    for (int i = 0; i < list.size(); i++)
      if (!list.get(i).isRational()) {
        double center = list.get(i).axisAngleDegrees();
        for (int sign : new int[] {-1, 1}) {
          double other = list.get(Math.floorMod(i + sign, 20)).axisAngleDegrees();
          if (sign < 0 && other > center) other -= 180;
          if (sign > 0 && other < center) other += 180;
          double mid = Math.toRadians((center + other) / 2);
          assertFalse(
              TrackAngleResolver.resolve(new Vec3(Math.cos(mid), 0, Math.sin(mid))).isRational());
        }
      }
  }

  @Test
  void zeroAndNegativeProjectionOnEveryAxis() {
    var start = new BlockPos(-61, 3, -87);
    for (var axis : RationalAxis.values()) {
      var candidate = TrackAngleResolver.resolve(axis.unit(1));
      assertFalse(TrackAngleResolver.snap(start, start, candidate).validLength());
      for (int k : new int[] {-7, -3, -1, 1, 3, 7}) {
        var end = axis.offset(start, k, 3);
        assertEquals(k, TrackAngleResolver.snap(start, end, candidate).k());
        assertEquals(end, TrackAngleResolver.snap(start, end, candidate).position());
      }
    }
  }

  @Test
  void exactRatioSurvivesNormalizedComponents() {
    assertEquals("ΔX:ΔZ = +3:+4", TrackAngleDisplay.of(RationalAxis.X3_Z4.unit(1)).ratio());
    assertEquals("53.130°", TrackAngleDisplay.of(RationalAxis.X3_Z4.unit(1)).angle());
    assertEquals("ΔX:ΔZ = -1:-6", TrackAngleDisplay.of(RationalAxis.X1_Z6.unit(-1)).ratio());
  }

  @Test
  void orientedFootprintNotBoundingRectangle() {
    for (var axis : RationalAxis.values()) {
      assertTrue(RationalTrackGeometry.intersects(axis, new AABB(-.1, 0, -.1, .1, .2, .1)));
      assertFalse(RationalTrackGeometry.intersects(axis, new AABB(-10, -1, -10, 10, 0, 10)));
      double reach = RationalTrackGeometry.horizontalReach(axis);
      assertFalse(
          RationalTrackGeometry.intersects(
              axis, new AABB(reach + .1, 0, reach + .1, reach + .2, .2, reach + .2)));
      assertFalse(RationalTrackGeometry.overlaps(axis.vector(), axis.vector(), axis.vector()));
      assertTrue(
          RationalTrackGeometry.overlaps(axis.vector(), axis.vector().scale(.5), axis.vector()));
    }
    assertFalse(
        RationalTrackGeometry.intersects(RationalAxis.X4_Z3, new AABB(-2.5, 0, 2, -2.4, .2, 2.1)));
  }
}
