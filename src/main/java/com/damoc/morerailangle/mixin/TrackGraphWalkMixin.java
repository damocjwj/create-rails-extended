/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.*;
import com.damoc.morerailangle.track.spatial.SpatialPlane;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlockEntity;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ITrackBlock.class, remap = false)
interface TrackGraphWalkMixin {
  @Inject(
      method =
          "getMaterialSimple(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/phys/Vec3;Lcom/simibubi/create/content/trains/track/TrackMaterial;)Lcom/simibubi/create/content/trains/track/TrackMaterial;",
      at = @At("HEAD"),
      cancellable = true,
      require = 1)
  private static void morerailangle$material(
      BlockGetter world,
      Vec3 point,
      TrackMaterial fallback,
      CallbackInfoReturnable<TrackMaterial> cir) {
    if (world == null) return;
    BlockPos pos = BlockPos.containing(point);
    if (world.getBlockEntity(pos) instanceof RationalTrackBlockEntity be) {
      var lane = TrackLane.from(point.subtract(Vec3.atBottomCenterOf(be.getBlockPos())));
      if (lane != null && be.lanes().containsKey(lane)) cir.setReturnValue(be.material(lane));
      else if (be.lanes().size() == 1) cir.setReturnValue(be.lanes().values().iterator().next());
      // At a multi-lane centre position alone cannot identify a material. Our discovery supplies
      // it explicitly; retain the caller's material instead of silently using the primary lane.
      else cir.setReturnValue(fallback == null ? TrackMaterial.ANDESITE : fallback);
      return;
    }
    SpatialTrackBlockEntity sbe = findSpatialAt(world, pos, point);
    if (sbe != null) {
      Direction normal = sbe.carrierFace();
      Vec3 offset = point.subtract(SpatialPlane.faceCenter(sbe.getBlockPos(), normal));
      if (Math.abs(offset.dot(Vec3.atLowerCornerOf(normal.getNormal()))) >= 1e-3) return;
      var lane = SpatialPlane.matchLane(normal, offset);
      if (lane != null && sbe.lanes().containsKey(lane)) cir.setReturnValue(sbe.material(lane));
      else if (sbe.lanes().size() == 1) cir.setReturnValue(sbe.lanes().values().iterator().next());
      else cir.setReturnValue(fallback == null ? TrackMaterial.ANDESITE : fallback);
    }
  }

  private static SpatialTrackBlockEntity findSpatialAt(
      BlockGetter world, BlockPos pos, Vec3 point) {
    if (world.getBlockEntity(pos) instanceof SpatialTrackBlockEntity sbe) {
      Vec3 center = SpatialPlane.faceCenter(pos, sbe.carrierFace());
      Vec3 normalVec = Vec3.atLowerCornerOf(sbe.carrierFace().getNormal());
      if (Math.abs(point.subtract(center).dot(normalVec)) < 1e-3) {
        return sbe;
      }
    }
    // Points on DOWN, SOUTH, or EAST block faces (and diagonal corners) can round into neighbors.
    for (int dx = -1; dx <= 0; dx++) {
      for (int dy = -1; dy <= 0; dy++) {
        for (int dz = -1; dz <= 0; dz++) {
          if (dx == 0 && dy == 0 && dz == 0) continue;
          BlockPos adj = pos.offset(dx, dy, dz);
          if (world.getBlockEntity(adj) instanceof SpatialTrackBlockEntity sbe) {
            Vec3 center = SpatialPlane.faceCenter(adj, sbe.carrierFace());
            Vec3 normalVec = Vec3.atLowerCornerOf(sbe.carrierFace().getNormal());
            if (Math.abs(point.subtract(center).dot(normalVec)) < 1e-3
                && center.distanceToSqr(point) <= 1.0 + 1e-6) {
              return sbe;
            }
          }
        }
      }
    }
    return null;
  }
}
