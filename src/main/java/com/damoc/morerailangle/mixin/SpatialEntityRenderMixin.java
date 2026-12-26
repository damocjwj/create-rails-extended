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
import com.damoc.morerailangle.track.spatial.SpatialPose;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Rotates rendered seated passengers around their torso center by the spatial carriage frame. */
@Mixin(EntityRenderDispatcher.class)
abstract class SpatialEntityRenderMixin {
  @WrapOperation(
      method = "render",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"),
      require = 1)
  private <E extends Entity> void morerailangle$rotateSeatedPassenger(
      EntityRenderer<? super E> renderer,
      E entity,
      float entityYaw,
      float partialTicks,
      PoseStack poseStack,
      MultiBufferSource buffer,
      int packedLight,
      Operation<Void> original) {
    if (entity.getVehicle() instanceof CarriageContraptionEntity cce) {
      SpatialPose pose = SpatialPose.active(cce);
      SpatialPose.Sample sample = pose != null ? pose.sample(partialTicks) : null;
      if (sample != null) {
        double halfH = entity.getBoundingBox().getYsize() * 0.5;
        poseStack.pushPose();
        poseStack.translate(0.0, halfH, 0.0);
        if (SpatialPassengerCamera.isControlling(entity)) {
          poseStack.mulPose(new Quaternionf(sample.body().rotation()));
        } else {
          Vec3 up = sample.body().rotate(new Vec3(0.0, 1.0, 0.0));
          poseStack.mulPose(
              new Quaternionf()
                  .rotationTo(0.0f, 1.0f, 0.0f, (float) up.x, (float) up.y, (float) up.z));
        }
        poseStack.translate(0.0, -halfH, 0.0);
        original.call(renderer, entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
        poseStack.popPose();
        return;
      }
    }
    original.call(renderer, entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
  }
}
