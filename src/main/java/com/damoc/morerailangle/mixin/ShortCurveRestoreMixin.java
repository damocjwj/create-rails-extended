/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.CenteredCurve;
import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.damoc.morerailangle.track.spatial.SpatialTrackSmoothing;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackBlockEntityTilt;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Native structure transforms first restore tilt, which otherwise rounds even an untilted port. */
@Mixin(value = TrackBlockEntityTilt.class, remap = false)
abstract class ShortCurveRestoreMixin {
  @Shadow private TrackBlockEntity blockEntity;

  @Inject(method = "tryApplySmoothing", at = @At("HEAD"), cancellable = true, require = 1)
  private void morerailangle$trySpatialSmoothing(CallbackInfo ci) {
    if (SpatialTrackSmoothing.handles(blockEntity)) {
      SpatialTrackSmoothing.tryApplySmoothing(blockEntity);
      ci.cancel();
    }
  }

  @Inject(method = "undoSmoothing", at = @At("HEAD"), cancellable = true, require = 1)
  private void morerailangle$undoSpatialSmoothing(CallbackInfo ci) {
    if (SpatialTrackSmoothing.isCenterSmoothed(blockEntity)) {
      SpatialTrackSmoothing.undoSmoothing(blockEntity);
      ci.cancel();
    }
  }

  @Inject(method = "restoreToOriginalCurve", at = @At("HEAD"), cancellable = true, require = 1)
  private void morerailangle$skipSpatialTiltRestore(
      BezierConnection curve, CallbackInfoReturnable<BezierConnection> cir) {
    if (SpatialCurves.isSpatial(curve) || SpatialTrackSmoothing.isCenterSmoothed(blockEntity)) {
      cir.setReturnValue(curve);
    }
  }

  @ModifyExpressionValue(
      method = "restoreToOriginalCurve",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/simibubi/create/content/trains/graph/TrackNodeLocation;getLocation()Lnet/minecraft/world/phys/Vec3;"),
      require = 1,
      allow = 1)
  private Vec3 retainPhysicalPort(Vec3 rounded, @Local(argsOnly = true) BezierConnection curve) {
    return CenteredCurve.hasCollar(curve, true) || SpatialCurves.isSpatial(curve)
        ? curve.starts.getFirst()
        : rounded;
  }
}
