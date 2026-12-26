/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.client.SpatialCurveRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackRenderer;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Routes 3D spatial monorail and twist-subdivided curves through quaternion RMF rendering before
 * addon mixins.
 */
@Mixin(value = TrackRenderer.class, priority = 900, remap = false)
abstract class SpatialTrackRendererMixin {
  @Inject(method = "renderBezierTurn", at = @At("HEAD"), cancellable = true, require = 1)
  private static void morerailangle$renderSpatialCurve(
      Level level, BezierConnection bc, PoseStack ms, VertexConsumer vb, CallbackInfo ci) {
    if (SpatialCurveRenderer.handles(bc)) {
      SpatialCurveRenderer.renderBezierTurn(level, bc, ms, vb);
      ci.cancel();
    }
  }
}
