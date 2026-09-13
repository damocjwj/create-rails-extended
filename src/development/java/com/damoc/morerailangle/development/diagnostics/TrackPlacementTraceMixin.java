/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.diagnostics;

import com.damoc.morerailangle.development.trace.TrackPlacementTrace;
import com.damoc.morerailangle.mixin.PlacementInfoAccessor;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.trains.track.TrackPlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = TrackPlacement.class, remap = false)
abstract class TrackPlacementTraceMixin {
  @WrapMethod(method = "tryConnect", require = 1)
  private static TrackPlacement.PlacementInfo connecting(
      Level level,
      Player player,
      BlockPos target,
      BlockState state,
      ItemStack stack,
      boolean girder,
      boolean smooth,
      Operation<TrackPlacement.PlacementInfo> original) {
    if (!TrackPlacementTrace.ENABLED || level.isClientSide)
      return original.call(level, player, target, state, stack, girder, smooth);
    var selection = stack.get(com.simibubi.create.AllDataComponents.TRACK_CONNECTING_FROM);
    long begin = System.nanoTime();
    TrackPlacementTrace.log(
        "CONNECT_BEGIN", "selection=" + selection + " target=" + target + " smooth=" + smooth, 0);
    try {
      var result = original.call(level, player, target, state, stack, girder, smooth);
      var info = (PlacementInfoAccessor) (Object) result;
      var curve = info.morerailangle$getCurve();
      TrackPlacementTrace.log(
          "CONNECT_GEOMETRY",
          "valid="
              + info.morerailangle$isValid()
              + " extents="
              + info.morerailangle$getEnd1Extent()
              + ","
              + info.morerailangle$getEnd2Extent()
              + (curve == null
                  ? " straight"
                  : " owners="
                      + curve.bePositions
                      + " ports="
                      + curve.starts
                      + " axes="
                      + curve.axes),
          0);
      return result;
    } finally {
      TrackPlacementTrace.log("CONNECT_END", target, begin);
    }
  }

  @WrapMethod(method = "placeTracks", require = 1)
  private static TrackPlacement.PlacementInfo placing(
      Level level,
      TrackPlacement.PlacementInfo info,
      BlockState a,
      BlockState b,
      BlockPos p,
      BlockPos q,
      boolean simulate,
      Operation<TrackPlacement.PlacementInfo> original) {
    if (!TrackPlacementTrace.ENABLED || level.isClientSide || simulate)
      return original.call(level, info, a, b, p, q, simulate);
    long begin = System.nanoTime();
    TrackPlacementTrace.log("WRITE_BEGIN", p + " -> " + q, 0);
    try {
      return original.call(level, info, a, b, p, q, simulate);
    } finally {
      TrackPlacementTrace.log("WRITE_END", p + " -> " + q, begin);
    }
  }
}
