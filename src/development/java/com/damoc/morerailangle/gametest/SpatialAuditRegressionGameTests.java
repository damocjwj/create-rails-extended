/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.gametest;

import com.damoc.morerailangle.development.spatial.SpatialTrainFixture;
import com.damoc.morerailangle.mixin.PlacementInfoAccessor;
import com.damoc.morerailangle.registry.MRAContent;
import com.damoc.morerailangle.schematic.TrackSchematicData;
import com.damoc.morerailangle.track.RationalAxis;
import com.damoc.morerailangle.track.RationalStraightLinks;
import com.damoc.morerailangle.track.RationalTrackBlock;
import com.damoc.morerailangle.track.TrackLane;
import com.damoc.morerailangle.track.TrackOverlay;
import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.damoc.morerailangle.track.spatial.SpatialPlane;
import com.damoc.morerailangle.track.spatial.SpatialPose;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlock;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlockEntity;
import com.damoc.morerailangle.track.spatial.SpatialTrackSmoothing;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.Create;
import com.simibubi.create.content.contraptions.StructureTransform;
import com.simibubi.create.content.contraptions.actors.trainControls.ControlsBlock;
import com.simibubi.create.content.contraptions.actors.trainControls.ControlsInputPacket;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.content.contraptions.sync.ContraptionInteractionPacket;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackGraphHelper;
import com.simibubi.create.content.trains.graph.TrackNode;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.BezierTrackPointLocation;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackBlockItem;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackPlacement;
import com.simibubi.create.content.trains.track.TrackPropagator;
import com.simibubi.create.content.trains.track.TrackShape;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("morerailangle")
@PrefixGameTestTemplate(false)
public final class SpatialAuditRegressionGameTests {
  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialAudit",
      timeoutTicks = 40)
  public static void verticalWallCurveSurvivesWriteSafeAndTransform(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos p0 = h.absolutePos(new BlockPos(0, 100, 1100));
    BlockPos p1 = p0.above(8);
    level.setBlockAndUpdate(p0.south(), Blocks.SMOOTH_STONE.defaultBlockState());
    level.setBlockAndUpdate(p1.south(), Blocks.SMOOTH_STONE.defaultBlockState());
    level.setBlockAndUpdate(
        p0,
        MRAContent.SPATIAL_TRACK_ANCHOR
            .get()
            .defaultBlockState()
            .setValue(SpatialTrackBlock.NORMAL, Direction.NORTH)
            .setValue(TrackBlock.SHAPE, TrackShape.ZO)
            .setValue(TrackBlock.HAS_BE, true));
    level.setBlockAndUpdate(
        p1,
        MRAContent.SPATIAL_TRACK_ANCHOR
            .get()
            .defaultBlockState()
            .setValue(SpatialTrackBlock.NORMAL, Direction.NORTH)
            .setValue(TrackBlock.SHAPE, TrackShape.ZO)
            .setValue(TrackBlock.HAS_BE, true));

    SpatialTrackBlockEntity be0 = SpatialTrackBlock.getAnchor(level, p0);
    SpatialTrackBlockEntity be1 = SpatialTrackBlock.getAnchor(level, p1);
    h.assertTrue(be0 != null && be1 != null, "Spatial track BEs missing");
    Vec3 upAxis = new Vec3(0, 1, 0);
    Vec3 downAxis = new Vec3(0, -1, 0);
    Vec3 northNormal = new Vec3(0, 0, -1);
    Vec3 s0 = SpatialPlane.faceCenter(p0, Direction.NORTH).add(upAxis.scale(0.5));
    Vec3 s1 = SpatialPlane.faceCenter(p1, Direction.NORTH).add(downAxis.scale(0.5));
    BezierConnection bc =
        new BezierConnection(
            Couple.create(p0, p1),
            Couple.create(s0, s1),
            Couple.create(upAxis, downAxis),
            Couple.create(northNormal, northNormal),
            true,
            false,
            TrackMaterial.ANDESITE);
    be0.addConnection(bc);
    be1.addConnection(bc.secondary());

    CompoundTag safeTag = new CompoundTag();
    be0.writeSafe(safeTag, level.registryAccess());
    ListTag savedCurves = safeTag.getList("Connections", 10);
    h.assertTrue(savedCurves.size() == 1, "Expected 1 curve in writeSafe NBT");
    BezierConnection restored = new BezierConnection(savedCurves.getCompound(0), p0);
    h.assertTrue(
        restored.axes.getFirst().length() > 0.999 && Math.abs(restored.axes.getFirst().y) > 0.999,
        "writeSafe flattened vertical wall curve axis: " + restored.axes.getFirst());

    be0.transform(
        be0,
        new StructureTransform(
            BlockPos.ZERO, Direction.Axis.Y, Rotation.CLOCKWISE_90, Mirror.NONE));
    BezierConnection transformed = be0.getConnections().values().iterator().next();
    h.assertTrue(
        transformed.axes.getFirst().length() > 0.999
            && Math.abs(transformed.axes.getFirst().y) > 0.999,
        "transform flattened vertical wall curve axis: " + transformed.axes.getFirst());
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialAudit",
      timeoutTicks = 40)
  public static void horizontalWallCurveResolvesBezierGraphLocation(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos p0 = h.absolutePos(new BlockPos(24, 100, 1100));
    BlockPos p1 = p0.offset(8, 0, 0);
    level.setBlockAndUpdate(p0.south(), Blocks.SMOOTH_STONE.defaultBlockState());
    level.setBlockAndUpdate(p1.south(), Blocks.SMOOTH_STONE.defaultBlockState());
    level.setBlockAndUpdate(
        p0,
        MRAContent.SPATIAL_TRACK_ANCHOR
            .get()
            .defaultBlockState()
            .setValue(SpatialTrackBlock.NORMAL, Direction.NORTH)
            .setValue(TrackBlock.SHAPE, TrackShape.XO)
            .setValue(TrackBlock.HAS_BE, true));
    level.setBlockAndUpdate(
        p1,
        MRAContent.SPATIAL_TRACK_ANCHOR
            .get()
            .defaultBlockState()
            .setValue(SpatialTrackBlock.NORMAL, Direction.NORTH)
            .setValue(TrackBlock.SHAPE, TrackShape.XO)
            .setValue(TrackBlock.HAS_BE, true));

    SpatialTrackBlockEntity be0 = SpatialTrackBlock.getAnchor(level, p0);
    SpatialTrackBlockEntity be1 = SpatialTrackBlock.getAnchor(level, p1);
    Vec3 east = new Vec3(1, 0, 0);
    Vec3 west = new Vec3(-1, 0, 0);
    Vec3 northNormal = new Vec3(0, 0, -1);
    Vec3 s0 = SpatialPlane.faceCenter(p0, Direction.NORTH).add(east.scale(0.5));
    Vec3 s1 = SpatialPlane.faceCenter(p1, Direction.NORTH).add(west.scale(0.5));
    BezierConnection bc =
        new BezierConnection(
            Couple.create(p0, p1),
            Couple.create(s0, s1),
            Couple.create(east, west),
            Couple.create(northNormal, northNormal),
            true,
            false,
            TrackMaterial.ANDESITE);
    be0.addConnection(bc);
    be1.addConnection(bc.secondary());
    TrackPropagator.onRailAdded(level, p0, level.getBlockState(p0));
    TrackPropagator.onRailAdded(level, p1, level.getBlockState(p1));

    var loc =
        TrackGraphHelper.getBezierGraphLocationAt(
            level, p0, Direction.AxisDirection.POSITIVE, new BezierTrackPointLocation(p1, 0));
    h.assertTrue(
        loc != null,
        "getBezierGraphLocationAt returned null on horizontal wall curve (yOffsetPixels=8)");
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialAudit",
      timeoutTicks = 40)
  public static void breakingCenteredStockRationalCrossingSplitsStockGraph(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos a = h.absolutePos(new BlockPos(48, 100, 1100));
    BlockPos b = a.east();
    BlockPos c = a.east(2);
    for (BlockPos p : List.of(a, b, c)) {
      level.setBlockAndUpdate(p.below(), Blocks.SMOOTH_STONE.defaultBlockState());
      level.setBlockAndUpdate(
          p,
          AllBlocks.TRACK
              .getDefaultState()
              .setValue(TrackBlock.SHAPE, TrackShape.XO)
              .setValue(TrackBlock.HAS_BE, true));
    }
    boolean added =
        TrackOverlay.add(
            level, b, List.of(TrackLane.of(RationalAxis.X2_Z1)), TrackMaterial.ANDESITE);
    h.assertTrue(added, "Failed to add rational crossing lane to center stock track");
    for (BlockPos p : List.of(a, b, c)) {
      TrackPropagator.onRailAdded(level, p, level.getBlockState(p));
    }

    var locABefore =
        TrackGraphHelper.getGraphLocationAt(
            level, a, Direction.AxisDirection.POSITIVE, new Vec3(1, 0, 0));
    var locCBefore =
        TrackGraphHelper.getGraphLocationAt(
            level, c, Direction.AxisDirection.POSITIVE, new Vec3(1, 0, 0));
    h.assertTrue(
        locABefore != null && locCBefore != null && locABefore.graph.id.equals(locCBefore.graph.id),
        "A and C should share one TrackGraph before breaking crossing B");

    level.destroyBlock(b, false);

    var locAAfter =
        TrackGraphHelper.getGraphLocationAt(
            level, a, Direction.AxisDirection.POSITIVE, new Vec3(1, 0, 0));
    var locCAfter =
        TrackGraphHelper.getGraphLocationAt(
            level, c, Direction.AxisDirection.POSITIVE, new Vec3(1, 0, 0));
    h.assertTrue(
        locAAfter != null && locCAfter != null, "A and C lost their stock TrackGraph locations");
    h.assertTrue(
        !locAAfter.graph.id.equals(locCAfter.graph.id),
        "Breaking centered crossing B failed to split stock graphs A and C");
    Vec3 bCenter = Vec3.atBottomCenterOf(b);
    for (TrackGraph graph : Create.RAILWAYS.trackNetworks.values()) {
      for (var nodeLoc : graph.getNodes()) {
        TrackNode node = graph.locateNode(nodeLoc);
        if (node != null
            && node.getLocation().dimension.equals(level.dimension())
            && node.getLocation().getLocation().distanceToSqr(bCenter) < 0.01) {
          h.assertTrue(
              !graph.getConnectionsFrom(node).isEmpty(),
              "Orphaned 0-edge TrackNode left behind at broken crossing B: " + node.getLocation());
        }
      }
    }
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialAudit",
      timeoutTicks = 40)
  public static void spatialUpFaceStraightLinkRestoresWithoutCrash(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos p0 = h.absolutePos(new BlockPos(72, 100, 1100));
    BlockPos p1 = p0.offset(2, 0, 1);
    for (BlockPos p : List.of(p0, p1)) {
      level.setBlockAndUpdate(p.below(), Blocks.SMOOTH_STONE.defaultBlockState());
      level.setBlockAndUpdate(
          p,
          MRAContent.SPATIAL_TRACK_ANCHOR
              .get()
              .defaultBlockState()
              .setValue(SpatialTrackBlock.NORMAL, Direction.UP)
              .setValue(TrackBlock.SHAPE, TrackShape.XO)
              .setValue(SpatialTrackBlock.RATIONAL_LANE, RationalAxis.X2_Z1.ordinal() + 1)
              .setValue(TrackBlock.HAS_BE, true));
    }
    SpatialTrackBlockEntity sbe0 = SpatialTrackBlock.getAnchor(level, p0);
    SpatialTrackBlockEntity sbe1 = SpatialTrackBlock.getAnchor(level, p1);
    h.assertTrue(sbe0 != null && sbe1 != null, "Missing SpatialTrackBlockEntity on UP face");

    CompoundTag tag = sbe0.saveWithoutMetadata(level.registryAccess());
    ListTag links = new ListTag();
    CompoundTag entry = new CompoundTag();
    entry.putLong("Offset", p1.subtract(p0).asLong());
    entry.putString("Material", TrackMaterial.ANDESITE.id.toString());
    links.add(entry);
    tag.put("StraightLinks", links);
    sbe0.loadWithComponents(tag, level.registryAccess());

    TrackSchematicData.restorePrintedLinks(sbe0);
    h.assertTrue(
        sbe0.straightLinks().containsKey(p1) && sbe1.straightLinks().containsKey(p0),
        "Expected reciprocal restored straight links on SpatialTrackBlock(NORMAL=UP)");
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialAudit",
      timeoutTicks = 260)
  public static void northAssembledTrainAlignsBodyOnSpatialClimb(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos origin = h.absolutePos(new BlockPos(0, 100, 1180));
    int x = origin.getX();
    int y = origin.getY();
    int z0 = origin.getZ();

    // Force chunks spanning the ground staging track and vertical wall climb.
    int minChunkX = (x - 4) >> 4;
    int maxChunkX = (x + 4) >> 4;
    int minChunkZ = (z0 - 18) >> 4;
    int maxChunkZ = (z0 + 20) >> 4;
    setForcedChunks(level, minChunkX, maxChunkX, minChunkZ, maxChunkZ, true);

    // Ground ZO track running along -Z from z0 + 18 to z0 - 4.
    for (int z = z0 - 4; z <= z0 + 18; z++) {
      level.setBlockAndUpdate(new BlockPos(x, y - 1, z), Blocks.SMOOTH_STONE.defaultBlockState());
      level.setBlockAndUpdate(
          new BlockPos(x, y, z),
          AllBlocks.TRACK
              .getDefaultState()
              .setValue(TrackBlock.SHAPE, TrackShape.ZO)
              .setValue(TrackBlock.HAS_BE, true));
    }
    // Vertical SOUTH-facing wall track climbing +Y starting at (x, y + 10, z0 - 14).
    for (int wy = y + 10; wy <= y + 26; wy++) {
      level.setBlockAndUpdate(
          new BlockPos(x, wy, z0 - 15), Blocks.SMOOTH_STONE.defaultBlockState());
      level.setBlockAndUpdate(
          new BlockPos(x, wy, z0 - 14),
          MRAContent.SPATIAL_TRACK_ANCHOR
              .get()
              .defaultBlockState()
              .setValue(SpatialTrackBlock.NORMAL, Direction.SOUTH)
              .setValue(TrackBlock.SHAPE, TrackShape.ZO)
              .setValue(TrackBlock.HAS_BE, true));
    }
    BlockPos gEnd = new BlockPos(x, y, z0 - 4);
    BlockPos wStart = new BlockPos(x, y + 10, z0 - 14);
    Vec3 gAxis = new Vec3(0, 0, -1);
    Vec3 wAxis = new Vec3(0, -1, 0);
    Vec3 sG = Vec3.atBottomCenterOf(gEnd).add(gAxis.scale(0.5));
    Vec3 sW = SpatialPlane.faceCenter(wStart, Direction.SOUTH).add(wAxis.scale(0.5));
    BezierConnection climb =
        new BezierConnection(
            Couple.create(gEnd, wStart),
            Couple.create(sG, sW),
            Couple.create(gAxis, wAxis),
            Couple.create(new Vec3(0, 1, 0), new Vec3(0, 0, 1)),
            true,
            false,
            TrackMaterial.ANDESITE);
    ((TrackBlockEntity) level.getBlockEntity(gEnd)).addConnection(climb);
    ((TrackBlockEntity) level.getBlockEntity(wStart)).addConnection(climb.secondary());

    // Place station targeting (x, y, z0 + 2) facing NORTH.
    BlockPos stationPos = new BlockPos(x + 3, y + 1, z0 + 2);
    level.setBlockAndUpdate(stationPos.below(), Blocks.SMOOTH_STONE.defaultBlockState());
    level.setBlockAndUpdate(stationPos, AllBlocks.TRACK_STATION.getDefaultState());
    StationBlockEntity station = (StationBlockEntity) level.getBlockEntity(stationPos);
    CompoundTag target = new CompoundTag();
    target.put(
        "TargetTrack", NbtUtils.writeBlockPos(new BlockPos(x, y, z0 + 2).subtract(stationPos)));
    target.putBoolean("TargetDirection", true);
    target.putBoolean("Ortho", true);
    station.edgePoint.read(target, level.registryAccess(), false);
    station.notifyUpdate();

    int frontZ = z0 + 3;
    int backZ = z0 + 9;
    for (int bz : new int[] {frontZ, backZ}) {
      level.setBlockAndUpdate(
          new BlockPos(x, y + 1, bz),
          AllBlocks.SMALL_BOGEY
              .getDefaultState()
              .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.Z));
    }
    for (int cz = frontZ; cz <= backZ; cz++) {
      for (int dx = -1; dx <= 1; dx++) {
        level.setBlockAndUpdate(
            new BlockPos(x + dx, y + 2, cz), Blocks.LIGHT_BLUE_CONCRETE.defaultBlockState());
      }
    }
    level.setBlockAndUpdate(
        new BlockPos(x, y + 3, frontZ),
        AllBlocks.TRAIN_CONTROLS.getDefaultState().setValue(ControlsBlock.FACING, Direction.NORTH));
    level.setBlockAndUpdate(
        new BlockPos(x, y + 3, backZ),
        AllBlocks.TRAIN_CONTROLS.getDefaultState().setValue(ControlsBlock.FACING, Direction.SOUTH));
    level.addFreshEntity(
        new SuperGlueEntity(level, new AABB(x - 1, y + 1, frontZ, x + 2, y + 4, backZ + 1)));

    TrackPropagator.onRailAdded(level, gEnd, level.getBlockState(gEnd));
    TrackPropagator.onRailAdded(level, wStart, level.getBlockState(wStart));
    TrackPropagator.onRailAdded(
        level, new BlockPos(x, y, z0 + 2), level.getBlockState(new BlockPos(x, y, z0 + 2)));

    AtomicInteger phase = new AtomicInteger();
    AtomicInteger ticks = new AtomicInteger();
    AtomicReference<Train> trainRef = new AtomicReference<>();
    h.onEachTick(
        () -> {
          int t = ticks.incrementAndGet();
          int p = phase.get();
          if (p == 0 && station.getStation() != null) {
            Train train =
                SpatialTrainFixture.assemble(level, station, 1, true, true, "gt-audit-north");
            trainRef.set(train);
            phase.set(1);
          } else if (p == 0 && t > 60) {
            h.fail("Station never gained graph location for NORTH assembly test");
          } else if (p == 1) {
            Train train = trainRef.get();
            train.speed = train.targetSpeed = 0.45;
            CarriageContraptionEntity cce = train.carriages.getFirst().anyAvailableEntity();
            if (cce == null) {
              return;
            }
            h.assertTrue(
                cce.getInitialOrientation() == Direction.WEST,
                "Expected NORTH-facing train (assemblyDir=SOUTH, initialOrientation=WEST), got "
                    + cce.getInitialOrientation());
            SpatialPose pose = SpatialPose.active(cce);
            if (pose != null && pose.sample(1.0f) != null) {
              var sample = pose.sample(1.0f);
              Vec3 chord = sample.front().origin().subtract(sample.back().origin()).normalize();
              if (chord.y > 0.35) {
                h.assertTrue(
                    !train.canDisassemble(),
                    "Train on spatial climb must refuse Train.canDisassemble()");
                double spacing = backZ - frontZ;
                Vec3 localBack = new Vec3(0.5, 0.0, 0.5 + spacing);
                Vec3 mappedBack = cce.toGlobalVector(localBack, 1.0f);
                double err = mappedBack.distanceTo(sample.back().origin());
                double maxJump = pose.maximumJump();
                train.carriages.forEach(
                    c -> {
                      var e = c.anyAvailableEntity();
                      if (e != null) e.discard();
                    });
                Create.RAILWAYS.removeTrain(train.id);
                phase.set(2);
                h.assertTrue(
                    err < 0.35,
                    "North-assembled spatial carriage body misaligned! backErr="
                        + err
                        + " mappedBack="
                        + mappedBack
                        + " actualBack="
                        + sample.back().origin()
                        + " initialOrientation="
                        + cce.getInitialOrientation());
                h.assertTrue(maxJump < 0.35, "Unexpected angular jump on climb: " + maxJump);
                h.succeed();
                return;
              }
            }
            if (t > 220) {
              var leadPos = train.carriages.getFirst().getLeadingPoint().getPosition(train.graph);
              var trailPos = train.carriages.getFirst().getTrailingPoint().getPosition(train.graph);
              h.fail(
                  "Train did not climb within 220 ticks: derailed="
                      + train.derailed
                      + " speed="
                      + train.speed
                      + " initOrient="
                      + cce.getInitialOrientation()
                      + " active="
                      + (pose != null)
                      + " lead="
                      + leadPos
                      + " trail="
                      + trailPos);
            }
          }
        });
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialAudit",
      timeoutTicks = 60)
  public static void slopeFollowedByFlatStaysUnchangedWhileContinuedSlopeSmoothsAndUndoes(
      GameTestHelper h) {
    var level = h.getLevel();
    BlockPos origin = h.absolutePos(new BlockPos(96, 100, 1100));
    RationalAxis axis = RationalAxis.X2_Z1;
    Vec3 axisWorld = axis.vector().normalize();

    // Case A: slope A -> B followed by flat in-plane continuation B -> C keeps B unsmoothed.
    BlockPos a = origin.offset(0, 0, 0);
    BlockPos b = origin.offset(12, 6, 6);
    BlockPos c = origin.offset(24, 6, 12);
    for (BlockPos p : List.of(a, b, c)) {
      level.setBlockAndUpdate(p.below(), Blocks.SMOOTH_STONE.defaultBlockState());
      level.setBlockAndUpdate(
          p,
          MRAContent.RATIONAL_TRACK_ANCHOR
              .get()
              .defaultBlockState()
              .setValue(com.damoc.morerailangle.track.RationalTrackBlock.AXIS, axis)
              .setValue(TrackBlock.HAS_BE, true));
    }
    TrackBlockEntity beA = (TrackBlockEntity) level.getBlockEntity(a);
    TrackBlockEntity beB = (TrackBlockEntity) level.getBlockEntity(b);
    TrackBlockEntity beC = (TrackBlockEntity) level.getBlockEntity(c);
    Vec3 up = new Vec3(0, 1, 0);
    BezierConnection ab =
        new BezierConnection(
            Couple.create(a, b),
            Couple.create(
                SpatialPlane.corePort(a, Direction.UP, axisWorld),
                SpatialPlane.corePort(b, Direction.UP, axisWorld.scale(-1.0))),
            Couple.create(axisWorld, axisWorld.scale(-1.0)),
            Couple.create(up, up),
            true,
            false,
            TrackMaterial.ANDESITE);
    BezierConnection bc =
        new BezierConnection(
            Couple.create(b, c),
            Couple.create(
                SpatialPlane.corePort(b, Direction.UP, axisWorld),
                SpatialPlane.corePort(c, Direction.UP, axisWorld.scale(-1.0))),
            Couple.create(axisWorld, axisWorld.scale(-1.0)),
            Couple.create(up, up),
            true,
            false,
            TrackMaterial.ANDESITE);
    beA.addConnection(ab);
    beB.addConnection(ab.secondary());
    beB.addConnection(bc);
    beC.addConnection(bc.secondary());
    beB.tilt.tryApplySmoothing();
    h.assertTrue(
        !SpatialTrackSmoothing.isCenterSmoothed(beB) && !beB.isTilted(),
        "Anchor B followed by flat in-plane track C must stay unsmoothed");
    BezierConnection abLive = beA.getConnections().get(b);
    h.assertTrue(
        abLive != null
            && abLive
                    .starts
                    .getSecond()
                    .distanceToSqr(SpatialPlane.corePort(b, Direction.UP, axisWorld.scale(-1.0)))
                < 1e-8
            && abLive.normals.getSecond().dot(up) > 0.99999,
        "Incoming slope A->B must remain unchanged when B continues flat");

    // Case B: Q0 -> Q1 -> Q2 -> Q3 (UP -> NORTH -> DOWN -> SOUTH) smooths Q1 and Q2, preserves
    // paid item cost, and undoes smoothly one side at a time via tick().
    BlockPos q0 = origin.offset(0, 0, 32);
    BlockPos q1 = origin.offset(14, 12, 44);
    BlockPos q2 = origin.offset(28, 24, 32);
    BlockPos q3 = origin.offset(42, 12, 20);
    Direction[] faces = {Direction.UP, Direction.NORTH, Direction.DOWN, Direction.SOUTH};
    BlockPos[] qs = {q0, q1, q2, q3};
    for (int i = 0; i < 4; i++) {
      level.setBlockAndUpdate(
          qs[i].relative(faces[i].getOpposite()), Blocks.SMOOTH_STONE.defaultBlockState());
      if (faces[i] == Direction.UP) {
        level.setBlockAndUpdate(
            qs[i],
            MRAContent.RATIONAL_TRACK_ANCHOR
                .get()
                .defaultBlockState()
                .setValue(com.damoc.morerailangle.track.RationalTrackBlock.AXIS, axis)
                .setValue(TrackBlock.HAS_BE, true));
      } else {
        level.setBlockAndUpdate(
            qs[i],
            MRAContent.SPATIAL_TRACK_ANCHOR
                .get()
                .defaultBlockState()
                .setValue(SpatialTrackBlock.NORMAL, faces[i])
                .setValue(TrackBlock.SHAPE, TrackShape.XO)
                .setValue(SpatialTrackBlock.RATIONAL_LANE, axis.ordinal() + 1)
                .setValue(TrackBlock.HAS_BE, true));
      }
    }
    int[] origCosts = new int[3];
    for (int i = 0; i < 3; i++) {
      Vec3 a0 = SpatialPlane.toWorldVector(faces[i], axis.vector()).normalize();
      Vec3 a1 = SpatialPlane.toWorldVector(faces[i + 1], axis.vector()).normalize().scale(-1.0);
      BezierConnection seg =
          new BezierConnection(
              Couple.create(qs[i], qs[i + 1]),
              Couple.create(
                  SpatialPlane.corePort(qs[i], faces[i], a0),
                  SpatialPlane.corePort(qs[i + 1], faces[i + 1], a1)),
              Couple.create(a0, a1),
              Couple.create(
                  Vec3.atLowerCornerOf(faces[i].getNormal()),
                  Vec3.atLowerCornerOf(faces[i + 1].getNormal())),
              true,
              false,
              TrackMaterial.ANDESITE);
      origCosts[i] = seg.getTrackItemCost();
      ((TrackBlockEntity) level.getBlockEntity(qs[i])).addConnection(seg);
      ((TrackBlockEntity) level.getBlockEntity(qs[i + 1])).addConnection(seg.secondary());
    }
    for (BlockPos q : qs) {
      ((TrackBlockEntity) level.getBlockEntity(q)).tilt.tryApplySmoothing();
    }
    TrackBlockEntity be0 = (TrackBlockEntity) level.getBlockEntity(q0);
    TrackBlockEntity be1 = (TrackBlockEntity) level.getBlockEntity(q1);
    TrackBlockEntity be2 = (TrackBlockEntity) level.getBlockEntity(q2);
    TrackBlockEntity be3 = (TrackBlockEntity) level.getBlockEntity(q3);

    h.assertTrue(!SpatialTrackSmoothing.isCenterSmoothed(be0), "Q0 must remain unsmoothed");
    h.assertTrue(SpatialTrackSmoothing.isCenterSmoothed(be1), "Q1 must be center-smoothed");
    h.assertTrue(SpatialTrackSmoothing.isCenterSmoothed(be2), "Q2 must be center-smoothed");
    h.assertTrue(!SpatialTrackSmoothing.isCenterSmoothed(be3), "Q3 must remain unsmoothed");

    BezierConnection c01 = be0.getConnections().get(q1);
    BezierConnection c12 = be1.getConnections().get(q2);
    BezierConnection c23 = be2.getConnections().get(q3);
    h.assertTrue(
        c01.axes.getSecond().dot(c12.axes.getFirst()) < -0.99999
            && c01.normals.getSecond().dot(c12.normals.getFirst()) > 0.99999,
        "Q1 joint must share G1 tangent and normal");
    h.assertTrue(
        c12.axes.getSecond().dot(c23.axes.getFirst()) < -0.99999
            && c12.normals.getSecond().dot(c23.normals.getFirst()) > 0.99999,
        "Q2 joint must share G1 tangent and normal");
    h.assertTrue(
        c01.getTrackItemCost() == origCosts[0]
            && c12.getTrackItemCost() == origCosts[1]
            && c23.getTrackItemCost() == origCosts[2],
        "Smoothing must preserve paid track item cost on every curve");

    // Break Q2 -> Q3 and let tick() undo Q2 while keeping Q1 smoothed.
    be2.removeConnection(q3);
    be3.removeConnection(q2);
    be2.tick();
    h.assertTrue(
        !SpatialTrackSmoothing.isCenterSmoothed(be2) && !be2.isTilted(),
        "Q2 must undo smoothing on tick after Q2->Q3 is removed");
    h.assertTrue(
        SpatialTrackSmoothing.isCenterSmoothed(be1),
        "Q1 must remain smoothed while Q0 and Q2 are still connected");

    // Break Q1 -> Q2 and let tick() undo Q1 and restore Q0 -> Q1 to Q1's flat port.
    be1.removeConnection(q2);
    be2.removeConnection(q1);
    be1.tick();
    h.assertTrue(
        !SpatialTrackSmoothing.isCenterSmoothed(be1) && !be1.isTilted(),
        "Q1 must undo smoothing on tick after Q1->Q2 is removed");
    BezierConnection restored01 = be0.getConnections().get(q1);
    Vec3 expectedQ1Axis =
        SpatialPlane.toWorldVector(Direction.NORTH, axis.vector()).normalize().scale(-1.0);
    Vec3 expectedQ1Port = SpatialPlane.corePort(q1, Direction.NORTH, expectedQ1Axis);
    h.assertTrue(
        restored01 != null
            && restored01.starts.getSecond().distanceToSqr(expectedQ1Port) < 1e-8
            && restored01.axes.getSecond().dot(expectedQ1Axis) > 0.99999
            && restored01.normals.getSecond().dot(new Vec3(0, 0, -1)) > 0.99999,
        "Q0->Q1 must restore Q1's exact flat port, axis, and normal after undoSmoothing");
    h.assertTrue(
        ((SpatialTrackSmoothing.CurveCostHolder) restored01).morerailangle$paidTrackCost() == -1,
        "Restored unsmoothed curve must reset paidTrackCost to -1");
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialAudit",
      timeoutTicks = 40)
  public static void earlyReturnSpatialTryConnectPopulatesPreviewFields(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos origin = h.absolutePos(new BlockPos(128, 100, 1100));
    RationalAxis axis = RationalAxis.X2_Z1;
    BlockPos q0 = origin.offset(0, 0, 0);
    BlockPos q1 = origin.offset(14, 12, 12);
    BlockPos q2 = origin.offset(28, 24, 0);
    Direction[] faces = {Direction.UP, Direction.NORTH, Direction.DOWN};
    BlockPos[] qs = {q0, q1, q2};
    for (int i = 0; i < 3; i++) {
      level.setBlockAndUpdate(
          qs[i].relative(faces[i].getOpposite()), Blocks.SMOOTH_STONE.defaultBlockState());
      if (faces[i] == Direction.UP) {
        level.setBlockAndUpdate(
            qs[i],
            MRAContent.RATIONAL_TRACK_ANCHOR
                .get()
                .defaultBlockState()
                .setValue(com.damoc.morerailangle.track.RationalTrackBlock.AXIS, axis)
                .setValue(TrackBlock.HAS_BE, true));
      } else {
        level.setBlockAndUpdate(
            qs[i],
            MRAContent.SPATIAL_TRACK_ANCHOR
                .get()
                .defaultBlockState()
                .setValue(SpatialTrackBlock.NORMAL, faces[i])
                .setValue(TrackBlock.SHAPE, TrackShape.XO)
                .setValue(SpatialTrackBlock.RATIONAL_LANE, axis.ordinal() + 1)
                .setValue(TrackBlock.HAS_BE, true));
      }
    }
    for (int i = 0; i < 2; i++) {
      Vec3 a0 = SpatialPlane.toWorldVector(faces[i], axis.vector()).normalize();
      Vec3 a1 = SpatialPlane.toWorldVector(faces[i + 1], axis.vector()).normalize().scale(-1.0);
      BezierConnection seg =
          new BezierConnection(
              Couple.create(qs[i], qs[i + 1]),
              Couple.create(
                  SpatialPlane.corePort(qs[i], faces[i], a0),
                  SpatialPlane.corePort(qs[i + 1], faces[i + 1], a1)),
              Couple.create(a0, a1),
              Couple.create(
                  Vec3.atLowerCornerOf(faces[i].getNormal()),
                  Vec3.atLowerCornerOf(faces[i + 1].getNormal())),
              true,
              false,
              TrackMaterial.ANDESITE);
      ((TrackBlockEntity) level.getBlockEntity(qs[i])).addConnection(seg);
      ((TrackBlockEntity) level.getBlockEntity(qs[i + 1])).addConnection(seg.secondary());
    }
    ((TrackBlockEntity) level.getBlockEntity(q1)).tilt.tryApplySmoothing();
    h.assertTrue(
        ((TrackBlockEntity) level.getBlockEntity(q1)).isTilted(),
        "Expected middle spatial anchor q1 to be tilted/center-smoothed");

    ItemStack stack = TrackMaterial.ANDESITE.asStack();
    Vec3 q2Axis = SpatialPlane.toWorldVector(Direction.DOWN, axis.vector()).normalize();
    h.assertTrue(
        TrackBlockItem.select(level, q2, q2Axis, stack), "Failed to select spatial anchor q2");
    h.assertTrue(
        stack.has(AllDataComponents.TRACK_CONNECTING_FROM),
        "TRACK_CONNECTING_FROM missing after selecting q2");
    var player = h.makeMockPlayer(GameType.CREATIVE);

    // 1. Selecting the same block (second_point).
    var samePoint =
        TrackPlacement.tryConnect(level, player, q2, level.getBlockState(q2), stack, false, false);
    assertEarlyReturnPreview(h, samePoint, "track.second_point", "second_point");

    // 2. Aiming at a center-smoothed/tilted spatial anchor (turn_start).
    var turnStart =
        TrackPlacement.tryConnect(level, player, q1, level.getBlockState(q1), stack, false, false);
    assertEarlyReturnPreview(h, turnStart, "track.turn_start", "turn_start");

    // 3. Removing the selected start block (original_missing).
    level.removeBlock(q2, false);
    var missingStart =
        TrackPlacement.tryConnect(level, player, q1, level.getBlockState(q1), stack, false, false);
    assertEarlyReturnPreview(h, missingStart, "track.original_missing", "original_missing");
    h.succeed();
  }

  private static void assertEarlyReturnPreview(
      GameTestHelper h, TrackPlacement.PlacementInfo info, String expectedMessage, String label) {
    PlacementInfoAccessor acc = (PlacementInfoAccessor) (Object) info;
    h.assertTrue(!acc.morerailangle$isValid(), label + " must not be valid");
    h.assertTrue(
        expectedMessage.equals(acc.morerailangle$getMessage()),
        label + " message mismatch: actual=" + acc.morerailangle$getMessage());
    h.assertTrue(acc.morerailangle$getPos1() != null, label + " pos1 is null");
    h.assertTrue(acc.morerailangle$getPos2() != null, label + " pos2 is null");
    h.assertTrue(acc.morerailangle$getEnd1() != null, label + " end1 is null");
    h.assertTrue(acc.morerailangle$getEnd2() != null, label + " end2 is null");
    h.assertTrue(acc.morerailangle$getNormal1() != null, label + " normal1 is null");
    h.assertTrue(acc.morerailangle$getNormal2() != null, label + " normal2 is null");
    h.assertTrue(acc.morerailangle$getAxis1() != null, label + " axis1 is null");
    h.assertTrue(acc.morerailangle$getAxis2() != null, label + " axis2 is null");
    h.assertTrue(acc.morerailangle$getAxis1().lengthSqr() > 1e-6, label + " axis1 degenerate");
    h.assertTrue(acc.morerailangle$getAxis2().lengthSqr() > 1e-6, label + " axis2 degenerate");
    h.assertTrue(acc.morerailangle$getNormal1().lengthSqr() > 0.99, label + " normal1 not unit");
    h.assertTrue(acc.morerailangle$getNormal2().lengthSqr() > 0.99, label + " normal2 not unit");
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialAudit",
      timeoutTicks = 120)
  public static void stationForbidsAssemblyOnSpatialCurvedSmoothedAndDiagonalTracks(
      GameTestHelper h) {
    var level = h.getLevel();
    BlockPos origin = h.absolutePos(new BlockPos(160, 100, 1100));
    int ox = origin.getX();
    int oy = origin.getY();
    int oz = origin.getZ();
    int minChunkX = (ox - 8) >> 4;
    int maxChunkX = (ox + 56) >> 4;
    int minChunkZ = (oz - 16) >> 4;
    int maxChunkZ = (oz + 40) >> 4;
    setForcedChunks(level, minChunkX, maxChunkX, minChunkZ, maxChunkZ, true);

    // 1. Flat ground XO straight track (control baseline: assembly allowed).
    for (int dx = 0; dx <= 6; dx++) {
      BlockPos p = origin.offset(dx, 0, 0);
      level.setBlockAndUpdate(p.below(), Blocks.SMOOTH_STONE.defaultBlockState());
      level.setBlockAndUpdate(
          p,
          AllBlocks.TRACK
              .getDefaultState()
              .setValue(TrackBlock.SHAPE, TrackShape.XO)
              .setValue(TrackBlock.HAS_BE, true));
    }
    BlockPos flatTarget = origin.offset(3, 0, 0);
    TrackPropagator.onRailAdded(level, flatTarget, level.getBlockState(flatTarget));
    StationBlockEntity flatStation = placeStation(level, origin.offset(3, 1, 2), flatTarget, null);

    // 2. Spatial Bezier curve (assembly forbidden, isOnCurve = true, isOrthogonal = false).
    BlockPos cGround = origin.offset(12, 0, 0);
    for (int dz = 0; dz <= 4; dz++) {
      BlockPos p = origin.offset(12, 0, dz);
      level.setBlockAndUpdate(p.below(), Blocks.SMOOTH_STONE.defaultBlockState());
      level.setBlockAndUpdate(
          p,
          AllBlocks.TRACK
              .getDefaultState()
              .setValue(TrackBlock.SHAPE, TrackShape.ZO)
              .setValue(TrackBlock.HAS_BE, true));
    }
    BlockPos cWall = origin.offset(12, 10, -10);
    for (int dy = 10; dy <= 14; dy++) {
      BlockPos p = origin.offset(12, dy, -10);
      level.setBlockAndUpdate(p.south(), Blocks.SMOOTH_STONE.defaultBlockState());
      level.setBlockAndUpdate(
          p,
          MRAContent.SPATIAL_TRACK_ANCHOR
              .get()
              .defaultBlockState()
              .setValue(SpatialTrackBlock.NORMAL, Direction.SOUTH)
              .setValue(TrackBlock.SHAPE, TrackShape.ZO)
              .setValue(TrackBlock.HAS_BE, true));
    }
    Vec3 gAxis = new Vec3(0, 0, -1);
    Vec3 wAxis = new Vec3(0, -1, 0);
    BezierConnection curve =
        new BezierConnection(
            Couple.create(cGround, cWall),
            Couple.create(
                Vec3.atBottomCenterOf(cGround).add(gAxis.scale(0.5)),
                SpatialPlane.faceCenter(cWall, Direction.SOUTH).add(wAxis.scale(0.5))),
            Couple.create(gAxis, wAxis),
            Couple.create(new Vec3(0, 1, 0), new Vec3(0, 0, 1)),
            true,
            false,
            TrackMaterial.ANDESITE);
    ((TrackBlockEntity) level.getBlockEntity(cGround)).addConnection(curve);
    ((TrackBlockEntity) level.getBlockEntity(cWall)).addConnection(curve.secondary());
    TrackPropagator.onRailAdded(level, cGround, level.getBlockState(cGround));
    TrackPropagator.onRailAdded(level, cWall, level.getBlockState(cWall));
    StationBlockEntity curveStation =
        placeStation(
            level, origin.offset(15, 1, 0), cGround, new BezierTrackPointLocation(cWall, 2));

    // 3. 3D center-smoothed ground UP-normal XO anchor (targetBezier = null, Ortho forced false).
    BlockPos s0 = origin.offset(24, -12, 12);
    BlockPos s1 = origin.offset(36, 0, 24);
    BlockPos s2 = origin.offset(48, 12, 12);
    level.setBlockAndUpdate(s0.north(), Blocks.SMOOTH_STONE.defaultBlockState());
    level.setBlockAndUpdate(
        s0,
        MRAContent.SPATIAL_TRACK_ANCHOR
            .get()
            .defaultBlockState()
            .setValue(SpatialTrackBlock.NORMAL, Direction.SOUTH)
            .setValue(TrackBlock.SHAPE, TrackShape.XO)
            .setValue(TrackBlock.HAS_BE, true));
    level.setBlockAndUpdate(s1.below(), Blocks.SMOOTH_STONE.defaultBlockState());
    level.setBlockAndUpdate(
        s1,
        AllBlocks.TRACK
            .getDefaultState()
            .setValue(TrackBlock.SHAPE, TrackShape.XO)
            .setValue(TrackBlock.HAS_BE, true));
    level.setBlockAndUpdate(s2.south(), Blocks.SMOOTH_STONE.defaultBlockState());
    level.setBlockAndUpdate(
        s2,
        MRAContent.SPATIAL_TRACK_ANCHOR
            .get()
            .defaultBlockState()
            .setValue(SpatialTrackBlock.NORMAL, Direction.NORTH)
            .setValue(TrackBlock.SHAPE, TrackShape.XO)
            .setValue(TrackBlock.HAS_BE, true));
    Vec3 xPos = new Vec3(1, 0, 0);
    Vec3 xNeg = new Vec3(-1, 0, 0);
    BezierConnection s01 =
        new BezierConnection(
            Couple.create(s0, s1),
            Couple.create(
                SpatialPlane.faceCenter(s0, Direction.SOUTH).add(xPos.scale(0.5)),
                Vec3.atBottomCenterOf(s1).add(xNeg.scale(0.5))),
            Couple.create(xPos, xNeg),
            Couple.create(new Vec3(0, 0, 1), new Vec3(0, 1, 0)),
            true,
            false,
            TrackMaterial.ANDESITE);
    BezierConnection s12 =
        new BezierConnection(
            Couple.create(s1, s2),
            Couple.create(
                Vec3.atBottomCenterOf(s1).add(xPos.scale(0.5)),
                SpatialPlane.faceCenter(s2, Direction.NORTH).add(xNeg.scale(0.5))),
            Couple.create(xPos, xNeg),
            Couple.create(new Vec3(0, 1, 0), new Vec3(0, 0, -1)),
            true,
            false,
            TrackMaterial.ANDESITE);
    ((TrackBlockEntity) level.getBlockEntity(s0)).addConnection(s01);
    ((TrackBlockEntity) level.getBlockEntity(s1)).addConnection(s01.secondary());
    ((TrackBlockEntity) level.getBlockEntity(s1)).addConnection(s12);
    ((TrackBlockEntity) level.getBlockEntity(s2)).addConnection(s12.secondary());
    ((TrackBlockEntity) level.getBlockEntity(s1)).tilt.tryApplySmoothing();
    h.assertTrue(
        SpatialTrackSmoothing.isCenterSmoothed((TrackBlockEntity) level.getBlockEntity(s1)),
        "Expected ground UP-normal anchor s1 to be center-smoothed");
    TrackPropagator.onRailAdded(level, s0, level.getBlockState(s0));
    TrackPropagator.onRailAdded(level, s1, level.getBlockState(s1));
    TrackPropagator.onRailAdded(level, s2, level.getBlockState(s2));
    StationBlockEntity smoothedStation = placeStation(level, origin.offset(36, 1, 26), s1, null);

    // 4. Ground RationalTrackBlock X2_Z1 (isOnCurve = false, isOrthogonal = false).
    BlockPos r0 = origin.offset(0, 0, 20);
    BlockPos r1 = origin.offset(2, 0, 21);
    BlockPos r2 = origin.offset(4, 0, 22);
    for (BlockPos rp : List.of(r0, r1, r2)) {
      level.setBlockAndUpdate(rp.below(), Blocks.SMOOTH_STONE.defaultBlockState());
      level.setBlockAndUpdate(
          rp,
          MRAContent.RATIONAL_TRACK_ANCHOR
              .get()
              .defaultBlockState()
              .setValue(RationalTrackBlock.AXIS, RationalAxis.X2_Z1)
              .setValue(TrackBlock.HAS_BE, true));
    }
    RationalStraightLinks.connect(level, r0, r1, TrackMaterial.ANDESITE);
    RationalStraightLinks.connect(level, r1, r2, TrackMaterial.ANDESITE);
    TrackPropagator.onRailAdded(level, r1, level.getBlockState(r1));
    StationBlockEntity rationalStation = placeStation(level, origin.offset(2, 1, 23), r1, null);

    // 5. Ceiling SpatialTrackBlock DOWN XO (isOrthogonal = false, saved Ortho = false).
    for (int dx = 0; dx <= 6; dx++) {
      BlockPos p = origin.offset(dx, 6, 32);
      level.setBlockAndUpdate(p.above(), Blocks.SMOOTH_STONE.defaultBlockState());
      level.setBlockAndUpdate(
          p,
          MRAContent.SPATIAL_TRACK_ANCHOR
              .get()
              .defaultBlockState()
              .setValue(SpatialTrackBlock.NORMAL, Direction.DOWN)
              .setValue(TrackBlock.SHAPE, TrackShape.XO)
              .setValue(TrackBlock.HAS_BE, true));
    }
    BlockPos ceilingTarget = origin.offset(3, 6, 32);
    TrackPropagator.onRailAdded(level, ceilingTarget, level.getBlockState(ceilingTarget));
    StationBlockEntity ceilingStation =
        placeStation(level, origin.offset(3, 5, 34), ceilingTarget, null);

    AtomicInteger ticks = new AtomicInteger();
    h.onEachTick(
        () -> {
          int t = ticks.incrementAndGet();
          if (flatStation.getStation() == null
              || curveStation.getStation() == null
              || smoothedStation.getStation() == null
              || rationalStation.getStation() == null
              || ceilingStation.getStation() == null) {
            if (t > 80) {
              setForcedChunks(level, minChunkX, maxChunkX, minChunkZ, maxChunkZ, false);
              h.fail(
                  "Stations did not bind to graph: flat="
                      + (flatStation.getStation() != null)
                      + " curve="
                      + (curveStation.getStation() != null)
                      + " smoothed="
                      + (smoothedStation.getStation() != null)
                      + " rational="
                      + (rationalStation.getStation() != null)
                      + " ceiling="
                      + (ceilingStation.getStation() != null));
            }
            return;
          }
          try {
            // 1. Flat ground control.
            h.assertTrue(
                !flatStation.edgePoint.isOnCurve() && flatStation.edgePoint.isOrthogonal(),
                "Flat ground XO station must remain orthogonal and non-curved");
            h.assertTrue(
                flatStation.enterAssemblyMode(null),
                "Flat ground XO station must allow entering assembly mode");
            flatStation.exitAssemblyMode();

            // 2. Spatial Bezier curve.
            h.assertTrue(
                curveStation.edgePoint.isOnCurve() && !curveStation.edgePoint.isOrthogonal(),
                "Spatial curve station must report onCurve=true, orthogonal=false");
            h.assertTrue(
                !curveStation.enterAssemblyMode(null) && !curveStation.tryDisassembleTrain(null),
                "Spatial curve station must block assembly and disassembly");
            assertSavedOrthoFalse(h, curveStation, "curve");

            // 3. Center-smoothed UP-normal XO anchor.
            h.assertTrue(
                smoothedStation.edgePoint.isOnCurve() && !smoothedStation.edgePoint.isOrthogonal(),
                "Center-smoothed anchor station must report onCurve=true, orthogonal=false");
            h.assertTrue(
                !smoothedStation.enterAssemblyMode(null)
                    && !smoothedStation.tryDisassembleTrain(null),
                "Center-smoothed anchor station must block assembly and disassembly");
            assertSavedOrthoFalse(h, smoothedStation, "smoothed");

            // 4. Rational diagonal ground track.
            h.assertTrue(
                !rationalStation.edgePoint.isOnCurve() && !rationalStation.edgePoint.isOrthogonal(),
                "Rational diagonal station must report onCurve=false, orthogonal=false");
            h.assertTrue(
                !rationalStation.enterAssemblyMode(null)
                    && !rationalStation.tryDisassembleTrain(null),
                "Rational diagonal station must block assembly and disassembly");
            assertSavedOrthoFalse(h, rationalStation, "rational");

            // 5. Ceiling SpatialTrackBlock DOWN XO.
            h.assertTrue(
                !ceilingStation.edgePoint.isOrthogonal(),
                "Ceiling spatial straight station must report orthogonal=false");
            h.assertTrue(
                !ceilingStation.enterAssemblyMode(null)
                    && !ceilingStation.tryDisassembleTrain(null),
                "Ceiling spatial straight station must block assembly and disassembly");
            assertSavedOrthoFalse(h, ceilingStation, "ceiling");
          } finally {
            setForcedChunks(level, minChunkX, maxChunkX, minChunkZ, maxChunkZ, false);
          }

          h.succeed();
        });
  }

  private static StationBlockEntity placeStation(
      net.minecraft.server.level.ServerLevel level,
      BlockPos stationPos,
      BlockPos trackPos,
      BezierTrackPointLocation bezier) {
    level.setBlockAndUpdate(stationPos.below(), Blocks.SMOOTH_STONE.defaultBlockState());
    level.setBlockAndUpdate(stationPos, AllBlocks.TRACK_STATION.getDefaultState());
    StationBlockEntity station = (StationBlockEntity) level.getBlockEntity(stationPos);
    CompoundTag tag = new CompoundTag();
    tag.put("TargetTrack", NbtUtils.writeBlockPos(trackPos.subtract(stationPos)));
    tag.putBoolean("TargetDirection", true);
    tag.putBoolean("Ortho", true);
    if (bezier != null) {
      CompoundTag bezierTag = new CompoundTag();
      bezierTag.put("Key", NbtUtils.writeBlockPos(bezier.curveTarget().subtract(stationPos)));
      bezierTag.putInt("Segment", bezier.segment());
      tag.put("Bezier", bezierTag);
    }
    station.edgePoint.read(tag, level.registryAccess(), false);
    station.notifyUpdate();
    return station;
  }

  private static void assertSavedOrthoFalse(
      GameTestHelper h, StationBlockEntity station, String label) {
    CompoundTag written = new CompoundTag();
    station.edgePoint.write(written, h.getLevel().registryAccess(), false);
    h.assertTrue(!written.getBoolean("Ortho"), label + " station must persist Ortho=false in NBT");
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialAudit",
      timeoutTicks = 240)
  public static void seatedPassengerControlsTrainOnSpatialCarriage(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos origin = h.absolutePos(new BlockPos(64, 100, 1180));
    int x = origin.getX();
    int y = origin.getY();
    int z0 = origin.getZ();

    int minChunkX = (x - 4) >> 4;
    int maxChunkX = (x + 4) >> 4;
    int minChunkZ = (z0 - 18) >> 4;
    int maxChunkZ = (z0 + 20) >> 4;
    setForcedChunks(level, minChunkX, maxChunkX, minChunkZ, maxChunkZ, true);

    for (int z = z0 - 4; z <= z0 + 18; z++) {
      level.setBlockAndUpdate(new BlockPos(x, y - 1, z), Blocks.SMOOTH_STONE.defaultBlockState());
      level.setBlockAndUpdate(
          new BlockPos(x, y, z),
          AllBlocks.TRACK
              .getDefaultState()
              .setValue(TrackBlock.SHAPE, TrackShape.ZO)
              .setValue(TrackBlock.HAS_BE, true));
    }
    for (int wy = y + 10; wy <= y + 26; wy++) {
      level.setBlockAndUpdate(
          new BlockPos(x, wy, z0 - 15), Blocks.SMOOTH_STONE.defaultBlockState());
      level.setBlockAndUpdate(
          new BlockPos(x, wy, z0 - 14),
          MRAContent.SPATIAL_TRACK_ANCHOR
              .get()
              .defaultBlockState()
              .setValue(SpatialTrackBlock.NORMAL, Direction.SOUTH)
              .setValue(TrackBlock.SHAPE, TrackShape.ZO)
              .setValue(TrackBlock.HAS_BE, true));
    }
    BlockPos gEnd = new BlockPos(x, y, z0 - 4);
    BlockPos wStart = new BlockPos(x, y + 10, z0 - 14);
    Vec3 gAxis = new Vec3(0, 0, -1);
    Vec3 wAxis = new Vec3(0, -1, 0);
    BezierConnection climb =
        new BezierConnection(
            Couple.create(gEnd, wStart),
            Couple.create(
                Vec3.atBottomCenterOf(gEnd).add(gAxis.scale(0.5)),
                SpatialPlane.faceCenter(wStart, Direction.SOUTH).add(wAxis.scale(0.5))),
            Couple.create(gAxis, wAxis),
            Couple.create(new Vec3(0, 1, 0), new Vec3(0, 0, 1)),
            true,
            false,
            TrackMaterial.ANDESITE);
    ((TrackBlockEntity) level.getBlockEntity(gEnd)).addConnection(climb);
    ((TrackBlockEntity) level.getBlockEntity(wStart)).addConnection(climb.secondary());

    BlockPos stationPos = new BlockPos(x + 3, y + 1, z0 + 2);
    StationBlockEntity station = placeStation(level, stationPos, new BlockPos(x, y, z0 + 2), null);

    int frontZ = z0 + 3;
    int backZ = z0 + 9;
    for (int bz : new int[] {frontZ, backZ}) {
      level.setBlockAndUpdate(
          new BlockPos(x, y + 1, bz),
          AllBlocks.SMALL_BOGEY
              .getDefaultState()
              .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.Z));
    }
    for (int cz = frontZ; cz <= backZ; cz++) {
      for (int dx = -1; dx <= 1; dx++) {
        level.setBlockAndUpdate(
            new BlockPos(x + dx, y + 2, cz), Blocks.LIGHT_BLUE_CONCRETE.defaultBlockState());
      }
    }
    level.setBlockAndUpdate(
        new BlockPos(x, y + 3, frontZ),
        AllBlocks.TRAIN_CONTROLS.getDefaultState().setValue(ControlsBlock.FACING, Direction.NORTH));
    level.setBlockAndUpdate(
        new BlockPos(x, y + 3, frontZ + 2), AllBlocks.SEATS.get(DyeColor.RED).getDefaultState());
    level.setBlockAndUpdate(
        new BlockPos(x, y + 3, backZ),
        AllBlocks.TRAIN_CONTROLS.getDefaultState().setValue(ControlsBlock.FACING, Direction.SOUTH));
    level.addFreshEntity(
        new SuperGlueEntity(level, new AABB(x - 1, y + 1, frontZ, x + 2, y + 4, backZ + 1)));

    TrackPropagator.onRailAdded(level, gEnd, level.getBlockState(gEnd));
    TrackPropagator.onRailAdded(level, wStart, level.getBlockState(wStart));
    TrackPropagator.onRailAdded(
        level, new BlockPos(x, y, z0 + 2), level.getBlockState(new BlockPos(x, y, z0 + 2)));

    AtomicInteger phase = new AtomicInteger();
    AtomicInteger ticks = new AtomicInteger();
    AtomicReference<Train> trainRef = new AtomicReference<>();
    h.onEachTick(
        () -> {
          int t = ticks.incrementAndGet();
          int p = phase.get();
          if (p == 0 && station.getStation() != null) {
            Train train =
                SpatialTrainFixture.assemble(level, station, 1, true, true, "gt-seated-ctrl");
            trainRef.set(train);
            phase.set(1);
          } else if (p == 0 && t > 60) {
            setForcedChunks(level, minChunkX, maxChunkX, minChunkZ, maxChunkZ, false);
            h.fail("Station never gained graph location for seated controls test");
          } else if (p == 1) {
            Train train = trainRef.get();
            train.speed = train.targetSpeed = 0.45;
            CarriageContraptionEntity cce = train.carriages.getFirst().anyAvailableEntity();
            if (cce == null) {
              return;
            }
            SpatialPose pose = SpatialPose.active(cce);
            if (pose != null && pose.sample(1.0f) != null) {
              var sample = pose.sample(1.0f);
              Vec3 chord = sample.front().origin().subtract(sample.back().origin()).normalize();
              if (chord.y > 0.35) {
                train.speed = train.targetSpeed = 0.0;
                BlockPos controlsLocal =
                    cce.getContraption().getBlocks().entrySet().stream()
                        .filter(e -> AllBlocks.TRAIN_CONTROLS.has(e.getValue().state()))
                        .map(java.util.Map.Entry::getKey)
                        .findFirst()
                        .orElseThrow(
                            () -> new IllegalStateException("Missing ControlsBlock on train"));
                var profile =
                    new com.mojang.authlib.GameProfile(
                        java.util.UUID.randomUUID(), "mra-seated-ctrl");
                ServerPlayer player =
                    new ServerPlayer(
                        level.getServer(),
                        level,
                        profile,
                        net.minecraft.server.level.ClientInformation.createDefault());
                player.connection = new FakePlayer(level, profile).connection;
                boolean mounted = false;
                boolean controlling = false;
                boolean drove = false;
                double targetSpeed = 0.0;
                try {
                  cce.addSittingPassenger(player, 0);
                  cce.positionRider(player);
                  mounted = player.getVehicle() == cce;
                  new ContraptionInteractionPacket(
                          cce, InteractionHand.MAIN_HAND, controlsLocal, Direction.UP)
                      .handle(player);
                  controlling =
                      cce.getControllingPlayer().map(player.getUUID()::equals).orElse(false);
                  new ControlsInputPacket(List.of(0), true, cce.getId(), controlsLocal, false)
                      .handle(player);
                  drove = cce.control(controlsLocal, Set.of(0), player);
                  targetSpeed = train.targetSpeed;
                } finally {
                  player.stopRiding();
                  player.discard();
                  train.carriages.forEach(
                      c -> {
                        var e = c.anyAvailableEntity();
                        if (e != null) e.discard();
                      });
                  Create.RAILWAYS.removeTrain(train.id);
                  setForcedChunks(level, minChunkX, maxChunkX, minChunkZ, maxChunkZ, false);
                }
                phase.set(2);
                h.assertTrue(
                    mounted,
                    "Ridable test ServerPlayer failed to mount spatial carriage via"
                        + " addSittingPassenger");
                h.assertTrue(
                    controlling,
                    "Seated player failed to start controlling spatial carriage via"
                        + " ContraptionInteractionPacket");
                h.assertTrue(
                    drove && Math.abs(targetSpeed) > 1e-4,
                    "Seated player failed to drive spatial carriage: drove="
                        + drove
                        + " targetSpeed="
                        + targetSpeed);
                h.succeed();
              }
            }
            if (t > 220 && phase.get() == 1) {
              train.carriages.forEach(
                  c -> {
                    var e = c.anyAvailableEntity();
                    if (e != null) e.discard();
                  });
              Create.RAILWAYS.removeTrain(train.id);
              setForcedChunks(level, minChunkX, maxChunkX, minChunkZ, maxChunkZ, false);
              h.fail("Train never climbed far enough onto spatial wall for seated controls test");
            }
          }
        });
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialAudit",
      timeoutTicks = 60)
  public static void continuousTwistAndAll3dConnectionTypesSmoothCleanly(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos origin = h.absolutePos(new BlockPos(180, 100, 1200));

    // 1. 4-anchor continuous 3D barrel roll (UP -> WEST -> DOWN -> EAST).
    BlockPos[] qs = {
      origin.offset(0, 0, 0),
      origin.offset(0, 0, 10),
      origin.offset(0, 0, 20),
      origin.offset(0, 0, 30)
    };
    Direction[] faces = {Direction.UP, Direction.WEST, Direction.DOWN, Direction.EAST};
    TrackShape[] barrelShapes = {TrackShape.ZO, TrackShape.XO, TrackShape.ZO, TrackShape.XO};
    for (int i = 0; i < 4; i++) {
      level.setBlockAndUpdate(
          qs[i].relative(faces[i].getOpposite()), Blocks.SMOOTH_STONE.defaultBlockState());
      if (faces[i] == Direction.UP) {
        level.setBlockAndUpdate(
            qs[i],
            TrackMaterial.ANDESITE
                .getBlock()
                .defaultBlockState()
                .setValue(TrackBlock.SHAPE, barrelShapes[i])
                .setValue(TrackBlock.HAS_BE, true));
      } else {
        level.setBlockAndUpdate(
            qs[i],
            MRAContent.SPATIAL_TRACK_ANCHOR
                .get()
                .defaultBlockState()
                .setValue(SpatialTrackBlock.NORMAL, faces[i])
                .setValue(TrackBlock.SHAPE, barrelShapes[i])
                .setValue(SpatialTrackBlock.RATIONAL_LANE, 0)
                .setValue(TrackBlock.HAS_BE, true));
      }
    }
    Vec3 fwd = new Vec3(0, 0, 1);
    Vec3 bwd = new Vec3(0, 0, -1);
    for (int i = 0; i < 3; i++) {
      BezierConnection seg =
          new BezierConnection(
              Couple.create(qs[i], qs[i + 1]),
              Couple.create(
                  SpatialPlane.faceCenter(qs[i], faces[i]).add(fwd.scale(0.5)),
                  SpatialPlane.faceCenter(qs[i + 1], faces[i + 1]).add(bwd.scale(0.5))),
              Couple.create(fwd, bwd),
              Couple.create(
                  Vec3.atLowerCornerOf(faces[i].getNormal()),
                  Vec3.atLowerCornerOf(faces[i + 1].getNormal())),
              true,
              false,
              TrackMaterial.ANDESITE);
      ((TrackBlockEntity) level.getBlockEntity(qs[i])).addConnection(seg);
      ((TrackBlockEntity) level.getBlockEntity(qs[i + 1])).addConnection(seg.secondary());
    }
    for (BlockPos q : qs) {
      ((TrackBlockEntity) level.getBlockEntity(q)).tilt.tryApplySmoothing();
    }
    TrackBlockEntity be0 = (TrackBlockEntity) level.getBlockEntity(qs[0]);
    TrackBlockEntity be1 = (TrackBlockEntity) level.getBlockEntity(qs[1]);
    TrackBlockEntity be2 = (TrackBlockEntity) level.getBlockEntity(qs[2]);
    TrackBlockEntity be3 = (TrackBlockEntity) level.getBlockEntity(qs[3]);
    h.assertTrue(
        SpatialTrackSmoothing.isCenterSmoothed(be1) && SpatialTrackSmoothing.isCenterSmoothed(be2),
        "Barrel roll interior anchors Q1 and Q2 must be center-smoothed");

    BezierConnection c01 = be0.getConnections().get(qs[1]);
    BezierConnection c12 = be1.getConnections().get(qs[2]);
    BezierConnection c23 = be2.getConnections().get(qs[3]);
    double r1 = SpatialCurves.twistRateSecond(c01);
    double r1Right = SpatialCurves.twistRateFirst(c12);
    double r2 = SpatialCurves.twistRateSecond(c12);
    double r2Right = SpatialCurves.twistRateFirst(c23);
    h.assertTrue(
        Math.abs(r1) > 0.1 && Math.abs(r1 - r1Right) < 1e-6,
        "Q1 twist rates must be nonzero and match: " + r1 + " vs " + r1Right);
    h.assertTrue(
        Math.abs(r2) > 0.1 && Math.abs(r2 - r2Right) < 1e-6,
        "Q2 twist rates must be nonzero and match: " + r2 + " vs " + r2Right);
    h.assertTrue(
        Math.abs(SpatialCurves.twistRateFirst(c01)) < 1e-9
            && Math.abs(SpatialCurves.twistRateSecond(c23)) < 1e-9,
        "Flat entry/exit endpoints must keep zero twist rate");

    double dt = 0.002;
    double leftVel =
        Math.acos(Math.clamp(c01.getNormal(1.0 - dt).dot(c01.getNormal(1.0)), -1.0, 1.0))
            / (c01.getLength() * dt);
    double rightVel =
        Math.acos(Math.clamp(c12.getNormal(0.0).dot(c12.getNormal(dt)), -1.0, 1.0))
            / (c12.getLength() * dt);
    h.assertTrue(
        leftVel > 0.1 && rightVel > 0.1 && Math.abs(leftVel - rightVel) < 0.02,
        "Roll angular velocity must remain continuous across Q1: " + leftVel + " vs " + rightVel);

    // NBT round-trip preserves TwistRate1 / TwistRate2.
    var saved = c12.write(qs[1]);
    BezierConnection reloaded = new BezierConnection(saved, qs[1]);
    h.assertTrue(
        Math.abs(SpatialCurves.twistRateFirst(reloaded) - r1Right) < 1e-9
            && Math.abs(SpatialCurves.twistRateSecond(reloaded) - r2) < 1e-9,
        "BezierConnection NBT round-trip lost twist rates");

    // Removing Q2->Q3 undoes Q2 and resets Q1's far end rate on c12 to 0.0 cleanly.
    be2.removeConnection(qs[3]);
    be3.removeConnection(qs[2]);
    be2.tick();
    h.assertTrue(
        !SpatialTrackSmoothing.isCenterSmoothed(be2) && SpatialTrackSmoothing.isCenterSmoothed(be1),
        "Breaking Q2->Q3 must undo Q2 while keeping Q1 smoothed");
    h.assertTrue(
        Math.abs(SpatialCurves.twistRateSecond(be1.getConnections().get(qs[2]))) < 1e-9,
        "Un-smoothed Q2 boundary must reset twistRateSecond on c12 to 0.0");

    // 2. 3D curved climbing spiral on stock ground TrackBlocks center-smooths middle node, while
    //    a straight collinear monotone 2D slope stays on vanilla TrackBlockEntityTilt.
    BlockPos spBase = origin.offset(24, 0, 0);
    BlockPos sp0 = spBase.offset(0, 0, 0);
    BlockPos sp1 = spBase.offset(8, 3, 8);
    BlockPos sp2 = spBase.offset(16, 6, 16);
    BlockPos[] sps = {sp0, sp1, sp2};
    TrackShape[] spShapes = {TrackShape.ZO, TrackShape.XO, TrackShape.ZO};
    Vec3[] spOut = {new Vec3(0, 0, 1), new Vec3(1, 0, 0), new Vec3(0, 0, 1)};
    for (int i = 0; i < 3; i++) {
      level.setBlockAndUpdate(sps[i].below(), Blocks.SMOOTH_STONE.defaultBlockState());
      level.setBlockAndUpdate(
          sps[i],
          TrackMaterial.ANDESITE
              .getBlock()
              .defaultBlockState()
              .setValue(TrackBlock.SHAPE, spShapes[i])
              .setValue(TrackBlock.HAS_BE, true));
    }
    for (int i = 0; i < 2; i++) {
      Vec3 a0 = spOut[i];
      Vec3 a1 = spOut[i + 1].scale(-1.0);
      BezierConnection seg =
          new BezierConnection(
              Couple.create(sps[i], sps[i + 1]),
              Couple.create(
                  Vec3.atBottomCenterOf(sps[i]).add(a0.scale(0.5)),
                  Vec3.atBottomCenterOf(sps[i + 1]).add(a1.scale(0.5))),
              Couple.create(a0, a1),
              Couple.create(new Vec3(0, 1, 0), new Vec3(0, 1, 0)),
              true,
              false,
              TrackMaterial.ANDESITE);
      ((TrackBlockEntity) level.getBlockEntity(sps[i])).addConnection(seg);
      ((TrackBlockEntity) level.getBlockEntity(sps[i + 1])).addConnection(seg.secondary());
    }
    ((TrackBlockEntity) level.getBlockEntity(sp1)).tilt.tryApplySmoothing();
    h.assertTrue(
        SpatialTrackSmoothing.isCenterSmoothed((TrackBlockEntity) level.getBlockEntity(sp1)),
        "3D curved climbing spiral on stock TrackBlock must be center-smoothed");

    // 3. Straight collinear monotone 2D stock slope stays on vanilla TrackBlockEntityTilt, then
    //    extending it onto a wall curve cleanly absorbs both interior nodes into 3D smoothing.
    BlockPos stBase = origin.offset(56, 0, 0);
    BlockPos st0 = stBase.offset(0, 0, 0);
    BlockPos st1 = stBase.offset(0, 2, 8);
    BlockPos st2 = stBase.offset(0, 4, 16);
    BlockPos[] sts = {st0, st1, st2};
    for (BlockPos p : sts) {
      level.setBlockAndUpdate(p.below(), Blocks.SMOOTH_STONE.defaultBlockState());
      level.setBlockAndUpdate(
          p,
          TrackMaterial.ANDESITE
              .getBlock()
              .defaultBlockState()
              .setValue(TrackBlock.SHAPE, TrackShape.ZO)
              .setValue(TrackBlock.HAS_BE, true));
    }
    for (int i = 0; i < 2; i++) {
      BezierConnection seg =
          new BezierConnection(
              Couple.create(sts[i], sts[i + 1]),
              Couple.create(
                  Vec3.atBottomCenterOf(sts[i]).add(fwd.scale(0.5)),
                  Vec3.atBottomCenterOf(sts[i + 1]).add(bwd.scale(0.5))),
              Couple.create(fwd, bwd),
              Couple.create(new Vec3(0, 1, 0), new Vec3(0, 1, 0)),
              true,
              false,
              TrackMaterial.ANDESITE);
      ((TrackBlockEntity) level.getBlockEntity(sts[i])).addConnection(seg);
      ((TrackBlockEntity) level.getBlockEntity(sts[i + 1])).addConnection(seg.secondary());
    }
    TrackBlockEntity stBe1 = (TrackBlockEntity) level.getBlockEntity(st1);
    stBe1.tilt.tryApplySmoothing();
    h.assertTrue(
        !SpatialTrackSmoothing.isCenterSmoothed(stBe1) && stBe1.isTilted(),
        "Pure straight collinear monotone 2D stock slope must stay on vanilla tilt");

    // Extend st2 onto a NORTH wall anchor st3 -> both st1 and st2 must absorb into 3D smoothing.
    BlockPos st3 = stBase.offset(0, 14, 28);
    level.setBlockAndUpdate(st3.relative(Direction.SOUTH), Blocks.SMOOTH_STONE.defaultBlockState());
    level.setBlockAndUpdate(
        st3,
        MRAContent.SPATIAL_TRACK_ANCHOR
            .get()
            .defaultBlockState()
            .setValue(SpatialTrackBlock.NORMAL, Direction.NORTH)
            .setValue(TrackBlock.SHAPE, TrackShape.ZO)
            .setValue(SpatialTrackBlock.RATIONAL_LANE, 0)
            .setValue(TrackBlock.HAS_BE, true));
    Vec3 st3In = new Vec3(0, -1, 0);
    BezierConnection wallSeg =
        new BezierConnection(
            Couple.create(st2, st3),
            Couple.create(
                Vec3.atBottomCenterOf(st2).add(fwd.scale(0.5)),
                SpatialPlane.faceCenter(st3, Direction.NORTH).add(st3In.scale(0.5))),
            Couple.create(fwd, st3In),
            Couple.create(new Vec3(0, 1, 0), Vec3.atLowerCornerOf(Direction.NORTH.getNormal())),
            true,
            false,
            TrackMaterial.ANDESITE);
    TrackBlockEntity stBe2 = (TrackBlockEntity) level.getBlockEntity(st2);
    TrackBlockEntity stBe3 = (TrackBlockEntity) level.getBlockEntity(st3);
    stBe2.addConnection(wallSeg);
    stBe3.addConnection(wallSeg.secondary());
    stBe2.tilt.tryApplySmoothing();
    h.assertTrue(
        SpatialTrackSmoothing.isCenterSmoothed(stBe1)
            && SpatialTrackSmoothing.isCenterSmoothed(stBe2),
        "Extending vanilla-tilted slope into wall curve must absorb both interior nodes into 3D"
            + " smoothing");
    h.succeed();
  }

  private static void setForcedChunks(
      net.minecraft.server.level.ServerLevel level,
      int minChunkX,
      int maxChunkX,
      int minChunkZ,
      int maxChunkZ,
      boolean forced) {
    for (int cx = minChunkX; cx <= maxChunkX; cx++) {
      for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
        level.setChunkForced(cx, cz, forced);
      }
    }
  }
}
