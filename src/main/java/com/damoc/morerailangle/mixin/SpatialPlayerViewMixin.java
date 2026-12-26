/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.client.SpatialPassengerCamera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Returns the true rotated 3D eye position and world look vector for the controlled local player
 * while seated on a spatial carriage so crosshair raycasting aligns with the rolled camera.
 */
@Mixin(Entity.class)
abstract class SpatialPlayerViewMixin {
  @Inject(method = "calculateViewVector", at = @At("HEAD"), cancellable = true, require = 1)
  private void morerailangle$spatialViewVector(
      float xRot, float yRot, CallbackInfoReturnable<Vec3> cir) {
    Entity self = (Entity) (Object) this;
    if (SpatialPassengerCamera.isControlling(self)) {
      Vec3 view = SpatialPassengerCamera.worldViewVector(self, xRot, yRot);
      if (view != null) {
        cir.setReturnValue(view);
      }
    }
  }

  @Inject(
      method = "getEyePosition()Lnet/minecraft/world/phys/Vec3;",
      at = @At("HEAD"),
      cancellable = true,
      require = 1)
  private void morerailangle$spatialEyePosition(CallbackInfoReturnable<Vec3> cir) {
    Entity self = (Entity) (Object) this;
    if (SpatialPassengerCamera.isControlling(self)) {
      Vec3 eye = SpatialPassengerCamera.worldEyePosition(self, 1.0f);
      if (eye != null) {
        cir.setReturnValue(eye);
      }
    }
  }

  @Inject(
      method = "getEyePosition(F)Lnet/minecraft/world/phys/Vec3;",
      at = @At("HEAD"),
      cancellable = true,
      require = 1)
  private void morerailangle$spatialEyePositionPartial(
      float partialTicks, CallbackInfoReturnable<Vec3> cir) {
    Entity self = (Entity) (Object) this;
    if (SpatialPassengerCamera.isControlling(self)) {
      Vec3 eye = SpatialPassengerCamera.worldEyePosition(self, partialTicks);
      if (eye != null) {
        cir.setReturnValue(eye);
      }
    }
  }
}
