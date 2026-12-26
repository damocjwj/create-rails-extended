/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.damoc.morerailangle.track.spatial.SpatialTrackSmoothing;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Scheduled stops remain valid on wall/ceiling tracks, while contraption assembly and disassembly
 * remain restricted to ground UP-normal tracks.
 */
@Mixin(value = StationBlockEntity.class, remap = false)
abstract class SpatialStationAssemblyMixin {
  @Shadow public TrackTargetingBehaviour<?> edgePoint;

  @Inject(method = "tryEnterAssemblyMode", at = @At("HEAD"), cancellable = true, require = 1)
  private void morerailangle$guardSpatialAssembly(CallbackInfoReturnable<Boolean> cir) {
    if (targetsSpatialTrack()) {
      cir.setReturnValue(false);
    }
  }

  @Inject(method = "tryDisassembleTrain", at = @At("HEAD"), cancellable = true, require = 1)
  private void morerailangle$guardSpatialDisassembly(
      ServerPlayer player, CallbackInfoReturnable<Boolean> cir) {
    if (targetsSpatialTrack()) {
      cir.setReturnValue(false);
    }
  }

  private boolean targetsSpatialTrack() {
    if (edgePoint == null || !edgePoint.hasValidTrack()) {
      return false;
    }
    if (edgePoint.isOnCurve() || !edgePoint.isOrthogonal()) {
      return true;
    }
    Level level = ((StationBlockEntity) (Object) this).getLevel();
    if (level == null) {
      return false;
    }
    BlockPos trackPos = edgePoint.getGlobalPosition();
    BlockState state = edgePoint.getTrackBlockState();
    ITrackBlock track = edgePoint.getTrack();
    if (track != null && !SpatialCurves.isWorldUp(track.getUpNormal(level, trackPos, state))) {
      return true;
    }
    return level.getBlockEntity(trackPos) instanceof TrackBlockEntity tbe
        && (tbe.isTilted() || SpatialTrackSmoothing.isCenterSmoothed(tbe));
  }
}
