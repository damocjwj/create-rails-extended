/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.spatial;

import com.damoc.morerailangle.registry.MRAContent;
import com.damoc.morerailangle.track.AngleLockState;
import com.damoc.morerailangle.track.RationalAxis;
import com.damoc.morerailangle.track.RationalTrackBlock;
import com.damoc.morerailangle.track.TrackAngleResolver;
import com.damoc.morerailangle.track.spatial.SpatialPlane;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlock;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.Create;
import com.simibubi.create.content.contraptions.actors.trainControls.ControlsBlock;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackPropagator;
import com.simibubi.create.content.trains.track.TrackShape;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Builds inner (tunnel) and outer (pillar-wrapped girder) multi-ratio helical test fixtures. */
public final class SpatialHelixRoutes {
  public static final int INNER_HEIGHT = 80;
  public static final int OUTER_CENTER_HEIGHT = 100;
  public static final int INNER_RADIUS = 12;
  public static final int OUTER_RADIUS = 10;
  public static final int QUARTER_PITCH = 14;

  private SpatialHelixRoutes() {}

  public record HelixFixture(
      String name,
      StationBlockEntity station,
      List<BlockPos> nodes,
      List<BezierConnection> curves,
      Vec3 axisCenter,
      int exitX,
      int stagingY,
      int stagingZ) {}

