/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.spatial.SpatialTrackSmoothing;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.graph.TrackNodeLocation.DiscoveredLocation;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import java.util.Collection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Routes center-smoothed vanilla {@link TrackBlock} anchors to an untagged center graph node. */
@Mixin(value = TrackBlock.class, remap = false)
abstract class SpatialTrackBlockConnectedMixin {
  @Inject(method = "getConnected", at = @At("HEAD"), cancellable = true, require = 1)
  private void morerailangle$centerSmoothedConnected(
      BlockGetter worldIn,
      BlockPos pos,
      BlockState state,
      boolean linear,
      @Nullable TrackNodeLocation connectedTo,
      CallbackInfoReturnable<Collection<DiscoveredLocation>> cir) {
    BlockGetter world =
        connectedTo != null && worldIn instanceof ServerLevel server
            ? server.getServer().getLevel(connectedTo.dimension)
            : worldIn;
    if (world == null
        || !(world.getBlockEntity(pos) instanceof TrackBlockEntity be)
        || !SpatialTrackSmoothing.isCenterSmoothed(be)) {
      return;
    }
    var dimension = world instanceof Level level ? level.dimension() : Level.OVERWORLD;
    cir.setReturnValue(
        SpatialTrackSmoothing.getSmoothedConnected(
            be,
            Vec3.atBottomCenterOf(pos),
            SpatialTrackSmoothing.carrierNormal(pos, state),
            dimension,
            linear,
            connectedTo));
  }
}
