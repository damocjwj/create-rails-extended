/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.gametest;

import com.damoc.morerailangle.development.spatial.SpatialRoutes;
import com.damoc.morerailangle.development.spatial.SpatialTrainFixture;
import com.damoc.morerailangle.registry.MRAContent;
import com.damoc.morerailangle.track.AngleLockState;
import com.damoc.morerailangle.track.CenteredCurve;
import com.damoc.morerailangle.track.LaneLocation;
import com.damoc.morerailangle.track.RationalAxis;
import com.damoc.morerailangle.track.TrackAngleResolver;
import com.damoc.morerailangle.track.TrackLane;
import com.damoc.morerailangle.track.spatial.SpatialPlane;
import com.damoc.morerailangle.track.spatial.SpatialPose;
import com.damoc.morerailangle.track.spatial.SpatialStraightLinks;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlock;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlockEntity;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.Create;
import com.simibubi.create.content.contraptions.StructureTransform;
import com.simibubi.create.content.schematics.SchematicExport;
import com.simibubi.create.content.schematics.SchematicItem;
import com.simibubi.create.content.schematics.SchematicPrinter;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackPropagator;
import com.simibubi.create.content.trains.track.TrackShape;
import com.simibubi.create.foundation.utility.BlockHelper;
import com.simibubi.create.foundation.utility.CreatePaths;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("morerailangle")
@PrefixGameTestTemplate(false)
public final class SpatialP2P3GameTests {
  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialP3Rational",
      timeoutTicks = 120)
  public static void wallAndCeilingRationalPlacementLinksCrossingsAnd3DCurve(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos origin = h.absolutePos(new BlockPos(0, 120, 620));
    for (int x = -14; x <= 14; x++) {
      for (int y = 0; y <= 10; y++) {
        level.setBlockAndUpdate(origin.offset(x, y, 1), Blocks.SMOOTH_STONE.defaultBlockState());
      }
      level.setBlockAndUpdate(origin.offset(x, 10, 0), Blocks.SMOOTH_STONE.defaultBlockState());
    }
    var player = h.makeMockPlayer(GameType.SURVIVAL);
    player.setItemInHand(InteractionHand.MAIN_HAND, TrackMaterial.ANDESITE.asStack(64));

    // Lock 2:1 rational angle on the NORTH wall.
    int rationalLock =
        AngleLockState.SPATIAL_AXIS_OFFSET + TrackAngleResolver.indexOf(new Vec3(2, 0, 1));
    AngleLockState.accept(player, 1, InteractionHand.MAIN_HAND, rationalLock);

    BlockPos wall0 = origin.offset(0, 2, 0);
    var placed =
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
    h.assertTrue(placed.consumesAction(), "Standalone 2:1 wall track placement failed");
    var state0 = level.getBlockState(wall0);
    h.assertTrue(
        state0.getBlock() instanceof SpatialTrackBlock
            && state0.getValue(SpatialTrackBlock.NORMAL) == Direction.NORTH
            && SpatialTrackBlock.rationalAxis(state0) == RationalAxis.X2_Z1,
        "Unexpected rational wall track state: " + state0);
    h.assertTrue(
        player.getMainHandItem().getCount() == 63,
        "Standalone rational wall track should cost 1, got count="
            + player.getMainHandItem().getCount());

    // Select wall0 and extend 2 primitives along (2, 1, 0): wall0 -> (2,3,0) -> (4,4,0).
    player
        .getMainHandItem()
        .useOn(
            new UseOnContext(
                player,
                InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(wall0), Direction.NORTH, wall0, false)));
    h.assertTrue(
        player.getMainHandItem().has(AllDataComponents.TRACK_CONNECTING_FROM),
        "Failed to select single-lane rational wall track");
    BlockPos wallMid = origin.offset(2, 3, 0);
    BlockPos wallEnd = origin.offset(4, 4, 0);
    player
        .getMainHandItem()
        .useOn(
            new UseOnContext(
                player,
                InteractionHand.MAIN_HAND,
                new BlockHitResult(
                    Vec3.atCenterOf(origin.offset(4, 4, 1)),
                    Direction.NORTH,
                    origin.offset(4, 4, 1),
                    false)));
    var midBe = SpatialTrackBlock.getAnchor(level, wallMid);
    h.assertTrue(
        midBe != null && midBe.hasAxis(RationalAxis.X2_Z1) && midBe.straightLinks().size() == 2,
        "Expected 2 reciprocal straight links on wall 2:1 midpoint");
    h.assertTrue(
        player.getMainHandItem().getCount() == 59,
        "Expected 2 * cost(2) = 4 tracks consumed for extension, remaining="
            + player.getMainHandItem().getCount());

    // Overlay a vertical stock ZO crossing lane at wallMid: (2,1,0) -> (2,5,0).
    int zoLock = AngleLockState.SPATIAL_AXIS_OFFSET + TrackAngleResolver.indexOf(new Vec3(0, 0, 1));
    AngleLockState.accept(player, 2, InteractionHand.MAIN_HAND, zoLock);
    BlockPos crossStart = origin.offset(2, 1, 0);
    player
        .getMainHandItem()
        .useOn(
            new UseOnContext(
                player,
                InteractionHand.MAIN_HAND,
                new BlockHitResult(
                    Vec3.atCenterOf(origin.offset(2, 1, 1)),
                    Direction.NORTH,
                    origin.offset(2, 1, 1),
                    false)));
    player
        .getMainHandItem()
        .useOn(
            new UseOnContext(
                player,
                InteractionHand.MAIN_HAND,
                new BlockHitResult(
                    Vec3.atCenterOf(crossStart), Direction.NORTH, crossStart, false)));
    player
        .getMainHandItem()
        .useOn(
            new UseOnContext(
                player,
                InteractionHand.MAIN_HAND,
                new BlockHitResult(
                    Vec3.atCenterOf(origin.offset(2, 5, 1)),
                    Direction.NORTH,
                    origin.offset(2, 5, 1),
                    false)));
    h.assertTrue(
        midBe.lanes().size() == 2,
        "Expected 2 crossing lanes on wall midpoint, got " + midBe.lanes().size());

    // Verify native junction start guard prevents starting a connection from wallMid.
    player
        .getMainHandItem()
        .useOn(
            new UseOnContext(
                player,
                InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(wallMid), Direction.NORTH, wallMid, false)));
    h.assertTrue(
        !player.getMainHandItem().has(AllDataComponents.TRACK_CONNECTING_FROM),
        "Junction guard must reject 2-lane spatial rational anchor");

    // Verify crossing lanes remain in separate TrackGraphs.
    TrackPropagator.onRailAdded(level, wall0, level.getBlockState(wall0));
    TrackPropagator.onRailAdded(level, crossStart, level.getBlockState(crossStart));
    var manager = Create.RAILWAYS.sided(level);
    TrackNodeLocation rationalLoc =
        LaneLocation.tag(
            SpatialPlane.nodeLocation(SpatialPlane.faceCenter(wallMid, Direction.NORTH)).in(level),
            TrackLane.of(RationalAxis.X2_Z1));
    TrackNodeLocation stockLoc =
        LaneLocation.tag(
            SpatialPlane.nodeLocation(SpatialPlane.faceCenter(wallMid, Direction.NORTH)).in(level),
            TrackLane.from(new Vec3(0, 0, 1)));
    TrackGraph gRational = manager.getGraph(level, rationalLoc);
    TrackGraph gStock = manager.getGraph(level, stockLoc);
    h.assertTrue(
        gRational != null && gStock != null && gRational != gStock,
        "Crossing rational and stock wall lanes must remain separate TrackGraphs");

    // Ground-to-wall 3D Bezier curve ending on a single-lane rational wall anchor.
    BlockPos groundEnd = origin.offset(-12, 2, -8);
    BlockPos wallCurveEnd = origin.offset(-2, 6, 0);
    level.setBlockAndUpdate(
        groundEnd,
        TrackMaterial.ANDESITE
            .getBlock()
            .defaultBlockState()
            .setValue(TrackBlock.SHAPE, TrackShape.XO)
            .setValue(TrackBlock.HAS_BE, true));
    level.setBlockAndUpdate(
        wallCurveEnd,
        MRAContent.SPATIAL_TRACK_ANCHOR
            .get()
            .defaultBlockState()
            .setValue(SpatialTrackBlock.NORMAL, Direction.NORTH)
            .setValue(TrackBlock.SHAPE, TrackShape.XO)
            .setValue(SpatialTrackBlock.RATIONAL_LANE, RationalAxis.X2_Z1.ordinal() + 1)
            .setValue(TrackBlock.HAS_BE, true));
    Vec3 gAxis = new Vec3(1, 0, 0);
    Vec3 wAxis =
        SpatialPlane.toWorldVector(Direction.NORTH, RationalAxis.X2_Z1.vector())
            .normalize()
            .scale(-1);
    BezierConnection curve =
        new BezierConnection(
            Couple.create(groundEnd, wallCurveEnd),
            Couple.create(
                Vec3.atBottomCenterOf(groundEnd).add(gAxis.scale(0.5)),
                SpatialPlane.corePort(wallCurveEnd, Direction.NORTH, wAxis)),
            Couple.create(gAxis, wAxis),
            Couple.create(new Vec3(0, 1, 0), new Vec3(0, 0, -1)),
            true,
            false,
            TrackMaterial.ANDESITE);
    h.assertTrue(CenteredCurve.active(curve), "3D rational wall curve must activate CenteredCurve");
    ((TrackBlockEntity) level.getBlockEntity(groundEnd)).addConnection(curve);
    ((TrackBlockEntity) level.getBlockEntity(wallCurveEnd)).addConnection(curve.secondary());
    TrackPropagator.onRailAdded(level, groundEnd, level.getBlockState(groundEnd));
    TrackPropagator.onRailAdded(level, wallCurveEnd, level.getBlockState(wallCurveEnd));
    TrackNodeLocation curveWallLoc =
        LaneLocation.tag(
            SpatialPlane.nodeLocation(SpatialPlane.faceCenter(wallCurveEnd, Direction.NORTH))
                .in(level),
            TrackLane.of(RationalAxis.X2_Z1));
    TrackGraph gCurveWall = manager.getGraph(level, curveWallLoc);
    h.assertTrue(
        gCurveWall != null && gCurveWall.locateNode(curveWallLoc) != null,
        "3D rational wall curve did not attach to LaneLocation-tagged wall node");

    // Ceiling rational track standalone placement (clear of the vertical wall at z = 1).
    level.setBlockAndUpdate(origin.offset(6, 10, -4), Blocks.SMOOTH_STONE.defaultBlockState());
    AngleLockState.accept(player, 3, InteractionHand.MAIN_HAND, rationalLock);
    BlockPos ceilPos = origin.offset(6, 9, -4);
    var ceilPlaced =
        player
            .getMainHandItem()
            .useOn(
                new UseOnContext(
                    player,
                    InteractionHand.MAIN_HAND,
                    new BlockHitResult(
                        Vec3.atCenterOf(origin.offset(6, 10, -4)),
                        Direction.DOWN,
                        origin.offset(6, 10, -4),
                        false)));
    h.assertTrue(
        ceilPlaced.consumesAction()
            && level.getBlockState(ceilPos).getValue(SpatialTrackBlock.NORMAL) == Direction.DOWN
            && SpatialTrackBlock.rationalAxis(level.getBlockState(ceilPos)) == RationalAxis.X2_Z1,
        "Ceiling 2:1 rational placement failed");

    // Breaking wallEnd removes reciprocal link and pops link refund item.
    int beforeDrops =
        level.getEntitiesOfClass(ItemEntity.class, new AABB(wallEnd).inflate(3)).stream()
            .mapToInt(e -> e.getItem().getCount())
            .sum();
    level.destroyBlock(wallEnd, true);
    int afterDrops =
        level.getEntitiesOfClass(ItemEntity.class, new AABB(wallEnd).inflate(3)).stream()
            .mapToInt(e -> e.getItem().getCount())
            .sum();
    h.assertTrue(
        !midBe.straightLinks().containsKey(wallEnd)
            && afterDrops - beforeDrops >= RationalAxis.X2_Z1.cost(),
        "Breaking linked wall primitive must remove peer link and refund cost, delta="
            + (afterDrops - beforeDrops));
    AngleLockState.clear(player);
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialP2Schematic",
      timeoutTicks = 120)
  public static void spatialSchematicExportTransformRequirementAndPrinting(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos origin = h.absolutePos(new BlockPos(0, 120, 680));
    BlockPos a = origin;
    BlockPos b = origin.offset(2, 1, 0);
    var state =
        MRAContent.SPATIAL_TRACK_ANCHOR
            .get()
            .defaultBlockState()
            .setValue(SpatialTrackBlock.NORMAL, Direction.NORTH)
            .setValue(TrackBlock.SHAPE, TrackShape.XO)
            .setValue(SpatialTrackBlock.RATIONAL_LANE, RationalAxis.X2_Z1.ordinal() + 1)
            .setValue(TrackBlock.HAS_BE, true);
    level.setBlockAndUpdate(a, state);
    level.setBlockAndUpdate(b, state);
    SpatialStraightLinks.connect(level, a, b, TrackMaterial.ANDESITE);

    // Export schematic, rotate CLOCKWISE_90 onto EAST wall, print via SchematicPrinter.
    BlockPos target = origin.offset(24, 0, 24);
    for (BlockPos p : BlockPos.betweenClosed(target.offset(-6, -2, -6), target.offset(6, 6, 6))) {
      level.removeBlock(p, false);
    }
    var saved =
        SchematicExport.saveSchematic(
            CreatePaths.UPLOADED_SCHEMATICS_DIR.resolve("mra_spatial_tests"),
            "spatial_rational_link",
            true,
            level,
            a,
            b);
    h.assertTrue(saved != null, "Spatial schematic export failed");
    ItemStack schematic =
        SchematicItem.create(level, "spatial_rational_link.nbt", "mra_spatial_tests");
    schematic.set(AllDataComponents.SCHEMATIC_OWNER, "mra_spatial_tests");
    schematic.set(AllDataComponents.SCHEMATIC_FILE, "spatial_rational_link.nbt");
    schematic.set(AllDataComponents.SCHEMATIC_ANCHOR, target);
    schematic.set(AllDataComponents.SCHEMATIC_ROTATION, Rotation.CLOCKWISE_90);
    schematic.set(AllDataComponents.SCHEMATIC_DEPLOYED, true);

    SchematicPrinter printer = new SchematicPrinter();
    printer.loadSchematic(schematic, level, false);
    h.assertTrue(printer.isLoaded() && !printer.isErrored(), "Spatial schematic load failed");
    int totalCost = 0;
    java.util.List<BlockPos> placedPositions = new java.util.ArrayList<>();
    while (printer.advanceCurrentPos()) {
      var req = printer.getCurrentRequirement();
      if (!req.isEmpty()) {
        for (var stack : req.getRequiredItems()) {
          totalCost += stack.stack.getCount();
        }
      }
      printer.handleCurrentTarget(
          (pos, s, be) -> {
            if (s.getBlock() instanceof SpatialTrackBlock) {
              placedPositions.add(pos.immutable());
            }
            level.setBlockAndUpdate(pos, s);
            if (be != null) {
              BlockEntity existing = level.getBlockEntity(pos);
              var data = be.saveWithFullMetadata(level.registryAccess());
              if (existing instanceof SpatialTrackBlockEntity sbe) {
                sbe.accept(BlockEntity.loadStatic(pos, s, data, level.registryAccess()));
              } else {
                BlockHelper.placeSchematicBlock(level, s, pos, ItemStack.EMPTY, data);
              }
            }
          },
          (pos, entity) -> {});
    }
    h.assertTrue(
        placedPositions.size() == 2,
        "Expected 2 spatial schematic blocks printed, got " + placedPositions.size());
    h.assertTrue(
        totalCost == RationalAxis.X2_Z1.cost() + 1,
        "Expected 2 lanes + 1 link surcharge = 3 tracks, got " + totalCost);
    var printedFirst = SpatialTrackBlock.getAnchor(level, placedPositions.getFirst());
    h.assertTrue(
        printedFirst != null
            && printedFirst.carrierFace() == Direction.EAST
            && printedFirst.straightLinks().size() == 1,
        "Rotated spatial schematic lost EAST normal or straight link");

    // Verify 3D StructureTransform around Direction.Axis.X (CLOCKWISE_90) preserves exact curve Y.
    BlockPos c1 = origin.offset(10, 4, 0);
    BlockPos c2 = origin.offset(10, 10, 0);
    Vec3 s1 = SpatialPlane.faceCenter(c1, Direction.NORTH).add(0, 0.5, 0);
    Vec3 s2 = SpatialPlane.faceCenter(c2, Direction.NORTH).add(0, -0.5, 0);
    BezierConnection verticalCurve =
        new BezierConnection(
            Couple.create(c1, c2),
            Couple.create(s1, s2),
            Couple.create(new Vec3(0, 1, 0), new Vec3(0, -1, 0)),
            Couple.create(new Vec3(0, 0, -1), new Vec3(0, 0, -1)),
            true,
            false,
            TrackMaterial.ANDESITE);
    var st =
        MRAContent.SPATIAL_TRACK_ANCHOR
            .get()
            .defaultBlockState()
            .setValue(SpatialTrackBlock.NORMAL, Direction.NORTH)
            .setValue(TrackBlock.SHAPE, TrackShape.ZO);
    level.setBlockAndUpdate(c1, st);
    var be3d = SpatialTrackBlock.getAnchor(level, c1);
    be3d.addConnection(verticalCurve);
    StructureTransform rotX =
        new StructureTransform(BlockPos.ZERO, Direction.Axis.X, Rotation.CLOCKWISE_90, null);
    var transformedState = ((SpatialTrackBlock) st.getBlock()).transform(st, rotX);
    be3d.transform(be3d, rotX);
    Direction expectedFace =
        SpatialPlane.normalFromVector(rotX.applyWithoutOffsetUncentered(new Vec3(0, 0, -1)));
    h.assertTrue(
        transformedState.getValue(SpatialTrackBlock.NORMAL) == expectedFace,
        "3D Axis.X StructureTransform rotated SpatialTrackBlock NORMAL incorrectly");
    var transformedCurve = be3d.getConnections().values().iterator().next();
    Vec3 expectedStart1 =
        Vec3.atCenterOf(c1)
            .add(rotX.applyWithoutOffsetUncentered(s1.subtract(Vec3.atCenterOf(c1))));
    h.assertTrue(
        transformedCurve.starts.getFirst().distanceTo(expectedStart1) < 1e-6,
        "3D Axis.X StructureTransform truncated spatial curve start: expected="
            + expectedStart1
            + " actual="
            + transformedCurve.starts.getFirst());
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialP2Passenger",
      timeoutTicks = 450)
  public static void spatialSeatedPassengerPositionAndSafeDismount(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos base = h.absolutePos(BlockPos.ZERO);
    BlockPos origin = new BlockPos(base.getX(), 0, base.getZ() + 192 - SpatialRoutes.ROLL_Z);
    SpatialRoutes.build(level, true, origin);
    var station = SpatialTrainFixture.prepare(level, true, 1, true, origin);
    int z = origin.getZ() + SpatialRoutes.ROLL_Z;
    int trackY = origin.getY() + SpatialRoutes.HEIGHT;
    // Put a seat inside the super-glued carriage volume before assembly.
    level.setBlockAndUpdate(
        new BlockPos(origin.getX() + 37, trackY + 3, z),
        AllBlocks.SEATS.get(DyeColor.RED).getDefaultState());

    AtomicInteger phase = new AtomicInteger(0);
    AtomicInteger counter = new AtomicInteger(0);
    AtomicReference<Train> trainRef = new AtomicReference<>();
    AtomicReference<Villager> villagerRef = new AtomicReference<>();
    h.onEachTick(
        () -> {
          int p = phase.get();
          if (p == 0) {
            if (counter.incrementAndGet() >= 20) {
              Train train =
                  SpatialTrainFixture.assemble(level, station, 1, true, true, "gt-p2-passenger");
              trainRef.set(train);
              phase.set(1);
            }
          } else if (p == 1) {
            Train train = trainRef.get();
            CarriageContraptionEntity cce = train.carriages.getFirst().anyAvailableEntity();
            if (cce != null) {
              Villager villager = EntityType.VILLAGER.create(level);
              villager.setPos(origin.getX() + 37, trackY + 4, z);
              level.addFreshEntity(villager);
              cce.addSittingPassenger(villager, 0);
              villagerRef.set(villager);
              train.speed = train.targetSpeed = 0.5;
              phase.set(2);
            }
          } else if (p == 2) {
            Train train = trainRef.get();
            train.speed = train.targetSpeed = 0.5;
            CarriageContraptionEntity cce = train.carriages.getFirst().anyAvailableEntity();
            SpatialPose pose = SpatialPose.active(cce);
            if (pose != null && pose.sample(1.0f) != null) {
              Vec3 up = pose.sample(1.0f).body().rotate(new Vec3(0, 1, 0));
              if (up.y < -0.95) {
                // Stop the train and let rideTick() settle for 3 ticks so we compare the exact
                // seated pose without the 0.5-block single-tick train travel offset.
                train.speed = 0;
                train.targetSpeed = 0;
                counter.set(0);
                phase.set(3);
              }
            }
          } else if (p == 3) {
            Train train = trainRef.get();
            train.speed = 0;
            train.targetSpeed = 0;
            if (counter.incrementAndGet() >= 3) {
              CarriageContraptionEntity cce = train.carriages.getFirst().anyAvailableEntity();
              Villager villager = villagerRef.get();
              BlockPos seatPos = cce.getContraption().getSeatOf(villager.getUUID());
              double ySize = villager.getBoundingBox().getYsize();
              double attachY = villager.getVehicleAttachmentPoint(cce).y;
              Vec3 localCenter =
                  Vec3.atLowerCornerOf(seatPos).add(0.5, 0.5 - attachY + ySize * 0.5, 0.5);
              Vec3 expectedCenter = cce.toGlobalVector(localCenter, 1.0f);
              double err = villager.getBoundingBox().getCenter().distanceTo(expectedCenter);
              h.assertTrue(
                  err < 0.05,
                  "Inverted seated passenger dropped from seat! error="
                      + err
                      + " actual="
                      + villager.getBoundingBox().getCenter()
                      + " expected="
                      + expectedCenter);

              // Block immediate dismount position with stone to verify safe dismount nudge.
              BlockPos seatBlock = BlockPos.containing(villager.position());
              level.setBlockAndUpdate(seatBlock, Blocks.STONE.defaultBlockState());
              level.setBlockAndUpdate(seatBlock.above(), Blocks.STONE.defaultBlockState());
              villager.stopRiding();
              Vec3 dismountPos = villager.position();
              boolean safe =
                  level.noCollision(
                      villager, villager.getLocalBoundsForPose(Pose.STANDING).move(dismountPos));
              villager.discard();
              level.removeBlock(seatBlock, false);
              level.removeBlock(seatBlock.above(), false);
              train.carriages.forEach(
                  c -> {
                    var e = c.anyAvailableEntity();
                    if (e != null) e.discard();
                  });
              Create.RAILWAYS.removeTrain(train.id);
              phase.set(4);
              h.assertTrue(
                  safe, "Dismounting inverted passenger placed entity inside solid collision");
              h.succeed();
            }
          }
        });
  }
}
