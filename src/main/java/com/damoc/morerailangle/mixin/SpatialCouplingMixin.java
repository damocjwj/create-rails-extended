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
import com.simibubi.create.content.trains.bogey.AbstractBogeyBlock;
import com.simibubi.create.content.trains.entity.CarriageBogey;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CarriageBogey.class, remap = false)
abstract class SpatialCouplingMixin {
  @Shadow AbstractBogeyBlock<?> type;

  @Inject(
      method = "updateCouplingAnchor(Lnet/minecraft/world/phys/Vec3;FFIFZ)V",
      at = @At("HEAD"),
      cancellable = true,
      require = 1,
      allow = 1)
  private void morerailangle$coupling(
      Vec3 entityPos,
      float pitch,
      float yaw,
      int spacing,
      float partial,
      boolean leading,
      CallbackInfo ci) {
    var bogey = (CarriageBogey) (Object) this;
    SpatialPose pose = SpatialPose.active(SpatialPose.entityForBogey(bogey));
    if (pose == null || pose.sample(partial) == null) {
      return;
    }
    var frame = leading ? pose.sample(partial).front() : pose.sample(partial).back();
    var offset =
        type.getConnectorAnchorOffset(bogey.isUpsideDown()).multiply(1, 1, leading ? -1 : 1);
    // Bogey resources use local -Z forward; the frame uses +X forward.
    offset = new Vec3(-offset.z, offset.y, offset.x);
    bogey.couplingAnchors.set(leading, frame.toWorld(offset));
    ci.cancel();
  }
}
