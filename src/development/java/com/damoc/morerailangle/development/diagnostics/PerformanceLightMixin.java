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
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = RationalTrackModel.Lighting.class, remap = false)
abstract class PerformanceLightMixin {
  @WrapOperation(
      method = "lambda$at$0",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/renderer/LevelRenderer;getLightColor(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;)I"),
      require = 1,
      allow = 1)
  private static int light(BlockAndTintGetter level, BlockPos pos, Operation<Integer> original) {
    if (PerformanceMetrics.rendering) PerformanceMetrics.lightQueries++;
    return original.call(level, pos);
  }
}