  public static HelixFixture buildInner(
      ServerLevel level, BlockPos origin, @Nullable Player interactivePlayer) {
    int ox = origin.getX();
    int baseY = origin.getY() + INNER_HEIGHT;
    int baseZ = origin.getZ();
    forceChunks(level, ox - 56, ox + 116, baseZ - 24, baseZ + 24);

    // Build light open tunnel ring markers around the inner helix axis (leaving viewing gaps).
    int cy = baseY + INNER_RADIUS;
    for (int i = 0; i < 4; i++) {
      int rx = ox + i * QUARTER_PITCH;
      for (int deg = 0; deg < 360; deg += 15) {
        if (deg > 205 && deg < 335 && i % 2 == 1) {
          continue;
        }
        double rad = Math.toRadians(deg);
        int dy = (int) Math.round(Math.sin(rad) * (INNER_RADIUS + 2));
        int dz = (int) Math.round(Math.cos(rad) * (INNER_RADIUS + 2));
        level.setBlockAndUpdate(
            new BlockPos(rx, cy + dy, baseZ + dz), Blocks.SMOOTH_STONE.defaultBlockState());
      }
    }

    BlockPos p0 = new BlockPos(ox, baseY, baseZ);
    BlockPos p1 = new BlockPos(ox + QUARTER_PITCH, baseY + INNER_RADIUS, baseZ + INNER_RADIUS);
    BlockPos p2 = new BlockPos(ox + 2 * QUARTER_PITCH, baseY + 2 * INNER_RADIUS, baseZ);
    BlockPos p3 = new BlockPos(ox + 3 * QUARTER_PITCH, baseY + INNER_RADIUS, baseZ - INNER_RADIUS);
    BlockPos p4 = new BlockPos(ox + 4 * QUARTER_PITCH, baseY, baseZ);
    List<BlockPos> nodes = List.of(p0, p1, p2, p3, p4);
    Direction[] faces = {
      Direction.UP, Direction.NORTH, Direction.DOWN, Direction.SOUTH, Direction.UP
    };
    for (int i = 0; i < nodes.size(); i++) {
      level.setBlockAndUpdate(
          nodes.get(i).relative(faces[i].getOpposite()), Blocks.SMOOTH_STONE.defaultBlockState());
      level.removeBlock(nodes.get(i), false);
    }

    RationalAxis axis = RationalAxis.X2_Z1;
    List<BezierConnection> curves = new ArrayList<>();
    if (interactivePlayer != null) {
      interactivePlayer.setYRot(-90.0f);
      interactivePlayer.setXRot(0.0f);
      // Lock ground-range angle (0..19) and reuse it seamlessly across UP/NORTH/DOWN/SOUTH/UP!
      int groundLockIdx = TrackAngleResolver.indexOf(new Vec3(axis.dx(), 0, axis.dz()));
      AngleLockState.accept(interactivePlayer, 10, InteractionHand.MAIN_HAND, groundLockIdx);
      for (int i = 0; i < 4; i++) {
        clickFace(interactivePlayer, nodes.get(i), faces[i]);
      }
      for (int i = 0; i < 3; i++) {
        clickBlock(interactivePlayer, nodes.get(i), faces[i]);
        clickBlock(interactivePlayer, nodes.get(i + 1), faces[i + 1]);
        requireNoConnecting(interactivePlayer, "inner helix q" + i);
      }
      // Leave p4 as air and click p4.below() UP to test Wall SOUTH -> Ground Rational 2:1!
      clickBlock(interactivePlayer, p3, Direction.SOUTH);
      clickFace(interactivePlayer, p4, Direction.UP);
      requireNoConnecting(interactivePlayer, "inner helix q3 wall->ground rational");
      if (!(level.getBlockState(p4).getBlock() instanceof RationalTrackBlock)
          || level.getBlockState(p4).getValue(RationalTrackBlock.AXIS) != axis) {
        throw new IllegalStateException(
            "Wall SOUTH -> Ground Rational 2:1 failed at " + p4 + ": " + level.getBlockState(p4));
      }
      AngleLockState.clear(interactivePlayer);
    } else {
      for (int i = 0; i < nodes.size(); i++) {
        placeAxisNode(level, nodes.get(i), faces[i], axis);
      }
      for (int i = 0; i < 4; i++) {
        curves.add(
            connectAxisNodes(
                level, nodes.get(i), faces[i], nodes.get(i + 1), faces[i + 1], axis, false));
      }
    }

    if (curves.isEmpty()) {
      for (int i = 0; i < 4; i++) {
        TrackBlockEntity be = (TrackBlockEntity) level.getBlockEntity(nodes.get(i));
        BezierConnection bc = be == null ? null : be.getConnections().get(nodes.get(i + 1));
        if (bc == null) {
          throw new IllegalStateException("Missing inner helix curve q" + i);
        }
        curves.add(bc);
      }
    }

    // Build ground XO staging & exit tracks connected smoothly to p0 and p4.
    int stagingZ = baseZ - 6;
    int exitZ = baseZ + 6;
    BlockPos entryEnd = new BlockPos(ox - 24, baseY, stagingZ);
    BlockPos exitStart = new BlockPos(ox + 4 * QUARTER_PITCH + 24, baseY, exitZ);
    for (int x = ox - 46; x <= entryEnd.getX(); x++) {
      placeGroundXO(level, new BlockPos(x, baseY, stagingZ));
    }
    for (int x = exitStart.getX(); x <= ox + 4 * QUARTER_PITCH + 52; x++) {
      placeGroundXO(level, new BlockPos(x, baseY, exitZ));
    }
    connectGroundToAxis(level, entryEnd, new Vec3(1, 0, 0), p0, axis, -1);
    connectGroundToAxis(level, exitStart, new Vec3(-1, 0, 0), p4, axis, 1);

    curves.clear();
    for (int i = 0; i < 4; i++) {
      TrackBlockEntity be = (TrackBlockEntity) level.getBlockEntity(nodes.get(i));
      BezierConnection bc = be == null ? null : be.getConnections().get(nodes.get(i + 1));
      if (bc == null) {
        throw new IllegalStateException("Missing inner helix curve q" + i);
      }
      curves.add(bc);
    }

    StationBlockEntity station =
        prepareTwoCarriageTrain(level, entryEnd.getX() - 1, baseY, stagingZ);
    for (BlockPos node : nodes) {
      TrackPropagator.onRailAdded(level, node, level.getBlockState(node));
    }
    TrackPropagator.onRailAdded(level, entryEnd, level.getBlockState(entryEnd));
    TrackPropagator.onRailAdded(level, exitStart, level.getBlockState(exitStart));
    return new HelixFixture(
        "inner",
        station,
        nodes,
        curves,
        new Vec3(ox + 2 * QUARTER_PITCH, baseY + INNER_RADIUS, baseZ + 0.5),
        exitStart.getX() + 18,
        baseY,
        stagingZ);
  }

