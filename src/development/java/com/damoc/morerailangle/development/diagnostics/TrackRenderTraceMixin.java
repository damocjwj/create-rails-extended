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
import com.mojang.blaze3d.vertex.*;
import com.simibubi.create.content.trains.track.*;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TrackRenderer.class, remap = false)
abstract class TrackRenderTraceMixin {
  @Inject(method = "renderBezierTurn", at = @At("RETURN"), require = 1)
  private static void rendered(
      Level level,
      BezierConnection curve,
      PoseStack pose,
      VertexConsumer vertices,
      CallbackInfo ci) {
    TrackPlacementTrace.curve("RENDER_SUBMITTED", curve);
    com.damoc.morerailangle.development.trace.AppearanceProbe.mark(curve);
  }
}
