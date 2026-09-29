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
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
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
    int z = roll ? SpatialRoutes.ROLL_Z : 0;
    var stationPos = new BlockPos(41, 81, z + 3);
    level.setBlockAndUpdate(stationPos.below(), Blocks.SMOOTH_STONE.defaultBlockState());
    level.setBlockAndUpdate(stationPos, AllBlocks.TRACK_STATION.getDefaultState());
    var station = (StationBlockEntity) level.getBlockEntity(stationPos);
    var target = new CompoundTag();
    target.put("TargetTrack", NbtUtils.writeBlockPos(new BlockPos(41, 80, z).subtract(stationPos)));
    target.putBoolean("TargetDirection", false);
    target.putBoolean("Ortho", true);
    station.edgePoint.read(target, level.registryAccess(), false);
    station.notifyUpdate();
    for (int carriage = 0; carriage < count; carriage++) {
      int front = 40 - carriage * 12, back = front - 6;
      for (int x : new int[] {front, back})
        level.setBlockAndUpdate(
            new BlockPos(x, 81, z),
            AllBlocks.SMALL_BOGEY
                .getDefaultState()
                .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X));
      for (int x = back; x <= front; x++)
        for (int dz = -1; dz <= 1; dz++)
          level.setBlockAndUpdate(
              new BlockPos(x, 82, z + dz),
              (dz < 0 ? Blocks.BLUE_CONCRETE : Blocks.YELLOW_CONCRETE).defaultBlockState());
      level.setBlockAndUpdate(
          new BlockPos(front, 83, z),
          AllBlocks.TRAIN_CONTROLS
              .getDefaultState()
              .setValue(ControlsBlock.FACING, Direction.EAST));
      level.setBlockAndUpdate(
          new BlockPos(back, 83, z),
          AllBlocks.TRAIN_CONTROLS
              .getDefaultState()
              .setValue(ControlsBlock.FACING, Direction.WEST));
      level.setBlockAndUpdate(
          new BlockPos(front, 83, z - 1), Blocks.RED_CONCRETE.defaultBlockState());
      level.addFreshEntity(
          new SuperGlueEntity(level, new AABB(back, 81, z - 1, front + 1, 84, z + 2)));
    }
    TrackPropagator.onRailAdded(
        level, new BlockPos(41, 80, z), level.getBlockState(new BlockPos(41, 80, z)));
    return station;
  }

  public static Train assemble(
      ServerLevel level, StationBlockEntity station, int count, boolean roll) {
    if (station.getStation() == null)
      throw new IllegalStateException("Ground station has no graph location");
    if (!station.enterAssemblyMode(null))
      throw new IllegalStateException("Cannot enter ordinary station assembly mode");
    var name = PREFIX + (roll ? "roll" : "climb") + " / " + count;
    station.lastDisassembledTrainName = Component.literal(name);
    station.assemble(
        UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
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
        || train.carriages.stream().anyMatch(c -> !c.isOnTwoBogeys()))
      throw new IllegalStateException("Wrong real carriage/bogey count");
    station.exitAssemblyMode();
    train.leaveStation();
    return train;
  }

  public static boolean owns(Train train) {
    return SpatialTrackContent.enabled()
        && train != null
        && train.name.getString().startsWith(PREFIX);
  }
}
