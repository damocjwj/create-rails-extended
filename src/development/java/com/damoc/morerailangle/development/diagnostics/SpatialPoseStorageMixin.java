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
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CarriageContraptionEntity.class, remap = false)
abstract class SpatialPoseStorageMixin implements SpatialPose.Holder {
  @Unique private SpatialPose spatial$pose;

  @Override
  public SpatialPose spatialPose() {
    if (spatial$pose == null) spatial$pose = new SpatialPose();
    return spatial$pose;
  }

  @Inject(method = "tick()V", at = @At("TAIL"), require = 1, allow = 1)
  private void verifyWheelDataAge(CallbackInfo ci) {
    var pose = SpatialPose.get(this);
    if (pose != null)
      pose.validateFresh(((CarriageContraptionEntity) (Object) this).level().getGameTime());
  }
}
