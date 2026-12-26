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
import com.simibubi.create.content.contraptions.OrientedContraptionEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shared upstream entry used by both ContraptionVisual and ContraptionEntityRenderer. */
@Mixin(value = OrientedContraptionEntity.class, remap = false)
abstract class SpatialBodyRenderMixin {
  @Inject(
      method = "applyLocalTransforms(Lcom/mojang/blaze3d/vertex/PoseStack;F)V",
      at = @At("HEAD"),
      cancellable = true,
      require = 1,
      allow = 1)
  private void morerailangle$body(PoseStack stack, float partial, CallbackInfo ci) {
    SpatialPose pose = SpatialPose.active(this);
    if (pose == null) {
      return;
    }
    var sample = pose.sample(partial);
    if (sample == null) {
      return;
    }
    SpatialPose.bodyRenders++;
    var frame = sample.body();
    var pivot = frame.rotate(new Vec3(0, 0.5, 0));
    stack.translate(pivot.x, pivot.y, pivot.z);
    stack.mulPose(new Quaternionf(frame.rotation()));
    stack.translate(-0.5, -0.5, -0.5);
    ci.cancel();
  }
}