  public static HelixFixture buildOuter(
      ServerLevel level, BlockPos origin, @Nullable Player interactivePlayer) {
    int ox = origin.getX();
    int cy = origin.getY() + OUTER_CENTER_HEIGHT;
    int cz = origin.getZ();
    forceChunks(level, ox - 56, ox + 116, cz - 24, cz + 24);

    // Cylindrical stone pillar core (radius 6) completely inside track radius 10.
    for (int x = ox - 2; x <= ox + 4 * QUARTER_PITCH + 2; x++) {
      for (int dy = -6; dy <= 6; dy++) {
        for (int dz = -6; dz <= 6; dz++) {
          if (dy * dy + dz * dz <= 38) {
            level.setBlockAndUpdate(
                new BlockPos(x, cy + dy, cz + dz), Blocks.SMOOTH_STONE.defaultBlockState());
          }
        }
      }
    }

    BlockPos p0 = new BlockPos(ox, cy + OUTER_RADIUS, cz);
    BlockPos p1 = new BlockPos(ox + QUARTER_PITCH, cy, cz + OUTER_RADIUS);
    BlockPos p2 = new BlockPos(ox + 2 * QUARTER_PITCH, cy - OUTER_RADIUS, cz);
    BlockPos p3 = new BlockPos(ox + 3 * QUARTER_PITCH, cy, cz - OUTER_RADIUS);
    BlockPos p4 = new BlockPos(ox + 4 * QUARTER_PITCH, cy + OUTER_RADIUS, cz);
    List<BlockPos> nodes = List.of(p0, p1, p2, p3, p4);
    Direction[] faces = {
      Direction.UP, Direction.SOUTH, Direction.DOWN, Direction.NORTH, Direction.UP
    };
    // Short radial struts connecting the central pillar to each outer mounting block.
    for (int i = 0; i < nodes.size(); i++) {
      Direction opp = faces[i].getOpposite();
      for (int step = 1; step <= 4; step++) {
        level.setBlockAndUpdate(
            nodes.get(i).relative(opp, step), Blocks.STONE_BRICKS.defaultBlockState());
      }
      level.removeBlock(nodes.get(i), false);
    }

    RationalAxis axis = RationalAxis.X4_Z3;
    List<BezierConnection> curves = new ArrayList<>();
    if (interactivePlayer != null) {
      interactivePlayer.setYRot(-90.0f);
      interactivePlayer.setXRot(0.0f);
      interactivePlayer.setItemInHand(InteractionHand.OFF_HAND, AllBlocks.METAL_GIRDER.asStack(64));
      int lockIdx =
          AngleLockState.SPATIAL_AXIS_OFFSET
              + TrackAngleResolver.indexOf(new Vec3(axis.dx(), 0, axis.dz()));
      AngleLockState.accept(interactivePlayer, 20, InteractionHand.MAIN_HAND, lockIdx);
      for (int i = 0; i < nodes.size(); i++) {
        clickFace(interactivePlayer, nodes.get(i), faces[i]);
      }
      for (int i = 0; i < 4; i++) {
        clickBlock(interactivePlayer, nodes.get(i), faces[i]);
        clickBlock(interactivePlayer, nodes.get(i + 1), faces[i + 1]);
        requireNoConnecting(interactivePlayer, "outer girder helix q" + i);
      }
      AngleLockState.clear(interactivePlayer);
    } else {
      for (int i = 0; i < nodes.size(); i++) {
        placeAxisNode(level, nodes.get(i), faces[i], axis);
      }
      for (int i = 0; i < 4; i++) {
        curves.add(
            connectAxisNodes(
                level, nodes.get(i), faces[i], nodes.get(i + 1), faces[i + 1], axis, true));
      }
    }

    if (curves.isEmpty()) {
      for (int i = 0; i < 4; i++) {
        TrackBlockEntity be = (TrackBlockEntity) level.getBlockEntity(nodes.get(i));
        BezierConnection bc = be == null ? null : be.getConnections().get(nodes.get(i + 1));
        if (bc == null) {
          throw new IllegalStateException("Missing outer helix curve q" + i);
        }
        curves.add(bc);
      }
    }

    int trackY = cy + OUTER_RADIUS;
    int stagingZ = cz - 6;
    int exitZ = cz + 6;
    BlockPos entryEnd = new BlockPos(ox - 18, trackY, stagingZ);
    BlockPos exitStart = new BlockPos(ox + 4 * QUARTER_PITCH + 18, trackY, exitZ);
    for (int x = ox - 46; x <= entryEnd.getX(); x++) {
      placeGroundXO(level, new BlockPos(x, trackY, stagingZ));
    }
    for (int x = exitStart.getX(); x <= ox + 4 * QUARTER_PITCH + 46; x++) {
      placeGroundXO(level, new BlockPos(x, trackY, exitZ));
    }
    connectGroundToAxis(level, entryEnd, new Vec3(1, 0, 0), p0, axis, -1);
    connectGroundToAxis(level, exitStart, new Vec3(-1, 0, 0), p4, axis, 1);

    curves.clear();
    for (int i = 0; i < 4; i++) {
      TrackBlockEntity be = (TrackBlockEntity) level.getBlockEntity(nodes.get(i));
      BezierConnection bc = be == null ? null : be.getConnections().get(nodes.get(i + 1));
      if (bc == null) {
        throw new IllegalStateException("Missing outer helix curve q" + i);
      }
      curves.add(bc);
    }

    StationBlockEntity station =
        prepareTwoCarriageTrain(level, entryEnd.getX() - 1, trackY, stagingZ);
    for (BlockPos node : nodes) {
      TrackPropagator.onRailAdded(level, node, level.getBlockState(node));
    }
    TrackPropagator.onRailAdded(level, entryEnd, level.getBlockState(entryEnd));
    TrackPropagator.onRailAdded(level, exitStart, level.getBlockState(exitStart));
    return new HelixFixture(
        "outer",
        station,
        nodes,
        curves,
        new Vec3(ox + 2 * QUARTER_PITCH, cy + 0.5, cz + 0.5),
        exitStart.getX() + 18,
        trackY,
        stagingZ);
  }

