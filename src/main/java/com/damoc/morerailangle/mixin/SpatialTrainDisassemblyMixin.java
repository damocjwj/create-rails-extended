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
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.Train;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Prevents disassembling a train while any carriage still occupies a spatial track segment. */
@Mixin(value = Train.class, remap = false)
abstract class SpatialTrainDisassemblyMixin {
  @Shadow public List<Carriage> carriages;

  @Inject(method = "canDisassemble", at = @At("HEAD"), cancellable = true, require = 1)
  private void morerailangle$rejectSpatialTrainDisassembly(CallbackInfoReturnable<Boolean> cir) {
    for (Carriage carriage : carriages) {
      if (SpatialPose.hasSpatialWheel(carriage)) {
        cir.setReturnValue(false);
        return;
      }
      var entity = carriage.anyAvailableEntity();
      if (entity != null && SpatialPose.active(entity) != null) {
        cir.setReturnValue(false);
        return;
      }
    }
  }
}
