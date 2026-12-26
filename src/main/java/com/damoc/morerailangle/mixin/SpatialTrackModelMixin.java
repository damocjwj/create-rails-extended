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
import com.simibubi.create.content.trains.track.TrackModel;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hides the flat straight track block model while a vanilla anchor is center-smoothed. */
@Mixin(value = TrackModel.class, remap = false)
abstract class SpatialTrackModelMixin {
  @Inject(method = "getQuads", at = @At("HEAD"), cancellable = true, require = 1)
  private void morerailangle$hideCenterSmoothedAnchor(
      BlockState state,
      Direction side,
      RandomSource rand,
      ModelData extraData,
      RenderType renderType,
      CallbackInfoReturnable<List<BakedQuad>> cir) {
    if (extraData != null && extraData.has(SpatialTrackSmoothing.CENTER_SMOOTHED_PROPERTY)) {
      cir.setReturnValue(Collections.emptyList());
    }
  }
}
