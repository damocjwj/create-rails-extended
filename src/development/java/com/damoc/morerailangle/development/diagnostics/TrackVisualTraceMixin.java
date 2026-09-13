/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.diagnostics;

import com.damoc.morerailangle.development.trace.TrackPlacementTrace;
import com.simibubi.create.content.trains.track.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TrackVisual.class, remap = false)
abstract class TrackVisualTraceMixin {
  @Inject(method = "createInstance", at = @At("RETURN"), require = 1)
  private void built(BezierConnection curve, CallbackInfoReturnable<?> cir) {
    TrackPlacementTrace.curve("VISUAL_INSTANCE_BUILT", curve);
    com.damoc.morerailangle.development.trace.AppearanceProbe.mark(curve);
  }
}
