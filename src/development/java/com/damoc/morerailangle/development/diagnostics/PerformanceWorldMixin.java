/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.diagnostics;

import com.damoc.morerailangle.development.performance.PerformanceMetrics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
abstract class PerformanceWorldMixin {
  @Inject(method = "getBlockState", at = @At("HEAD"), require = 1)
  private void state(BlockPos pos, CallbackInfoReturnable<?> ci) {
    var sample = PerformanceMetrics.ACTIVE.get();
    if (sample != null) sample.reads++;
  }

  @Inject(method = "getBlockEntity", at = @At("HEAD"), require = 1)
  private void entity(BlockPos pos, CallbackInfoReturnable<?> ci) {
    var sample = PerformanceMetrics.ACTIVE.get();
    if (sample != null) sample.entities++;
  }
}
