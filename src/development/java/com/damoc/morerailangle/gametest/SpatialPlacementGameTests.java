/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.gametest;

import com.damoc.morerailangle.track.spatial.SpatialPlane;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlock;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlockEntity;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackGraphHelper;
import com.simibubi.create.content.trains.graph.TrackGraphLocation;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackPropagator;
import com.simibubi.create.content.trains.track.TrackShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("morerailangle")
@PrefixGameTestTemplate(false)
public final class SpatialPlacementGameTests {
  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialPlace01")
  public static void survivalWallAndCeilingPlacementCrossingAndDrops(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos origin = h.absolutePos(new BlockPos(0, 120, 400));
    // Build a solid vertical wall backing at z + 1 and ceiling backing at y + 10.
    for (int x = 0; x <= 10; x++) {
      for (int y = 0; y <= 10; y++) {
        level.setBlockAndUpdate(origin.offset(x, y, 1), Blocks.SMOOTH_STONE.defaultBlockState());
      }
      level.setBlockAndUpdate(origin.offset(x, 10, 0), Blocks.SMOOTH_STONE.defaultBlockState());
    }
    var player = h.makeMockPlayer(GameType.SURVIVAL);
    player.setItemInHand(InteractionHand.MAIN_HAND, TrackMaterial.ANDESITE.asStack(64));

    // Place horizontal wall track facing NORTH at (0, 2, 0).
    player.setYRot(-90);
    player.setXRot(0);
    BlockPos wallStart = origin.offset(0, 2, 0);
    var res =
        player
            .getMainHandItem()
            .useOn(
                new UseOnContext(
                    player,
                    InteractionHand.MAIN_HAND,
                    new BlockHitResult(
                        Vec3.atCenterOf(origin.offset(0, 2, 1)),
                        Direction.NORTH,
                        origin.offset(0, 2, 1),
                        false)));
    h.assertTrue(res.consumesAction(), "Wall standalone placement failed");
    var startState = level.getBlockState(wallStart);
    h.assertTrue(
        startState.getBlock() instanceof SpatialTrackBlock
            && startState.getValue(SpatialTrackBlock.NORMAL) == Direction.NORTH
            && startState.getValue(TrackBlock.SHAPE) == TrackShape.XO,
        "Unexpected wall track state: " + startState);
    h.assertTrue(player.getMainHandItem().getCount() == 63, "Standalone wall track cost mismatch");

    // Select wallStart and connect straight horizontal run to (6, 2, 0).
    player
        .getMainHandItem()
        .useOn(
            new UseOnContext(
                player,
                InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(wallStart), Direction.NORTH, wallStart, false)));
    h.assertTrue(
        player.getMainHandItem().has(AllDataComponents.TRACK_CONNECTING_FROM),
        "Failed to select spatial wall track start");
    player
        .getMainHandItem()
        .useOn(
            new UseOnContext(
                player,
                InteractionHand.MAIN_HAND,
                new BlockHitResult(
                    Vec3.atCenterOf(origin.offset(6, 2, 1)),
                    Direction.NORTH,
                    origin.offset(6, 2, 1),
                    false)));
    h.assertTrue(
        level.getBlockState(origin.offset(3, 2, 0)).getBlock() instanceof SpatialTrackBlock,
        "Wall straight run midpoint missing");
    h.assertTrue(
        player.getMainHandItem().getCount() == 57,
        "Expected 6 track items consumed for straight extension, remaining="
            + player.getMainHandItem().getCount());

