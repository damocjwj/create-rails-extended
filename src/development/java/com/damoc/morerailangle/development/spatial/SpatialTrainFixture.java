/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.spatial;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.Create;
import com.simibubi.create.content.contraptions.actors.trainControls.ControlsBlock;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import com.simibubi.create.content.trains.track.TrackPropagator;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

/** Uses actual world blocks, glue, a station and StationBlockEntity.assemble(). */
public final class SpatialTrainFixture {
  public static final String PREFIX = "MRA spatial / ";

  private SpatialTrainFixture() {}

  public static StationBlockEntity prepare(ServerLevel level, boolean roll, int count) {
    return prepare(level, roll, count, true);
  }

  public static StationBlockEntity prepare(
      ServerLevel level, boolean roll, int count, boolean twoBogeys) {
    return prepare(level, roll, count, twoBogeys, BlockPos.ZERO);
  }

  public static StationBlockEntity prepare(
      ServerLevel level, boolean roll, int count, boolean twoBogeys, BlockPos origin) {
    int ox = origin.getX();
    int oy = origin.getY();
    int z = origin.getZ() + (roll ? SpatialRoutes.ROLL_Z : 0);
    int trackY = oy + SpatialRoutes.HEIGHT;
    // Clear previous fixture volume so repeated GameTests in the same world remain isolated.
    for (int x = ox + 10; x <= ox + 44; x++) {
      for (int y = trackY + 1; y <= trackY + 4; y++) {
        for (int dz = -2; dz <= 2; dz++) {
          level.removeBlock(new BlockPos(x, y, z + dz), false);
        }
      }
    }
    for (SuperGlueEntity glue :
        level.getEntitiesOfClass(
            SuperGlueEntity.class, new AABB(ox + 8, trackY, z - 3, ox + 45, trackY + 6, z + 3))) {
      glue.discard();
    }

    var stationPos = new BlockPos(ox + 41, trackY + 1, z + 3);
    level.setBlockAndUpdate(stationPos.below(), Blocks.SMOOTH_STONE.defaultBlockState());
    level.setBlockAndUpdate(stationPos, AllBlocks.TRACK_STATION.getDefaultState());
    var station = (StationBlockEntity) level.getBlockEntity(stationPos);
    var target = new CompoundTag();
    target.put(
        "TargetTrack",
        NbtUtils.writeBlockPos(new BlockPos(ox + 41, trackY, z).subtract(stationPos)));
    target.putBoolean("TargetDirection", false);
    target.putBoolean("Ortho", true);
    station.edgePoint.read(target, level.registryAccess(), false);
    station.notifyUpdate();
    for (int carriage = 0; carriage < count; carriage++) {
      int front = ox + 40 - carriage * 12;
      int back = twoBogeys ? front - 6 : front - 2;
      if (twoBogeys) {
        for (int x : new int[] {front, back}) {
          level.setBlockAndUpdate(
              new BlockPos(x, trackY + 1, z),
              AllBlocks.SMALL_BOGEY
                  .getDefaultState()
                  .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X));
        }
      } else {
        level.setBlockAndUpdate(
            new BlockPos(front, trackY + 1, z),
            AllBlocks.SMALL_BOGEY
                .getDefaultState()
                .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X));
      }
      for (int x = back; x <= front; x++) {
        for (int dz = -1; dz <= 1; dz++) {
          level.setBlockAndUpdate(
              new BlockPos(x, trackY + 2, z + dz),
              (dz < 0 ? Blocks.BLUE_CONCRETE : Blocks.YELLOW_CONCRETE).defaultBlockState());
        }
      }
      level.setBlockAndUpdate(
          new BlockPos(front, trackY + 3, z),
          AllBlocks.TRAIN_CONTROLS
              .getDefaultState()
              .setValue(ControlsBlock.FACING, Direction.EAST));
      level.setBlockAndUpdate(
          new BlockPos(back, trackY + 3, z),
          AllBlocks.TRAIN_CONTROLS
              .getDefaultState()
              .setValue(ControlsBlock.FACING, Direction.WEST));
      level.setBlockAndUpdate(
          new BlockPos(front, trackY + 3, z - 1), Blocks.RED_CONCRETE.defaultBlockState());
      level.addFreshEntity(
          new SuperGlueEntity(
              level, new AABB(back, trackY + 1, z - 1, front + 1, trackY + 4, z + 2)));
    }
    TrackPropagator.onRailAdded(
        level,
        new BlockPos(ox + 41, trackY, z),
        level.getBlockState(new BlockPos(ox + 41, trackY, z)));
    return station;
  }

  public static Train assemble(
      ServerLevel level, StationBlockEntity station, int count, boolean roll) {
    return assemble(level, station, count, roll, true, "");
  }

  public static Train assemble(
      ServerLevel level, StationBlockEntity station, int count, boolean roll, boolean twoBogeys) {
    return assemble(level, station, count, roll, twoBogeys, "");
  }

  public static Train assemble(
      ServerLevel level,
      StationBlockEntity station,
      int count,
      boolean roll,
      boolean twoBogeys,
      String suffix) {
    if (station.getStation() == null) {
      throw new IllegalStateException("Ground station has no graph location");
    }
    if (!station.enterAssemblyMode(null)) {
      throw new IllegalStateException("Cannot enter ordinary station assembly mode");
    }
    var name =
        PREFIX
            + (roll ? "roll" : "climb")
            + " / "
            + count
            + (twoBogeys ? "" : " / single-bogey")
            + (suffix == null || suffix.isEmpty() ? "" : " / " + suffix);
    station.lastDisassembledTrainName = Component.literal(name);
    station.assemble(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)));
    var train =
        Create.RAILWAYS.trains.values().stream()
            .filter(t -> t.name.getString().equals(name))
            .findFirst()
            .orElseThrow(
                () ->
                    new IllegalStateException(
                        "Station assembly failed: "
                            + station.saveWithoutMetadata(level.registryAccess())));
    if (train.carriages.size() != count
        || train.carriages.stream().anyMatch(c -> c.isOnTwoBogeys() != twoBogeys)) {
      throw new IllegalStateException("Wrong real carriage/bogey count");
    }
    station.exitAssemblyMode();
    train.leaveStation();
    return train;
  }

  public static boolean owns(Train train) {
    return train != null && train.name.getString().startsWith(PREFIX);
  }
}
