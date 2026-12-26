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
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.trains.entity.CarriageBogey;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntityRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CarriageContraptionEntityRenderer.class, remap = false)
abstract class SpatialBogeyRenderMixin {
  @Inject(
      method =
          "translateBogey(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/simibubi/create/content/trains/entity/CarriageBogey;IFFF)V",
      at = @At("HEAD"),
      cancellable = true,
      require = 1,
      allow = 1)
  private static void morerailangle$bogey(
      PoseStack stack,
      CarriageBogey bogey,
      int spacing,
      float yaw,
      float pitch,
      float partial,
      CallbackInfo ci) {
    SpatialPose pose = SpatialPose.active(SpatialPose.entityForBogey(bogey));
    if (pose == null) {
      return;
    }
    var sample = pose.sample(partial);
    if (sample == null) {
      return;
    }
    SpatialPose.bogeyRenders++;
    var frame = bogey == bogey.carriage.leadingBogey() ? sample.front() : sample.back();
    var offset =
        frame.origin().subtract(sample.body().origin()).add(frame.rotate(new Vec3(0, 0.5, 0)));
    stack.translate(offset.x, offset.y, offset.z);
    var q = frame.rotation().rotateY(-Math.PI / 2);
    if (bogey.isUpsideDown()) {
      q.rotateZ(Math.PI);
    }
    stack.mulPose(new Quaternionf(q));
    ci.cancel();
  }
}
