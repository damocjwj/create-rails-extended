/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.diagnostics;

import com.damoc.morerailangle.development.spatial.SpatialPose;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
    targets = "com.simibubi.create.content.trains.entity.Carriage$DimensionalCarriageEntity",
    remap = false)
abstract class SpatialAlignmentMixin {
  @Inject(
      method =
          "alignEntity(Lcom/simibubi/create/content/trains/entity/CarriageContraptionEntity;)V",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/simibubi/create/content/trains/entity/CarriageContraptionEntity;setPos(Lnet/minecraft/world/phys/Vec3;)V",
              shift = At.Shift.AFTER),
      require = 1,
      allow = 1)
  private void updateSpatialPose(CarriageContraptionEntity entity, CallbackInfo ci) {
    var pose = SpatialPose.get(entity);
    if (pose != null) pose.update(entity);
  }
}
