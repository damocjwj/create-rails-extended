/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.gametest;

import com.damoc.morerailangle.MoreRailAngle;
import com.damoc.morerailangle.development.performance.PlanComparisons;
import com.damoc.morerailangle.mixin.PlacementInfoAccessor;
import com.damoc.morerailangle.registry.MRAContent;
import com.damoc.morerailangle.track.*;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.trains.track.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(MoreRailAngle.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PerformanceRegressionGameTests {
  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "performancePlan",
      timeoutTicks = 400)
  public static void placementPlanMatchesBaseline(GameTestHelper h) {
    var level = h.getLevel();
    boolean previousDrops =
        level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOBLOCKDROPS);
    level
        .getGameRules()
        .getRule(net.minecraft.world.level.GameRules.RULE_DOBLOCKDROPS)
        .set(false, level.getServer());
    try {
      var origin = new BlockPos(-5000, 81, -5000);
      for (int x = (origin.getX() - 64) >> 4; x <= (origin.getX() + 64) >> 4; x++)
        for (int z = (origin.getZ() - 64) >> 4; z <= (origin.getZ() + 64) >> 4; z++)
          level.getChunk(x, z);
      var player = h.makeMockPlayer(GameType.CREATIVE);
      for (var axis : RationalAxis.values())
        for (int sign : new int[] {-1, 1})
          for (int count : new int[] {1, 4}) {
            for (int i = -4; i <= 4; i++)
              level.removeBlock(axis.offset(origin, i, origin.getY()), false);
            var state =
                MRAContent.RATIONAL_TRACK_ANCHOR
                    .get()
                    .defaultBlockState()
                    .setValue(RationalTrackBlock.AXIS, axis);
            level.setBlockAndUpdate(origin, state);
            var stack = TrackMaterial.ANDESITE.asStack();
            TrackBlockItem.select(level, origin, axis.unit(sign), stack);
            TrackPlacement.cached = null;
            var info =
                TrackPlacement.tryConnect(
                    level,
                    player,
                    axis.offset(origin, sign * count, origin.getY()),
                    state,
                    stack,
                    false,
                    true);
            h.assertTrue(
                ((PlacementInfoAccessor) (Object) info).morerailangle$isValid(),
                "Invalid straight reference " + axis + "/" + sign + "/" + count);
            PlanComparisons.restoreStraightStart(level, info);
            PlanComparisons.compare(level, info);
            // Recheck against changed live state rather than trusting a stale phase snapshot.
            var blocked = axis.offset(origin, sign, origin.getY());
            level.setBlockAndUpdate(blocked, Blocks.STONE.defaultBlockState());
            PlanComparisons.compare(level, info);
            level.removeBlock(blocked, false);
            level.removeBlock(origin, false);
          }
      // Mixed curve extent, smoothing mode, pre-existing differently materialled neighbor.
      var axis = RationalAxis.X2_Z1;
      var state =
          MRAContent.RATIONAL_TRACK_ANCHOR
              .get()
              .defaultBlockState()
              .setValue(RationalTrackBlock.AXIS, axis);
      level.removeBlock(origin, false);
      level.setBlockAndUpdate(origin, state);
      var peer = origin.offset(-2, 0, -1);
      level.setBlockAndUpdate(peer, state);
      RationalTrackBlock.getAnchor(level, peer)
          .setBaseMaterial(TrackStyleGameTests.materials().getLast());
      for (boolean smooth : new boolean[] {false, true}) {
        var stack = TrackMaterial.ANDESITE.asStack();
        TrackBlockItem.select(level, origin, axis.unit(1), stack);
        TrackPlacement.cached = null;
        var info =
            TrackPlacement.tryConnect(
                level,
                player,
                origin.offset(10, 0, 20),
                AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, TrackShape.ZO),
                stack,
                false,
                smooth);
        h.assertTrue(
            ((PlacementInfoAccessor) (Object) info).morerailangle$isValid(),
            "Invalid turn reference");
        PlanComparisons.compare(level, info);
      }
      h.succeed();
    } finally {
      level
          .getGameRules()
          .getRule(net.minecraft.world.level.GameRules.RULE_DOBLOCKDROPS)
          .set(previousDrops, level.getServer());
    }
  }
}
