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
import com.simibubi.create.content.trains.track.BezierTrackPointLocation;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ensures stations targeting spatial, wall/ceiling, diagonal/rational, tilted, or center-smoothed
 * tracks match vanilla Create's assembly restrictions while remaining valid scheduled stops.
 */
@Mixin(value = TrackTargetingBehaviour.class, remap = false)
abstract class SpatialTrackTargetingMixin {
  @Shadow private boolean orthogonal;
  @Shadow private BezierTrackPointLocation targetBezier;

  @Shadow
  public abstract boolean hasValidTrack();

  @Shadow
  public abstract ITrackBlock getTrack();

  @Shadow
  public abstract BlockState getTrackBlockState();

  @Shadow
  public abstract BlockPos getGlobalPosition();

  @Inject(method = "write", at = @At("HEAD"), require = 1)
  private void morerailangle$clearForbiddenOrthoOnWrite(
      CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
    if (this.orthogonal && morerailangle$isForbiddenAssemblyTarget()) {
      this.orthogonal = false;
    }
  }

  @Inject(method = "isOrthogonal", at = @At("RETURN"), cancellable = true, require = 1)
  private void morerailangle$guardOrthogonal(CallbackInfoReturnable<Boolean> cir) {
    if (cir.getReturnValueZ() && morerailangle$isForbiddenAssemblyTarget()) {
      cir.setReturnValue(false);
    }
  }

  @Inject(method = "isOnCurve", at = @At("RETURN"), cancellable = true, require = 1)
  private void morerailangle$markCenterSmoothedAsCurve(CallbackInfoReturnable<Boolean> cir) {
    if (!cir.getReturnValueZ() && morerailangle$isCenterSmoothedTarget()) {
      cir.setReturnValue(true);
    }
  }

  @Unique
  private static boolean morerailangle$isChunkLoadedNow(Level level, BlockPos pos) {
    return level != null
        && pos != null
        && level
                .getChunkSource()
                .getChunkNow(
                    SectionPos.blockToSectionCoord(pos.getX()),
                    SectionPos.blockToSectionCoord(pos.getZ()))
            != null;
  }

  @Unique
  private boolean morerailangle$isCenterSmoothedTarget() {
    if (targetBezier != null) {
      return false;
    }
    Level level = ((TrackTargetingBehaviour<?>) (Object) this).getWorld();
    BlockPos trackPos = getGlobalPosition();
    if (!morerailangle$isChunkLoadedNow(level, trackPos) || !hasValidTrack()) {
      return false;
    }
    return level.getBlockEntity(trackPos) instanceof TrackBlockEntity tbe
        && SpatialTrackSmoothing.isCenterSmoothed(tbe);
  }

  @Unique
  private boolean morerailangle$isForbiddenAssemblyTarget() {
    if (targetBezier != null) {
      return true;
    }
    Level level = ((TrackTargetingBehaviour<?>) (Object) this).getWorld();
    BlockPos trackPos = getGlobalPosition();
    if (!morerailangle$isChunkLoadedNow(level, trackPos) || !hasValidTrack()) {
      return false;
    }
    BlockState state = getTrackBlockState();
    ITrackBlock track = getTrack();
    if (track == null || !SpatialCurves.isWorldUp(track.getUpNormal(level, trackPos, state))) {
      return true;
    }
    if (level.getBlockEntity(trackPos) instanceof TrackBlockEntity tbe
        && (tbe.isTilted() || SpatialTrackSmoothing.isCenterSmoothed(tbe))) {
      return true;
    }
    List<Vec3> axes = track.getTrackAxes(level, trackPos, state);
    if (axes.size() != 1) {
      return true;
    }
    Vec3 axis = axes.getFirst();
    if (Math.abs(axis.y) > 1e-6) {
      return true;
    }
    int nonZero = 0;
    if (Math.abs(axis.x) > 1e-6) {
      nonZero++;
    }
    if (Math.abs(axis.y) > 1e-6) {
      nonZero++;
    }
    if (Math.abs(axis.z) > 1e-6) {
      nonZero++;
    }
    return nonZero != 1;
  }
}
