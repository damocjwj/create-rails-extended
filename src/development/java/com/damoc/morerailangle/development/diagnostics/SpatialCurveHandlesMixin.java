/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.diagnostics;

import com.damoc.morerailangle.development.spatial.SpatialRoutes;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only the two exact radius-16 fixture arcs, in either primary/secondary order. */
@Mixin(targets = "com.simibubi.create.content.trains.track.BezierConnection$Runtime", remap = false)
abstract class SpatialCurveHandlesMixin {
  @Shadow private double radius;
  @Shadow private double handleLength;

  @Inject(
      method =
          "determineHandles(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)V",
      at = @At("TAIL"),
      require = 1,
      allow = 1)
  private void fixedQuarter(Vec3 start, Vec3 end, Vec3 a, Vec3 b, CallbackInfo ci) {
    if (!SpatialRoutes.analyticQuarter(start, end, a, b)) return;
    radius = SpatialRoutes.RADIUS;
    handleLength = SpatialRoutes.QUARTER_HANDLE;
  }
}
