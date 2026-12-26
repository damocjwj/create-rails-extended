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
import com.damoc.morerailangle.track.spatial.SpatialCameraMath;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Temporarily exposes world-space look angles when building outgoing move packets so remote clients
 * and the server see the passenger's real world gaze instead of seat-local angles.
 */
@Mixin(LocalPlayer.class)
abstract class SpatialLocalPlayerPacketMixin {
  @Unique private boolean morerailangle$swappedAngles;
  @Unique private float morerailangle$savedYRot;
  @Unique private float morerailangle$savedXRot;
  @Unique private float morerailangle$savedYHeadRot;

  @Inject(method = "sendPosition", at = @At("HEAD"), require = 1)
  private void morerailangle$sendWorldAngles(CallbackInfo ci) {
    LocalPlayer self = (LocalPlayer) (Object) this;
    if (!SpatialPassengerCamera.isControlling(self)) {
      return;
    }
    SpatialCameraMath.LookAngles world = SpatialPassengerCamera.currentWorldLookAngles(self);
    if (world == null) {
      return;
    }
    morerailangle$savedYRot = self.getYRot();
    morerailangle$savedXRot = self.getXRot();
    morerailangle$savedYHeadRot = self.yHeadRot;
    self.setYRot(world.yaw());
    self.setXRot(world.pitch());
    self.yHeadRot = world.yaw();
    morerailangle$swappedAngles = true;
  }

  @Inject(method = "sendPosition", at = @At("RETURN"), require = 1)
  private void morerailangle$restoreSeatLocalAngles(CallbackInfo ci) {
    if (!morerailangle$swappedAngles) {
      return;
    }
    LocalPlayer self = (LocalPlayer) (Object) this;
    self.setYRot(morerailangle$savedYRot);
    self.setXRot(morerailangle$savedXRot);
    self.yHeadRot = morerailangle$savedYHeadRot;
    morerailangle$swappedAngles = false;
  }
}
