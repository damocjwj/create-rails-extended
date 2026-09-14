/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.diagnostics;

import com.damoc.morerailangle.client.PreviewSession;
import com.damoc.morerailangle.development.performance.PerformanceMetrics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PreviewSession.class, remap = false)
abstract class PerformanceCacheMixin {
  @Inject(method = "get", at = @At("RETURN"), require = 1)
  private void result(Object key, CallbackInfoReturnable<Object> ci) {
    if (!PerformanceMetrics.rendering) return;
    if (ci.getReturnValue() == null) PerformanceMetrics.cacheMisses++;
    else PerformanceMetrics.cacheHits++;
  }
}
