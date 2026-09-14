/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.performance;

import com.damoc.morerailangle.mixin.PlacementInfoAccessor;
import com.damoc.morerailangle.track.*;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.trains.track.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

public final class PlanComparisons {
  /** Retain native geometry, but measure a new plan rather than an already placed, free chain. */
  public static void restoreStraightStart(Level level, TrackPlacement.PlacementInfo info) {
    var a = (PlacementInfoAccessor) (Object) info;
    if (a.morerailangle$getCurve() != null) throw new AssertionError("Expected straight fixture");
    var origin = a.morerailangle$getPos1();
    var state = level.getBlockState(origin);
    for (int i = 0; i < a.morerailangle$getEnd1Extent(); i++)
      level.removeBlock(
          origin.offset(BlockPos.containing(a.morerailangle$getAxis1().scale(i))), false);
    level.setBlockAndUpdate(origin, state);
  }

  public static void compare(Level level, TrackPlacement.PlacementInfo info) {
    var old = BaselinePlacementPlan.create(level, info);
    var plan = RationalPlacementPlan.create(level, info);
    old.captureCosts(level);
    plan.captureCosts(level);
    if (old.extraCost() != plan.extraCost()
        || old.validate(level) != plan.validate(level)
        || !old.failure().equals(plan.failure()))
      throw new AssertionError("Plan cost/validation changed");
    var a = (PlacementInfoAccessor) (Object) info;
    for (boolean first : new boolean[] {true, false}) {
      var axis =
          RationalAxis.fromDirection(
              first ? a.morerailangle$getAxis1() : a.morerailangle$getAxis2());
      if (axis == null) continue;
      var origin = first ? a.morerailangle$getPos1() : a.morerailangle$getPos2();
      for (int i = -32; i <= 32; i++) {
        var pos = axis.offset(origin, i, origin.getY());
        if (!old.spanAt(level, pos, axis).equals(plan.spanAt(level, pos, axis)))
          throw new AssertionError("Span differs at " + pos);
      }
      for (var pavement : List.of(Blocks.STONE, AllBlocks.METAL_GIRDER.get())) {
        Set<BlockPos> before = new LinkedHashSet<>(), after = new LinkedHashSet<>();
        int beforeCost =
            old.paveNodes(level, origin, axis, pavement, true, before, info.trackMaterial);
        int afterCost =
            plan.paveNodes(level, origin, axis, pavement, true, after, info.trackMaterial);
        if (beforeCost != afterCost
            || !before.equals(after)
            || !List.copyOf(before).equals(List.copyOf(after)))
          throw new AssertionError("Paving costs/cells/order differ");
      }
    }
    // A second capture must not accumulate costs, adjacency or direction bits.
    old.captureCosts(level);
    plan.captureCosts(level);
    if (old.extraCost() != plan.extraCost())
      throw new AssertionError("Recapture accumulated costs");
  }

  public static void measure(Level level, TrackPlacement.PlacementInfo info, String scene) {
    compare(level, info);
    var a = (PlacementInfoAccessor) (Object) info;
    var axis = RationalAxis.fromDirection(a.morerailangle$getAxis1());
    if (axis == null) return;
    for (int round = 0; round < 3; round++) {
      var before = new ArrayList<PerformanceMetrics.Sample>();
      var after = new ArrayList<PerformanceMetrics.Sample>();
      for (int i = 0; i < 600; i++) {
        // Alternate order to avoid always giving one implementation the warmer CPU/cache.
        for (int turn = 0; turn < 2; turn++) {
          boolean baseline = (i + turn) % 2 == 0;
          PerformanceMetrics.start();
          if (baseline) {
            var plan = BaselinePlacementPlan.create(level, info);
            plan.captureCosts(level);
            plan.validate(level);
            for (int n = -1; n <= 25; n++)
              plan.spanAt(
                  level,
                  axis.offset(a.morerailangle$getPos1(), n, a.morerailangle$getPos1().getY()),
                  axis);
          } else {
            var plan = RationalPlacementPlan.create(level, info);
            plan.captureCosts(level);
            plan.validate(level);
            for (int n = -1; n <= 25; n++)
              plan.spanAt(
                  level,
                  axis.offset(a.morerailangle$getPos1(), n, a.morerailangle$getPos1().getY()),
                  axis);
          }
          var sample = PerformanceMetrics.stop();
          if (i >= 400) (baseline ? before : after).add(sample);
        }
      }
      PerformanceMetrics.row(scene, "plan_baseline", round, before);
      PerformanceMetrics.row(scene, "plan_current", round, after);
    }
  }
}
