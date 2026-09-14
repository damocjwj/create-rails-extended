/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.diagnostics;

import com.damoc.morerailangle.client.RationalTrackModel;
import com.damoc.morerailangle.development.performance.PerformanceMetrics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RationalTrackModel.class, remap = false)
abstract class PerformanceRenderMixin {
  @Unique private static long started;

  @Inject(method = "clear", at = @At("HEAD"), require = 1)
  private static void cleared(CallbackInfo ci) {
    PerformanceMetrics.modelClears++;
  }

  @Inject(
      method =
          "renderRange(Lcom/damoc/morerailangle/track/RationalAxis;Lcom/simibubi/create/content/trains/track/TrackMaterial;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IILnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;DDLcom/damoc/morerailangle/client/RationalTrackModel$Lighting;)V",
      at = @At("HEAD"),
      require = 1)
  private static void before(CallbackInfo ci) {
    if (PerformanceMetrics.rendering) started = System.nanoTime();
  }

  @Inject(
      method =
          "renderRange(Lcom/damoc/morerailangle/track/RationalAxis;Lcom/simibubi/create/content/trains/track/TrackMaterial;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IILnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;DDLcom/damoc/morerailangle/client/RationalTrackModel$Lighting;)V",
      at = @At("RETURN"),
      require = 1)
  private static void after(CallbackInfo ci) {
    if (PerformanceMetrics.rendering) {
      PerformanceMetrics.rangeCalls++;
      PerformanceMetrics.rangeNanos += System.nanoTime() - started;
    }
  }
}
