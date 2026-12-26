/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.gametest;

import com.damoc.morerailangle.development.spatial.SpatialHelixRoutes;
import com.damoc.morerailangle.registry.MRAContent;
import com.damoc.morerailangle.track.AngleLockState;
import com.damoc.morerailangle.track.RationalAxis;
import com.damoc.morerailangle.track.TrackAngleResolver;
import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.damoc.morerailangle.track.spatial.SpatialPlane;
import com.damoc.morerailangle.track.spatial.SpatialPose;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlock;
import com.damoc.morerailangle.track.spatial.SpatialTrackSmoothing;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackPropagator;
import com.simibubi.create.content.trains.track.TrackShape;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("morerailangle")
@PrefixGameTestTemplate(false)
public final class SpatialHelixGameTests {
  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialP4InnerHelix",
      timeoutTicks = 450)
  public static void interactiveRationalInnerHelixAndTwoCarriagePassengerTraversal(
      GameTestHelper h) {
    var level = h.getLevel();
    BlockPos origin = h.absolutePos(new BlockPos(0, 0, 820));
    var player = h.makeMockPlayer(GameType.SURVIVAL);
    player.setItemInHand(InteractionHand.MAIN_HAND, TrackMaterial.ANDESITE.asStack(64));
    // Give extra stacks in inventory for 4 helical curves + 5 nodes.
    player.getInventory().add(TrackMaterial.ANDESITE.asStack(64));
    player.getInventory().add(TrackMaterial.ANDESITE.asStack(64));

    SpatialHelixRoutes.HelixFixture fixture = SpatialHelixRoutes.buildInner(level, origin, player);
    assertHelixSmoothed(h, level, fixture);
    // Add a seat inside the front carriage volume before assembly.
    level.setBlockAndUpdate(
        new BlockPos(
            fixture.station().getBlockPos().getX() - 4, fixture.stagingY() + 3, fixture.stagingZ()),
        AllBlocks.SEATS.get(DyeColor.BLUE).getDefaultState());

    AtomicInteger phase = new AtomicInteger(0);
    AtomicInteger ticks = new AtomicInteger(0);
    AtomicBoolean seenNorth = new AtomicBoolean();
    AtomicBoolean seenDown = new AtomicBoolean();
    AtomicBoolean seenSouth = new AtomicBoolean();
    AtomicBoolean seenExitUp = new AtomicBoolean();
    AtomicReference<Train> trainRef = new AtomicReference<>();
    AtomicReference<Villager> passengerRef = new AtomicReference<>();

    h.onEachTick(
        () -> {
          int p = phase.get();
          if (p == 0) {
            if (ticks.incrementAndGet() >= 10) {
              Train train = SpatialHelixRoutes.assemble(level, fixture, "gt-inner-2to1");
              trainRef.set(train);
              phase.set(1);
            }
          } else if (p == 1) {
            Train train = trainRef.get();
            CarriageContraptionEntity cce = train.carriages.getFirst().anyAvailableEntity();
            if (cce != null) {
              Villager villager = EntityType.VILLAGER.create(level);
              villager.setPos(
                  fixture.station().getBlockPos().getX() - 4,
                  fixture.stagingY() + 4,
                  fixture.stagingZ());
              level.addFreshEntity(villager);
              cce.addSittingPassenger(villager, 0);
              passengerRef.set(villager);
              train.speed = train.targetSpeed = 0.5;
              phase.set(2);
            }
          } else if (p == 2) {
            Train train = trainRef.get();
            train.speed = train.targetSpeed = 0.5;
            h.assertTrue(!train.derailed && train.graph != null, "Inner helix train derailed");
            CarriageContraptionEntity cce = train.carriages.getFirst().anyAvailableEntity();
            SpatialPose pose = SpatialPose.active(cce);
            if (pose != null && pose.sample(1.0f) != null) {
              Vec3 up = pose.sample(1.0f).body().rotate(new Vec3(0, 1, 0));
              if (up.z < -0.75) seenNorth.set(true);
              if (up.y < -0.75) seenDown.set(true);
              if (up.z > 0.75) seenSouth.set(true);
              if (seenSouth.get() && up.y > 0.75) seenExitUp.set(true);
            }
            Villager passenger = passengerRef.get();
            h.assertTrue(
                passenger != null && passenger.getVehicle() == cce,
                "Passenger dropped off inner helix carriage");
            Vec3 lead = train.carriages.getFirst().getLeadingPoint().getPosition(train.graph);
            if (lead.x >= fixture.exitX() - 8) {
              h.assertTrue(
                  seenNorth.get() && seenDown.get() && seenSouth.get() && seenExitUp.get(),
                  "Inner helix train missed roll quadrant: N="
                      + seenNorth.get()
                      + " D="
                      + seenDown.get()
                      + " S="
                      + seenSouth.get()
                      + " exitU="
                      + seenExitUp.get());
              passenger.stopRiding();
              passenger.discard();
              train.carriages.forEach(
                  c -> {
                    var e = c.anyAvailableEntity();
                    if (e != null) e.discard();
                  });
              Create.RAILWAYS.removeTrain(train.id);
              phase.set(3);
              h.succeed();
            }
          }
        });
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialP4OuterHelix",
      timeoutTicks = 450)
  public static void interactiveRationalOuterGirderHelixAndTrainTraversal(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos origin = h.absolutePos(new BlockPos(0, 0, 960));
    var player = h.makeMockPlayer(GameType.SURVIVAL);
    player.setItemInHand(InteractionHand.MAIN_HAND, TrackMaterial.ANDESITE.asStack(64));
    player.getInventory().add(TrackMaterial.ANDESITE.asStack(64));
    player.getInventory().add(TrackMaterial.ANDESITE.asStack(64));
    player.getInventory().add(AllBlocks.METAL_GIRDER.asStack(64));
    player.getInventory().add(AllBlocks.METAL_GIRDER.asStack(64));

    SpatialHelixRoutes.HelixFixture fixture = SpatialHelixRoutes.buildOuter(level, origin, player);
    assertHelixSmoothed(h, level, fixture);
    for (int i = 0; i < fixture.curves().size(); i++) {
      h.assertTrue(
          fixture.curves().get(i).hasGirder,
          "Outer helix curve q" + i + " must have girder enabled");
    }
    int remainingGirders =
        player.getOffhandItem().getCount()
            + player.getInventory().items.stream()
                .filter(s -> AllBlocks.METAL_GIRDER.isIn(s))
                .mapToInt(s -> s.getCount())
                .sum();
    h.assertTrue(remainingGirders < 192, "Expected metal girders consumed for outer helix");

    AtomicInteger phase = new AtomicInteger(0);
    AtomicInteger ticks = new AtomicInteger(0);
    AtomicBoolean seenSouth = new AtomicBoolean();
    AtomicBoolean seenDown = new AtomicBoolean();
    AtomicBoolean seenNorth = new AtomicBoolean();
    AtomicBoolean seenExitUp = new AtomicBoolean();
    AtomicReference<Train> trainRef = new AtomicReference<>();

    h.onEachTick(
        () -> {
          int p = phase.get();
          if (p == 0) {
            if (ticks.incrementAndGet() >= 10) {
              trainRef.set(SpatialHelixRoutes.assemble(level, fixture, "gt-outer-4to3"));
              phase.set(1);
            }
          } else if (p == 1) {
            Train train = trainRef.get();
            train.speed = train.targetSpeed = 0.5;
            h.assertTrue(!train.derailed && train.graph != null, "Outer helix train derailed");
            CarriageContraptionEntity cce = train.carriages.getFirst().anyAvailableEntity();
            SpatialPose pose = SpatialPose.active(cce);
            if (pose != null && pose.sample(1.0f) != null) {
              Vec3 up = pose.sample(1.0f).body().rotate(new Vec3(0, 1, 0));
              if (up.z > 0.75) seenSouth.set(true);
              if (up.y < -0.75) seenDown.set(true);
              if (up.z < -0.75) seenNorth.set(true);
              if (seenNorth.get() && up.y > 0.75) seenExitUp.set(true);
            }
            Vec3 lead = train.carriages.getFirst().getLeadingPoint().getPosition(train.graph);
            if (lead.x >= fixture.exitX() - 8) {
              h.assertTrue(
                  seenSouth.get() && seenDown.get() && seenNorth.get() && seenExitUp.get(),
                  "Outer helix train missed roll quadrant: S="
                      + seenSouth.get()
                      + " D="
                      + seenDown.get()
                      + " N="
                      + seenNorth.get()
                      + " exitU="
                      + seenExitUp.get());
              train.carriages.forEach(
                  c -> {
                    var e = c.anyAvailableEntity();
                    if (e != null) e.discard();
                  });
              Create.RAILWAYS.removeTrain(train.id);
              phase.set(2);
              h.succeed();
            }
          }
        });
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialP4General",
      timeoutTicks = 200)
  public static void parallelZeroDegreeHelixOverhangWrapAndRotatedUpSpatialTrack(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos origin = h.absolutePos(new BlockPos(0, 120, 1080));
    var player = h.makeMockPlayer(GameType.SURVIVAL);
    player.setItemInHand(InteractionHand.MAIN_HAND, TrackMaterial.ANDESITE.asStack(64));
    player.getInventory().add(TrackMaterial.ANDESITE.asStack(64));
    player.setYRot(-90.0f);
    player.setXRot(0.0f);

    // 1. Parallel-axis 0-degree (XO) helical transition: UP -> NORTH -> DOWN.
    BlockPos z0 = origin.offset(0, 0, 0);
    BlockPos z1 = origin.offset(18, 12, 12);
    BlockPos z2 = origin.offset(36, 24, 0);
    level.setBlockAndUpdate(z0.below(), Blocks.SMOOTH_STONE.defaultBlockState());
    level.setBlockAndUpdate(z1.south(), Blocks.SMOOTH_STONE.defaultBlockState());
    level.setBlockAndUpdate(z2.above(), Blocks.SMOOTH_STONE.defaultBlockState());
    int xoLock = AngleLockState.SPATIAL_AXIS_OFFSET + TrackAngleResolver.indexOf(new Vec3(1, 0, 0));
    AngleLockState.accept(player, 1, InteractionHand.MAIN_HAND, xoLock);
    SpatialHelixRoutes.clickFace(player, z0, Direction.UP);
    SpatialHelixRoutes.clickFace(player, z1, Direction.NORTH);
    SpatialHelixRoutes.clickFace(player, z2, Direction.DOWN);
    SpatialHelixRoutes.clickBlock(player, z0, Direction.UP);
    SpatialHelixRoutes.clickBlock(player, z1, Direction.NORTH);
    h.assertTrue(
        !player.getMainHandItem().has(AllDataComponents.TRACK_CONNECTING_FROM),
        "0-deg UP->NORTH parallel-axis helix failed");
    SpatialHelixRoutes.clickBlock(player, z1, Direction.NORTH);
    SpatialHelixRoutes.clickBlock(player, z2, Direction.DOWN);
    h.assertTrue(
        !player.getMainHandItem().has(AllDataComponents.TRACK_CONNECTING_FROM),
        "0-deg NORTH->DOWN parallel-axis helix failed");
    BezierConnection zeroCurve =
        ((TrackBlockEntity) level.getBlockEntity(z0)).getConnections().get(z1);
    h.assertTrue(zeroCurve != null, "Missing 0-deg parallel-axis helical curve");
    double expectedZeroHandle =
        com.damoc.morerailangle.track.spatial.SpatialCurveHandles.fitSpatial(
                zeroCurve.starts.getFirst(),
                zeroCurve.starts.getSecond(),
                zeroCurve.axes.getFirst(),
                zeroCurve.axes.getSecond())
            .handleLength();
    h.assertTrue(
        Math.abs(zeroCurve.getHandleLength() - expectedZeroHandle) < 1e-6,
        "RationalCurveHandlesMixin bypassed parallel-XZ 0-deg curve: actual="
            + zeroCurve.getHandleLength()
            + " expected="
            + expectedZeroHandle);

    // 2. Outer overhang >90-degree U-wrap: UP -> DOWN wrapping around +Z edge.
    BlockPos oTop = origin.offset(0, 14, 30);
    BlockPos oBot = origin.offset(0, 0, 30);
    level.setBlockAndUpdate(oTop.below(), Blocks.SMOOTH_STONE.defaultBlockState());
    level.setBlockAndUpdate(oBot.above(), Blocks.SMOOTH_STONE.defaultBlockState());
    int zoLock = AngleLockState.SPATIAL_AXIS_OFFSET + TrackAngleResolver.indexOf(new Vec3(0, 0, 1));
    AngleLockState.accept(player, 2, InteractionHand.MAIN_HAND, zoLock);
    player.setYRot(0.0f); // look +Z
    SpatialHelixRoutes.clickFace(player, oTop, Direction.UP);
    SpatialHelixRoutes.clickFace(player, oBot, Direction.DOWN);
    SpatialHelixRoutes.clickBlock(player, oTop, Direction.UP);
    SpatialHelixRoutes.clickBlock(player, oBot, Direction.DOWN);
    h.assertTrue(
        !player.getMainHandItem().has(AllDataComponents.TRACK_CONNECTING_FROM),
        "Outer overhang UP->DOWN U-wrap failed");
    BezierConnection wrap =
        ((TrackBlockEntity) level.getBlockEntity(oTop)).getConnections().get(oBot);
    h.assertTrue(
        wrap != null && wrap.axes.getFirst().z * wrap.axes.getSecond().z > 0.5,
        "Outer overhang U-wrap inward axes must point toward the same overhang side");

    // 3. Connecting interactively from a wall SpatialTrackBlock onto a
    // SpatialTrackBlock(NORMAL=UP).
    BlockPos upSpatial = origin.offset(14, 0, 50);
    BlockPos wallSpatial = origin.offset(28, 12, 62);
    level.setBlockAndUpdate(upSpatial.below(), Blocks.SMOOTH_STONE.defaultBlockState());
    level.setBlockAndUpdate(wallSpatial.south(), Blocks.SMOOTH_STONE.defaultBlockState());
    level.setBlockAndUpdate(
        upSpatial,
        MRAContent.SPATIAL_TRACK_ANCHOR
            .get()
            .defaultBlockState()
            .setValue(SpatialTrackBlock.NORMAL, Direction.UP)
            .setValue(TrackBlock.SHAPE, TrackShape.XO)
            .setValue(SpatialTrackBlock.RATIONAL_LANE, RationalAxis.X2_Z1.ordinal() + 1)
            .setValue(TrackBlock.HAS_BE, true));
    int r21Lock =
        AngleLockState.SPATIAL_AXIS_OFFSET + TrackAngleResolver.indexOf(new Vec3(2, 0, 1));
    AngleLockState.accept(player, 3, InteractionHand.MAIN_HAND, r21Lock);
    player.setYRot(-90.0f);
    SpatialHelixRoutes.clickFace(player, wallSpatial, Direction.NORTH);
    SpatialHelixRoutes.clickBlock(player, wallSpatial, Direction.NORTH);
    SpatialHelixRoutes.clickBlock(player, upSpatial, Direction.UP);
    h.assertTrue(
        !player.getMainHandItem().has(AllDataComponents.TRACK_CONNECTING_FROM),
        "Wall -> SpatialTrackBlock(NORMAL=UP) connection failed");
    TrackPropagator.onRailAdded(level, wallSpatial, level.getBlockState(wallSpatial));
    TrackPropagator.onRailAdded(level, upSpatial, level.getBlockState(upSpatial));
    var manager = Create.RAILWAYS.sided(level);
    var locWall =
        com.damoc.morerailangle.track.LaneLocation.tag(
            SpatialPlane.nodeLocation(SpatialPlane.faceCenter(wallSpatial, Direction.NORTH))
                .in(level),
            com.damoc.morerailangle.track.TrackLane.of(RationalAxis.X2_Z1));
    var locUp =
        com.damoc.morerailangle.track.LaneLocation.tag(
            SpatialPlane.nodeLocation(SpatialPlane.faceCenter(upSpatial, Direction.UP)).in(level),
            com.damoc.morerailangle.track.TrackLane.of(RationalAxis.X2_Z1));
    h.assertTrue(
        manager.getGraph(level, locWall) != null
            && manager.getGraph(level, locWall) == manager.getGraph(level, locUp),
        "Wall and SpatialTrackBlock(NORMAL=UP) did not merge into the same TrackGraph");

    AngleLockState.clear(player);
    h.succeed();
  }

  private static void assertHelixSmoothed(
      GameTestHelper h,
      net.minecraft.server.level.ServerLevel level,
      SpatialHelixRoutes.HelixFixture fixture) {
    h.assertTrue(
        !SpatialTrackSmoothing.isCenterSmoothed(
            (TrackBlockEntity) level.getBlockEntity(fixture.nodes().get(0))),
        fixture.name() + " helix entry node p0 must stay flat");
    h.assertTrue(
        !SpatialTrackSmoothing.isCenterSmoothed(
            (TrackBlockEntity) level.getBlockEntity(fixture.nodes().get(4))),
        fixture.name() + " helix exit node p4 must stay flat");
    for (int i = 1; i <= 3; i++) {
      h.assertTrue(
          SpatialTrackSmoothing.isCenterSmoothed(
              (TrackBlockEntity) level.getBlockEntity(fixture.nodes().get(i))),
          fixture.name() + " helix interior node p" + i + " must be center-smoothed");
    }
    for (int i = 0; i < fixture.curves().size(); i++) {
      double minR = SpatialCurves.minimumRadius(fixture.curves().get(i));
      h.assertTrue(
          minR > 13.5,
          fixture.name() + " helix q" + i + " min radius too tight after smoothing: " + minR);
    }
  }
}
