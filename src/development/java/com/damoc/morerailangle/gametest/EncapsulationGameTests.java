/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.gametest;

import com.damoc.morerailangle.registry.MRAContent;
import com.damoc.morerailangle.track.*;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.trains.track.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("morerailangle")
@PrefixGameTestTemplate(false)
public final class EncapsulationGameTests {
  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "encapsulation01")
  public static void queriesAreReadOnlyAndLinksRejectNonAdjacentNodes(GameTestHelper h) {
    var level = h.getLevel();
    var axis = RationalAxis.X2_Z1;
    var p = h.absolutePos(new BlockPos(0, 200, 240));
    var state =
        MRAContent.RATIONAL_TRACK_ANCHOR
            .get()
            .defaultBlockState()
            .setValue(RationalTrackBlock.AXIS, axis);
    for (int i = 0; i < 3; i++) level.setBlockAndUpdate(axis.offset(p, i, p.getY()), state);
    var a = RationalTrackBlock.getAnchor(level, p);
    var q = axis.offset(p, 1, p.getY());
    var b = RationalTrackBlock.getAnchor(level, q);
    var before = a.saveWithoutMetadata(level.registryAccess());
    for (int i = 0; i < 5; i++) {
      a.lanes();
      a.straightLinks();
      a.getBaseMaterial();
      a.hasAxis(axis);
    }
    h.assertTrue(
        before.equals(a.saveWithoutMetadata(level.registryAccess())),
        "Queries changed serialized data");
    boolean readOnly = false;
    try {
      a.straightLinks().put(q, TrackMaterial.ANDESITE);
    } catch (UnsupportedOperationException expected) {
      readOnly = true;
    }
    h.assertTrue(readOnly, "Straight links expose mutable state");
    boolean rejected = false;
    try {
      RationalStraightLinks.connect(level, p, axis.offset(p, 2, p.getY()), TrackMaterial.ANDESITE);
    } catch (IllegalArgumentException expected) {
      rejected = true;
    }
    h.assertTrue(rejected && a.straightLinks().isEmpty(), "Non-adjacent link mutated endpoints");
    RationalStraightLinks.connect(level, p, q, TrackMaterial.ANDESITE);
    h.assertTrue(
        a.straightLinks().get(q) == b.straightLinks().get(p), "Reciprocal material differs");
    RationalStraightLinks.connect(level, p, q, TrackMaterial.ANDESITE);
    h.assertTrue(
        a.straightLinks().size() == 1 && b.straightLinks().size() == 1,
        "Repeated connection duplicated links");
    var saved = a.saveWithFullMetadata(level.registryAccess());
    saved.remove("Lanes");
    var loaded =
        (RationalTrackBlockEntity)
            net.minecraft.world.level.block.entity.BlockEntity.loadStatic(
                p, state, saved, level.registryAccess());
    h.assertTrue(
        loaded != null && loaded.hasAxis(axis) && loaded.straightLinks().containsKey(q),
        "Legacy default lane was not initialized before link decoding");
    h.assertTrue(loaded.getBaseMaterial() == a.getBaseMaterial(), "Reload changed base material");
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "encapsulation02")
  public static void itemKeepsNativeJunctionStartGuard(GameTestHelper h) {
    var level = h.getLevel();
    var p = h.absolutePos(new BlockPos(0, 200, 280));
    var axis = RationalAxis.X2_Z1;
    level.setBlockAndUpdate(
        p,
        MRAContent.RATIONAL_TRACK_ANCHOR
            .get()
            .defaultBlockState()
            .setValue(RationalTrackBlock.AXIS, axis));
    var player = h.makeMockPlayer(GameType.SURVIVAL);
    player.setItemInHand(InteractionHand.MAIN_HAND, TrackMaterial.ANDESITE.asStack(16));
    var context =
        new UseOnContext(
            player,
            InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(p), Direction.UP, p, false));
    var item = player.getMainHandItem();
    item.getItem().useOn(context);
    h.assertTrue(
        item.has(AllDataComponents.TRACK_CONNECTING_FROM), "Single lane cannot be selected");
    item.remove(AllDataComponents.TRACK_CONNECTING_FROM);
    RationalTrackBlock.getAnchor(level, p)
        .addLane(TrackLane.of(RationalAxis.X1_Z2), TrackMaterial.ANDESITE);
    item.getItem().useOn(context);
    h.assertTrue(
        !item.has(AllDataComponents.TRACK_CONNECTING_FROM), "Junction bypasses native guard");
    h.assertTrue(item.getCount() == 16, "Selecting junction consumed material");
    h.succeed();
  }
}