    // Place vertical wall track crossing (3, 2, 0) from (3, 0, 0) to (3, 5, 0).
    player.setYRot(0);
    player.setXRot(-90);
    player
        .getMainHandItem()
        .useOn(
            new UseOnContext(
                player,
                InteractionHand.MAIN_HAND,
                new BlockHitResult(
                    Vec3.atCenterOf(origin.offset(3, 0, 1)),
                    Direction.NORTH,
                    origin.offset(3, 0, 1),
                    false)));
    BlockPos vertStart = origin.offset(3, 0, 0);
    h.assertTrue(
        level.getBlockState(vertStart).getValue(TrackBlock.SHAPE) == TrackShape.ZO,
        "Vertical wall track did not resolve to ZO: " + level.getBlockState(vertStart));
    player
        .getMainHandItem()
        .useOn(
            new UseOnContext(
                player,
                InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(vertStart), Direction.NORTH, vertStart, false)));
    player
        .getMainHandItem()
        .useOn(
            new UseOnContext(
                player,
                InteractionHand.MAIN_HAND,
                new BlockHitResult(
                    Vec3.atCenterOf(origin.offset(3, 5, 1)),
                    Direction.NORTH,
                    origin.offset(3, 5, 1),
                    false)));
    var crossingState = level.getBlockState(origin.offset(3, 2, 0));
    h.assertTrue(
        crossingState.getValue(TrackBlock.SHAPE) == TrackShape.CR_O,
        "Expected in-plane wall crossing CR_O, got " + crossingState);
    h.assertTrue(
        level.getBlockEntity(origin.offset(3, 2, 0)) instanceof SpatialTrackBlockEntity sbe
            && sbe.lanes().size() == 2,
        "Expected 2 saved lanes on wall crossing");

    // Ceiling track placement facing DOWN at (2, 9, 0).
    player.setYRot(-90);
    player.setXRot(-45);
    player
        .getMainHandItem()
        .useOn(
            new UseOnContext(
                player,
                InteractionHand.MAIN_HAND,
                new BlockHitResult(
                    Vec3.atCenterOf(origin.offset(2, 10, 0)),
                    Direction.DOWN,
                    origin.offset(2, 10, 0),
                    false)));
    var ceilState = level.getBlockState(origin.offset(2, 9, 0));
    h.assertTrue(
        ceilState.getBlock() instanceof SpatialTrackBlock
            && ceilState.getValue(SpatialTrackBlock.NORMAL) == Direction.DOWN,
        "Expected ceiling DOWN spatial track, got " + ceilState);
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialPlace02")
  public static void wallCrossingRegistersSignalIntersectionWhileOverpassDoesNot(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos origin = h.absolutePos(new BlockPos(0, 120, 460));
    for (int x = 0; x <= 29; x++) {
      for (int y = 0; y <= 6; y++) {
        level.setBlockAndUpdate(origin.offset(x, y, 1), Blocks.SMOOTH_STONE.defaultBlockState());
        if (x <= 6) {
          level.setBlockAndUpdate(origin.offset(x, y, -4), Blocks.SMOOTH_STONE.defaultBlockState());
        }
        if (x >= 8 && x <= 14) {
          level.setBlockAndUpdate(origin.offset(x, y, -2), Blocks.SMOOTH_STONE.defaultBlockState());
        }
      }
    }
    var player = h.makeMockPlayer(GameType.CREATIVE);
    ItemStack stack = TrackMaterial.ANDESITE.asStack(64);
    player.setItemInHand(InteractionHand.MAIN_HAND, stack);

    // Helper placing a spatial track facing `face` against its backing block.
    var place =
        (java.util.function.BiConsumer<BlockPos, Direction>)
            (pos, face) ->
                stack.useOn(
                    new UseOnContext(
                        player,
                        InteractionHand.MAIN_HAND,
                        new BlockHitResult(
                            Vec3.atCenterOf(pos.relative(face.getOpposite())),
                            face,
                            pos.relative(face.getOpposite()),
                            false)));

    // Case 1: Grade-separated 4-block parallel walls (z = 0 NORTH vs z = -3 SOUTH).
    player.setYRot(-90);
    player.setXRot(0);
    place.accept(origin.offset(0, 3, 0), Direction.NORTH);
    stack.useOn(
        new UseOnContext(
            player,
            InteractionHand.MAIN_HAND,
            new BlockHitResult(
                Vec3.atCenterOf(origin.offset(0, 3, 0)),
                Direction.NORTH,
                origin.offset(0, 3, 0),
                false)));
    place.accept(origin.offset(6, 3, 0), Direction.NORTH);

    player.setYRot(0);
    player.setXRot(-90);
    place.accept(origin.offset(3, 0, -3), Direction.SOUTH);
    stack.useOn(
        new UseOnContext(
            player,
            InteractionHand.MAIN_HAND,
            new BlockHitResult(
                Vec3.atCenterOf(origin.offset(3, 0, -3)),
                Direction.SOUTH,
                origin.offset(3, 0, -3),
                false)));
    place.accept(origin.offset(3, 6, -3), Direction.SOUTH);

    TrackPropagator.onRailAdded(
        level, origin.offset(0, 3, 0), level.getBlockState(origin.offset(0, 3, 0)));
    TrackPropagator.onRailAdded(
        level, origin.offset(3, 0, -3), level.getBlockState(origin.offset(3, 0, -3)));

    TrackEdge eA = edgeAt(h, origin.offset(3, 3, 0), new Vec3(1, 0, 0));
    TrackEdge eB = edgeAt(h, origin.offset(3, 3, -3), new Vec3(0, -1, 0));
    h.assertTrue(
        eA.getIntersection(eA.node1, eA.node2, eB, eB.node1, eB.node2).isEmpty(),
        "Separated parallel walls must not report an intersection");

    // Case 2: Tight 2-block opposing 3D corridor conflict (z = 0 NORTH vs z = -1 SOUTH).
    player.setYRot(-90);
    player.setXRot(0);
    place.accept(origin.offset(8, 3, 0), Direction.NORTH);
    stack.useOn(
        new UseOnContext(
            player,
            InteractionHand.MAIN_HAND,
            new BlockHitResult(
                Vec3.atCenterOf(origin.offset(8, 3, 0)),
                Direction.NORTH,
                origin.offset(8, 3, 0),
                false)));
    place.accept(origin.offset(14, 3, 0), Direction.NORTH);

    player.setYRot(0);
    player.setXRot(-90);
    place.accept(origin.offset(11, 0, -1), Direction.SOUTH);
    stack.useOn(
        new UseOnContext(
            player,
            InteractionHand.MAIN_HAND,
            new BlockHitResult(
                Vec3.atCenterOf(origin.offset(11, 0, -1)),
                Direction.SOUTH,
                origin.offset(11, 0, -1),
                false)));
    place.accept(origin.offset(11, 6, -1), Direction.SOUTH);

    TrackPropagator.onRailAdded(
        level, origin.offset(8, 3, 0), level.getBlockState(origin.offset(8, 3, 0)));
    TrackPropagator.onRailAdded(
        level, origin.offset(11, 0, -1), level.getBlockState(origin.offset(11, 0, -1)));

    TrackEdge eNA = edgeAt(h, origin.offset(11, 3, 0), new Vec3(1, 0, 0));
    TrackEdge eNB = edgeAt(h, origin.offset(11, 3, -1), new Vec3(0, -1, 0));
    h.assertTrue(
        !eNA.getIntersection(eNA.node1, eNA.node2, eNB, eNB.node1, eNB.node2).isEmpty(),
        "Opposing tight corridor wall tracks must report a 3D signal intersection");
    h.assertTrue(
        !eNA.getEdgeData().getIntersections().isEmpty(),
        "Opposing tight corridor intersection must be registered on TrackEdge EdgeData");

    // Case 3: Same-wall non-node S-curve crossing a straight wall track (z = 0 NORTH, x = 16..28).
    player.setYRot(0);
    player.setXRot(-90);
    place.accept(origin.offset(22, 0, 0), Direction.NORTH);
    stack.useOn(
        new UseOnContext(
            player,
            InteractionHand.MAIN_HAND,
            new BlockHitResult(
                Vec3.atCenterOf(origin.offset(22, 0, 0)),
                Direction.NORTH,
                origin.offset(22, 0, 0),
                false)));
    place.accept(origin.offset(22, 6, 0), Direction.NORTH);

    BlockPos s1 = origin.offset(16, 2, 0);
    BlockPos s2 = origin.offset(28, 4, 0);
    player.setYRot(-90);
    player.setXRot(0);
    place.accept(s1, Direction.NORTH);
    place.accept(s2, Direction.NORTH);
    stack.useOn(
        new UseOnContext(
            player,
            InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(s1), Direction.NORTH, s1, false)));
    stack.useOn(
        new UseOnContext(
            player,
            InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(s2), Direction.NORTH, s2, false)));

    TrackPropagator.onRailAdded(
        level, origin.offset(22, 0, 0), level.getBlockState(origin.offset(22, 0, 0)));
    TrackPropagator.onRailAdded(level, s1, level.getBlockState(s1));

    TrackEdge eStraight = edgeAt(h, origin.offset(22, 3, 0), new Vec3(0, 1, 0));
    Vec3 sC = SpatialPlane.faceCenter(s1, Direction.NORTH).add(0.5, 0, 0);
    TrackGraph gC =
        Create.RAILWAYS.sided(level).getGraph(level, SpatialPlane.nodeLocation(sC).in(level));
    h.assertTrue(gC != null, "Expected same-wall S-curve TrackGraph");
    TrackEdge eCurve =
        gC
            .getConnectionsFrom(gC.locateNode(SpatialPlane.nodeLocation(sC).in(level)))
            .values()
            .stream()
            .filter(TrackEdge::isTurn)
            .findFirst()
            .orElseThrow();
    h.assertTrue(
        !eCurve
            .getIntersection(
                eCurve.node1, eCurve.node2, eStraight, eStraight.node1, eStraight.node2)
            .isEmpty(),
        "Same-wall non-node S-curve crossing straight must report a 3D signal intersection");
    h.assertTrue(
        !eCurve.getEdgeData().getIntersections().isEmpty(),
        "Same-wall S-curve intersection must be registered on TrackEdge EdgeData");
    h.succeed();
  }

  private static TrackEdge edgeAt(GameTestHelper h, BlockPos pos, Vec3 axis) {
    TrackGraphLocation loc =
        TrackGraphHelper.getGraphLocationAt(
            h.getLevel(), pos, Direction.AxisDirection.POSITIVE, axis);
    h.assertTrue(loc != null && loc.graph != null, "Expected TrackGraphLocation at " + pos);
    TrackEdge edge = loc.graph.getConnection(loc.edge.map(loc.graph::locateNode));
    h.assertTrue(edge != null, "Expected TrackEdge at " + pos);
    return edge;
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialPlace03")
  public static void signalAndStationTargetWallTracksWhileAssemblyIsBlocked(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos origin = h.absolutePos(new BlockPos(0, 120, 520));
    for (int x = 0; x <= 6; x++) {
      level.setBlockAndUpdate(origin.offset(x, 2, 1), Blocks.SMOOTH_STONE.defaultBlockState());
    }
    var player = h.makeMockPlayer(GameType.CREATIVE);
    ItemStack tracks = TrackMaterial.ANDESITE.asStack(64);
    player.setItemInHand(InteractionHand.MAIN_HAND, tracks);
    player.setYRot(-90);
    player.setXRot(0);
    tracks.useOn(
        new UseOnContext(
            player,
            InteractionHand.MAIN_HAND,
            new BlockHitResult(
                Vec3.atCenterOf(origin.offset(0, 2, 1)),
                Direction.NORTH,
                origin.offset(0, 2, 1),
                false)));
    tracks.useOn(
        new UseOnContext(
            player,
            InteractionHand.MAIN_HAND,
            new BlockHitResult(
                Vec3.atCenterOf(origin.offset(0, 2, 0)),
                Direction.NORTH,
                origin.offset(0, 2, 0),
                false)));
    tracks.useOn(
        new UseOnContext(
            player,
            InteractionHand.MAIN_HAND,
            new BlockHitResult(
                Vec3.atCenterOf(origin.offset(6, 2, 1)),
                Direction.NORTH,
                origin.offset(6, 2, 1),
                false)));

    BlockPos wallTrack = origin.offset(2, 2, 0);
    TrackPropagator.onRailAdded(level, wallTrack, level.getBlockState(wallTrack));

    // Attach station to the single-line wall track.
    ItemStack stationItem = AllBlocks.TRACK_STATION.asStack();
    player.setItemInHand(InteractionHand.MAIN_HAND, stationItem);
    var sel =
        stationItem.useOn(
            new UseOnContext(
                player,
                InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(wallTrack), Direction.NORTH, wallTrack, false)));
    h.assertTrue(sel.consumesAction(), "Station failed to target wall track");
    BlockPos stationBase = origin.offset(2, 0, 0);
    level.setBlockAndUpdate(stationBase, Blocks.SMOOTH_STONE.defaultBlockState());
    stationItem.useOn(
        new UseOnContext(
            player,
            InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(stationBase), Direction.UP, stationBase, false)));
    h.assertTrue(
        level.getBlockEntity(stationBase.above()) instanceof StationBlockEntity sbe
            && !sbe.enterAssemblyMode(null),
        "Assembly mode must be blocked on wall/ceiling spatial tracks");
    h.succeed();
  }
}
