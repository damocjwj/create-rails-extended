/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.RationalCurveHandles;
import com.damoc.morerailangle.track.spatial.SpatialCurveHandles;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shared by preview, primary/secondary curves, NBT reload, graph sampling and native rendering. */
@Mixin(targets = "com.simibubi.create.content.trains.track.BezierConnection$Runtime", remap = false)
abstract class RationalCurveHandlesMixin {
  @Shadow private double radius;
  @Shadow private double handleLength;

  @Inject(
      method =
          "determineHandles(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)V",
      at = @At("HEAD"),
      cancellable = true,
      require = 1,
      allow = 1)
  private void symmetricHorizontalTurn(
      Vec3 start, Vec3 end, Vec3 axis1, Vec3 axis2, CallbackInfo ci) {
    var spatial = SpatialCurveHandles.fit(start, end, axis1, axis2);
    if (spatial != null) {
      radius = spatial.radius();
      handleLength = spatial.handleLength();
      ci.cancel();
      return;
    }
    var fit = RationalCurveHandles.fit(start, end, axis1, axis2);
    if (fit == null) return;
    radius = fit.radius();
    handleLength = fit.handleLength();
    ci.cancel();
  }
}
