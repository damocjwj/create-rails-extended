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
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.contraptions.OrientedContraptionEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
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
  private void body(PoseStack stack, float partial, CallbackInfo ci) {
    var pose = SpatialPose.get(this);
    if (pose == null) return;
    if (pose.sample(partial) == null) {
      stack.scale(0, 0, 0);
      ci.cancel();
      return;
    }
    com.damoc.morerailangle.development.spatial.SpatialRenderEvidence.bodies++;
    var frame = pose.sample(partial).body();
    var pivot = frame.rotate(new Vec3(0, .5, 0));
    stack.translate(pivot.x, pivot.y, pivot.z);
    stack.mulPose(new Quaternionf(frame.rotation()));
    stack.translate(-.5, -.5, -.5);
    ci.cancel();
  }
}
