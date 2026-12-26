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
import com.simibubi.create.foundation.utility.RaycastHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Aligns Create's direct Euler ray target helper with the rolled 3D view vector while a local
 * player is seated on a spatial carriage, matching ContraptionHandlerClient's tick-aligned eye.
 */
@Mixin(value = RaycastHelper.class, remap = false)
abstract class SpatialRaycastHelperMixin {
  @Inject(method = "getTraceTarget", at = @At("HEAD"), cancellable = true, require = 1)
  private static void morerailangle$spatialTraceTarget(
      Player playerIn, double range, Vec3 origin, CallbackInfoReturnable<Vec3> cir) {
    if (SpatialPassengerCamera.isControlling(playerIn)) {
      Vec3 look =
          SpatialPassengerCamera.worldViewVector(
              playerIn, playerIn.getXRot(), playerIn.getYRot(), 1.0f);
      if (look != null) {
        cir.setReturnValue(origin.add(look.scale(range)));
      }
    }
  }
}
