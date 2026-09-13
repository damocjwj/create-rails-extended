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
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackMaterial;
import net.minecraft.core.BlockPos;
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
    if (world != null
        && world.getBlockEntity(BlockPos.containing(point))
            instanceof RationalTrackBlockEntity be) {
      var lane = TrackLane.from(point.subtract(Vec3.atBottomCenterOf(be.getBlockPos())));
      if (lane != null && be.lanes().containsKey(lane)) cir.setReturnValue(be.material(lane));
      else if (be.lanes().size() == 1) cir.setReturnValue(be.lanes().values().iterator().next());
      // At a multi-lane centre position alone cannot identify a material. Our discovery supplies
      // it explicitly; retain the caller's material instead of silently using the primary lane.
      else cir.setReturnValue(fallback == null ? TrackMaterial.ANDESITE : fallback);
    }
  }
}
