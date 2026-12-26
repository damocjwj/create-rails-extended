/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.spatial.SpatialFrame;
import com.damoc.morerailangle.track.spatial.SpatialPose;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.contraptions.OrientedContraptionEntity;
import com.simibubi.create.content.contraptions.actors.seat.SeatEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Anchors seated passengers to the torso-centered rotated seat on spatial carriages (fixing stock
 * Create's -2*ySize inversion drop) and nudges dismounting passengers out of solid walls/ceilings.
 */
@Mixin(value = AbstractContraptionEntity.class, remap = false)
abstract class SpatialPassengerMixin {
  @Shadow protected Contraption contraption;

  @Shadow
  public abstract Vec3 toGlobalVector(Vec3 localVec, float partialTicks);

  @Inject(
      method =
          "getPassengerPosition(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/world/phys/Vec3;",
      at = @At("HEAD"),
      cancellable = true,
      require = 1)
  private void morerailangle$spatialPassengerPosition(
      Entity passenger, float partialTicks, CallbackInfoReturnable<Vec3> cir) {
    SpatialPose pose = SpatialPose.active(this);
    if (pose == null || contraption == null || passenger instanceof OrientedContraptionEntity) {
      return;
    }
    BlockPos seatPos = contraption.getSeatOf(passenger.getUUID());
    if (seatPos == null) {
      return;
    }
    double ySize = passenger.getBoundingBox().getYsize();
    double attachY =
        passenger.getVehicleAttachmentPoint((AbstractContraptionEntity) (Object) this).y;
    double seatDelta = 0.125 - SeatEntity.getCustomEntitySeatOffset(passenger);
    Vec3 localCenter = Vec3.atLowerCornerOf(seatPos).add(0.5, 0.5 - attachY + ySize * 0.5, 0.5);
    Vec3 worldCenter = toGlobalVector(localCenter, partialTicks);
    cir.setReturnValue(worldCenter.add(0.0, seatDelta - ySize * 0.5, 0.0));
  }

  @Inject(
      method =
          "getDismountLocationForPassenger(Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/phys/Vec3;",
      at = @At("RETURN"),
      cancellable = true,
      require = 1)
  private void morerailangle$safeSpatialDismount(
      LivingEntity passenger, CallbackInfoReturnable<Vec3> cir) {
    SpatialPose pose = SpatialPose.active(this);
    if (pose == null) {
      return;
    }
    SpatialPose.Sample sample = pose.sample(1.0f);
    if (sample == null) {
      return;
    }
    Vec3 base = cir.getReturnValue();
    Level level = ((Entity) (Object) this).level();
    AABB standingBox = passenger.getLocalBoundsForPose(Pose.STANDING);
    if (base == null || level.noCollision(passenger, standingBox.move(base))) {
      return;
    }
    SpatialFrame frame = sample.body();
    Vec3[] dirs = {
      frame.rotate(new Vec3(0, 1, 0)),
      frame.rotate(new Vec3(0, 0, 1)),
      frame.rotate(new Vec3(0, 0, -1)),
      new Vec3(0, -1, 0),
      new Vec3(0, 1, 0)
    };
    double[] distances = {0.5, 1.0, 1.5, 2.0, 2.5};
    for (double dist : distances) {
      for (Vec3 dir : dirs) {
        Vec3 candidate = base.add(dir.scale(dist));
        if (level.noCollision(passenger, standingBox.move(candidate))) {
          cir.setReturnValue(candidate);
          return;
        }
      }
    }
    for (int dy = 0; dy >= -3; dy--) {
      for (int dx = -2; dx <= 2; dx++) {
        for (int dz = -2; dz <= 2; dz++) {
          if (dx == 0 && dy == 0 && dz == 0) continue;
          Vec3 candidate = base.add(dx, dy, dz);
          if (level.noCollision(passenger, standingBox.move(candidate))) {
            cir.setReturnValue(candidate);
            return;
          }
        }
      }
    }
  }
}
