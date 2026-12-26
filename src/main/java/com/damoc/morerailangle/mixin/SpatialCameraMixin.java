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
import com.damoc.morerailangle.track.spatial.SpatialPose;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Places the camera eye at the passenger's true rotated 3D seat head position before third-person
 * raycast zoom runs.
 */
@Mixin(Camera.class)
abstract class SpatialCameraMixin {
  @Shadow private float eyeHeight;
  @Shadow private float eyeHeightOld;

  @Shadow
  protected abstract void setPosition(double x, double y, double z);

  @Inject(
      method = "setup",
      at =
          @At(
              value = "INVOKE",
              target = "Lnet/minecraft/client/Camera;setPosition(DDD)V",
              shift = At.Shift.AFTER),
      require = 1)
  private void morerailangle$spatialSeatEye(
      BlockGetter level,
      Entity focusedEntity,
      boolean detached,
      boolean thirdPersonReverse,
      float partialTick,
      CallbackInfo ci) {
    if (focusedEntity == null
        || !(focusedEntity.getVehicle() instanceof CarriageContraptionEntity cce)) {
      return;
    }
    SpatialPose pose = SpatialPose.active(cce);
    SpatialPose.Sample sample = pose != null ? pose.sample(partialTick) : null;
    if (sample == null) {
      return;
    }
    double lerpEye = Mth.lerp(partialTick, this.eyeHeightOld, this.eyeHeight);
    Vec3 worldEye =
        SpatialPassengerCamera.seatEyePosition(focusedEntity, cce, sample, partialTick, lerpEye);
    if (worldEye != null) {
      this.setPosition(worldEye.x, worldEye.y, worldEye.z);
    }
  }
}
