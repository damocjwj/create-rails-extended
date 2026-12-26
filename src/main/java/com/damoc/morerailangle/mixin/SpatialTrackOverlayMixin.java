/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.client.SpatialTrackOverlayClient;
import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlock;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.BezierTrackPointLocation;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour.RenderedTrackOverlayType;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import dev.engine_room.flywheel.lib.transform.Affine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Renders rolled 3D signal/station/observer overlays on spatial curves anchored to ground tracks.
 */
@Mixin(value = TrackBlock.class, remap = false)
abstract class SpatialTrackOverlayMixin {
  @Inject(method = "prepareTrackOverlay", at = @At("HEAD"), cancellable = true, require = 1)
  private <Self extends Affine<Self>> void morerailangle$spatialCurveOverlay(
      Affine<Self> affine,
      BlockGetter world,
      BlockPos pos,
      BlockState state,
      BezierTrackPointLocation point,
      Direction.AxisDirection direction,
      RenderedTrackOverlayType type,
      CallbackInfoReturnable<PartialModel> cir) {
    if (point == null || (Object) this instanceof SpatialTrackBlock) {
      return;
    }
    if (!(world.getBlockEntity(pos) instanceof TrackBlockEntity be)) {
      return;
    }
    BezierConnection bc = be.getConnections().get(point.curveTarget());
    if (bc != null && SpatialCurves.isSpatial(bc)) {
      cir.setReturnValue(
          SpatialTrackOverlayClient.prepareBezierOverlay(
              affine, world, pos, direction, point, type));
    }
  }
}