  public static Train assemble(ServerLevel level, HelixFixture fixture, String suffix) {
    StationBlockEntity station = fixture.station();
    if (station.getStation() == null) {
      throw new IllegalStateException("Helix station has no graph location for " + fixture.name());
    }
    if (!station.enterAssemblyMode(null)) {
      throw new IllegalStateException("Cannot enter assembly mode for " + fixture.name());
    }
    String name = SpatialTrainFixture.PREFIX + "helix-" + fixture.name() + " / " + suffix;
    station.lastDisassembledTrainName = Component.literal(name);
    station.assemble(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)));
    Train train =
        Create.RAILWAYS.trains.values().stream()
            .filter(t -> t.name.getString().equals(name))
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("Helix assembly failed: " + name));
    if (train.carriages.size() != 2) {
      throw new IllegalStateException(
          "Expected 2 carriages on helix train, got " + train.carriages.size());
    }
    station.exitAssemblyMode();
    train.leaveStation();
    return train;
  }

  private static StationBlockEntity prepareTwoCarriageTrain(
      ServerLevel level, int stationX, int trackY, int trackZ) {
    BlockPos stationPos = new BlockPos(stationX, trackY + 1, trackZ + 3);
    level.setBlockAndUpdate(stationPos.below(), Blocks.SMOOTH_STONE.defaultBlockState());
    level.setBlockAndUpdate(stationPos, AllBlocks.TRACK_STATION.getDefaultState());
    StationBlockEntity station = (StationBlockEntity) level.getBlockEntity(stationPos);
    CompoundTag target = new CompoundTag();
    target.put(
        "TargetTrack",
        NbtUtils.writeBlockPos(new BlockPos(stationX, trackY, trackZ).subtract(stationPos)));
    target.putBoolean("TargetDirection", false);
    target.putBoolean("Ortho", true);
    station.edgePoint.read(target, level.registryAccess(), false);
    station.notifyUpdate();

    for (int carriage = 0; carriage < 2; carriage++) {
      int front = stationX - 1 - carriage * 10;
      int back = front - 6;
      for (int x : new int[] {front, back}) {
        level.setBlockAndUpdate(
            new BlockPos(x, trackY + 1, trackZ),
            AllBlocks.SMALL_BOGEY
                .getDefaultState()
                .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X));
      }
      for (int x = back; x <= front; x++) {
        for (int dz = -1; dz <= 1; dz++) {
          level.setBlockAndUpdate(
              new BlockPos(x, trackY + 2, trackZ + dz),
              (dz < 0 ? Blocks.CYAN_CONCRETE : Blocks.ORANGE_CONCRETE).defaultBlockState());
        }
      }
      level.setBlockAndUpdate(
          new BlockPos(front, trackY + 3, trackZ),
          AllBlocks.TRAIN_CONTROLS
              .getDefaultState()
              .setValue(ControlsBlock.FACING, Direction.EAST));
      level.setBlockAndUpdate(
          new BlockPos(back, trackY + 3, trackZ),
          AllBlocks.TRAIN_CONTROLS
              .getDefaultState()
              .setValue(ControlsBlock.FACING, Direction.WEST));
      level.addFreshEntity(
          new SuperGlueEntity(
              level, new AABB(back, trackY + 1, trackZ - 1, front + 1, trackY + 4, trackZ + 2)));
    }
    TrackPropagator.onRailAdded(
        level,
        new BlockPos(stationX, trackY, trackZ),
        level.getBlockState(new BlockPos(stationX, trackY, trackZ)));
    return station;
  }

  private static void placeGroundXO(ServerLevel level, BlockPos pos) {
    level.setBlockAndUpdate(pos.below(), Blocks.SMOOTH_STONE.defaultBlockState());
    level.setBlockAndUpdate(
        pos,
        AllBlocks.TRACK
            .getDefaultState()
            .setValue(TrackBlock.SHAPE, TrackShape.XO)
            .setValue(TrackBlock.HAS_BE, true));
  }

  private static void placeAxisNode(
      ServerLevel level, BlockPos pos, Direction face, RationalAxis axis) {
    if (face == Direction.UP) {
      level.setBlockAndUpdate(
          pos,
          MRAContent.RATIONAL_TRACK_ANCHOR
              .get()
              .defaultBlockState()
              .setValue(RationalTrackBlock.AXIS, axis)
              .setValue(TrackBlock.HAS_BE, true));
    } else {
      level.setBlockAndUpdate(
          pos,
          MRAContent.SPATIAL_TRACK_ANCHOR
              .get()
              .defaultBlockState()
              .setValue(SpatialTrackBlock.NORMAL, face)
              .setValue(TrackBlock.SHAPE, TrackShape.XO)
              .setValue(SpatialTrackBlock.RATIONAL_LANE, axis.ordinal() + 1)
              .setValue(TrackBlock.HAS_BE, true));
    }
  }

  private static BezierConnection connectAxisNodes(
      ServerLevel level,
      BlockPos p0,
      Direction f0,
      BlockPos p1,
      Direction f1,
      RationalAxis axis,
      boolean girder) {
    Vec3 a0 = SpatialPlane.toWorldVector(f0, axis.vector()).normalize();
    Vec3 a1 = SpatialPlane.toWorldVector(f1, axis.vector()).normalize().scale(-1.0);
    ITrackBlock t0 = (ITrackBlock) level.getBlockState(p0).getBlock();
    ITrackBlock t1 = (ITrackBlock) level.getBlockState(p1).getBlock();
    Vec3 s0 = t0.getCurveStart(level, p0, level.getBlockState(p0), a0);
    Vec3 s1 = t1.getCurveStart(level, p1, level.getBlockState(p1), a1);
    BezierConnection bc =
        new BezierConnection(
            Couple.create(p0, p1),
            Couple.create(s0, s1),
            Couple.create(a0, a1),
            Couple.create(
                Vec3.atLowerCornerOf(f0.getNormal()), Vec3.atLowerCornerOf(f1.getNormal())),
            true,
            girder,
            TrackMaterial.ANDESITE);
    ((TrackBlockEntity) level.getBlockEntity(p0)).addConnection(bc);
    ((TrackBlockEntity) level.getBlockEntity(p1)).addConnection(bc.secondary());
    ((TrackBlockEntity) level.getBlockEntity(p0)).tilt.tryApplySmoothing();
    ((TrackBlockEntity) level.getBlockEntity(p1)).tilt.tryApplySmoothing();
    return bc;
  }

  private static void connectGroundToAxis(
      ServerLevel level,
      BlockPos groundPos,
      Vec3 groundAxis,
      BlockPos axisPos,
      RationalAxis axis,
      int axisSign) {
    Vec3 aAxis = axis.vector().normalize().scale(axisSign);
    ITrackBlock tGround = (ITrackBlock) level.getBlockState(groundPos).getBlock();
    ITrackBlock tAxis = (ITrackBlock) level.getBlockState(axisPos).getBlock();
    Vec3 sGround =
        tGround.getCurveStart(level, groundPos, level.getBlockState(groundPos), groundAxis);
    Vec3 sAxis = tAxis.getCurveStart(level, axisPos, level.getBlockState(axisPos), aAxis);
    BezierConnection bc =
        new BezierConnection(
            Couple.create(axisPos, groundPos),
            Couple.create(sAxis, sGround),
            Couple.create(aAxis, groundAxis.normalize()),
            Couple.create(new Vec3(0, 1, 0), new Vec3(0, 1, 0)),
            true,
            false,
            TrackMaterial.ANDESITE);
    ((TrackBlockEntity) level.getBlockEntity(axisPos)).addConnection(bc);
    ((TrackBlockEntity) level.getBlockEntity(groundPos)).addConnection(bc.secondary());
    ((TrackBlockEntity) level.getBlockEntity(axisPos)).tilt.tryApplySmoothing();
    ((TrackBlockEntity) level.getBlockEntity(groundPos)).tilt.tryApplySmoothing();
  }

  public static void clickFace(Player player, BlockPos airTarget, Direction face) {
    BlockPos support = airTarget.relative(face.getOpposite());
    player
        .getMainHandItem()
        .useOn(
            new UseOnContext(
                player,
                InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(support), face, support, false)));
  }

  public static void clickBlock(Player player, BlockPos blockPos, Direction face) {
    player
        .getMainHandItem()
        .useOn(
            new UseOnContext(
                player,
                InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(blockPos), face, blockPos, false)));
  }

  private static void requireNoConnecting(Player player, String label) {
    if (player.getMainHandItem().has(AllDataComponents.TRACK_CONNECTING_FROM)) {
      throw new IllegalStateException("Track placement did not complete for " + label);
    }
  }

  private static void forceChunks(ServerLevel level, int minX, int maxX, int minZ, int maxZ) {
    for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
      for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
        level.setChunkForced(cx, cz, true);
      }
    }
  }
}
