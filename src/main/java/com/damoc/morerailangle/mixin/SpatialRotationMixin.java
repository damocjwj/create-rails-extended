/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.spatial.SpatialPose;
import com.damoc.morerailangle.track.spatial.SpatialRotationState;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity.ContraptionRotationState;
import com.simibubi.create.content.contraptions.OrientedContraptionEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = OrientedContraptionEntity.class, remap = false)
abstract class SpatialRotationMixin {
  @Inject(
      method = "applyRotation(Lnet/minecraft/world/phys/Vec3;F)Lnet/minecraft/world/phys/Vec3;",
      at = @At("HEAD"),
      cancellable = true,
      require = 1,
      allow = 1)
  private void morerailangle$rotate(Vec3 v, float partial, CallbackInfoReturnable<Vec3> cir) {
    SpatialPose pose = SpatialPose.active(this);
    if (pose != null && pose.sample(partial) != null) {
      cir.setReturnValue(pose.sample(partial).body().rotate(v));
    }
  }

  @Inject(
      method = "reverseRotation(Lnet/minecraft/world/phys/Vec3;F)Lnet/minecraft/world/phys/Vec3;",
      at = @At("HEAD"),
      cancellable = true,
      require = 1,
      allow = 1)
  private void morerailangle$inverse(Vec3 v, float partial, CallbackInfoReturnable<Vec3> cir) {
    SpatialPose pose = SpatialPose.active(this);
    if (pose != null && pose.sample(partial) != null) {
      cir.setReturnValue(pose.sample(partial).body().inverseRotate(v));
    }
  }

  @Inject(
      method = "getAnchorVec()Lnet/minecraft/world/phys/Vec3;",
      at = @At("RETURN"),
      cancellable = true,
      require = 1,
      allow = 1)
  private void morerailangle$anchor(CallbackInfoReturnable<Vec3> cir) {
    adjustAnchor(cir, 1);
  }

  @Inject(
      method = "getPrevAnchorVec()Lnet/minecraft/world/phys/Vec3;",
      at = @At("RETURN"),
      cancellable = true,
      require = 1,
      allow = 1)
  private void morerailangle$previousAnchor(CallbackInfoReturnable<Vec3> cir) {
    adjustAnchor(cir, 0);
  }

  private void adjustAnchor(CallbackInfoReturnable<Vec3> cir, float partial) {
    SpatialPose pose = SpatialPose.active(this);
    if (pose != null && pose.sample(partial) != null) {
      cir.setReturnValue(
          cir.getReturnValue()
              .add(pose.sample(partial).body().rotate(new Vec3(0, 0.5, 0)))
              .add(0, -0.5, 0));
    }
  }

  @Inject(
      method =
          "getRotationState()Lcom/simibubi/create/content/contraptions/AbstractContraptionEntity$ContraptionRotationState;",
      at = @At("HEAD"),
      cancellable = true,
      require = 1,
      allow = 1)
  private void morerailangle$collision(CallbackInfoReturnable<ContraptionRotationState> cir) {
    SpatialPose pose = SpatialPose.active(this);
    if (pose != null && pose.sample(1) != null) {
      cir.setReturnValue(new SpatialRotationState(pose.sample(1).body()));
    }
  }
}
