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
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.trains.TrainHUD;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Uses the carriage's initial contraption yaw in TrainHUD while the passenger camera uses
 * seat-local angles so the driving direction arrow stays aligned on walls, ceilings, and helices.
 */
@Mixin(value = TrainHUD.class, remap = false)
abstract class SpatialTrainHudMixin {
  @WrapOperation(
      method = "renderOverlay",
      at =
          @At(
              value = "FIELD",
              target =
                  "Lcom/simibubi/create/content/trains/entity/CarriageContraptionEntity;yaw:F"),
      require = 1)
  private static float morerailangle$seatLocalCarriageYaw(
      CarriageContraptionEntity instance, Operation<Float> original) {
    Entity cam = Minecraft.getInstance().getCameraEntity();
    if (SpatialPassengerCamera.isControlling(cam) && cam.getVehicle() == instance) {
      return SpatialPose.resolveInitialYaw(instance);
    }
    return original.call(instance);
  }
}
