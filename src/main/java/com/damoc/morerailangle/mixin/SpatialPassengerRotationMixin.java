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
import com.simibubi.create.content.contraptions.actors.seat.ContraptionPlayerPassengerRotation;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suppresses Create's 2D Euler yaw/pitch delta tracker while riding a 3D spatial carriage. */
@Mixin(value = ContraptionPlayerPassengerRotation.class, remap = false)
abstract class SpatialPassengerRotationMixin {
  @Shadow static int prevId;

  @Inject(method = "frame", at = @At("HEAD"), cancellable = true, require = 1)
  private static void morerailangle$skipEulerRotation(CallbackInfo ci) {
    LocalPlayer player = Minecraft.getInstance().player;
    if (player != null
        && player.getVehicle() instanceof CarriageContraptionEntity cce
        && SpatialPose.active(cce) != null) {
      prevId = 0;
      ci.cancel();
    }
  }
}
