/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.CenteredCurve;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.trains.track.*;
import java.util.function.BiFunction;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(value = ITrackBlock.class, remap = false)
interface CenteredCurveDiscoveryMixin {
  @com.llamalad7.mixinextras.injector.ModifyExpressionValue(
      method = "addToListIfConnected",
      at =
          @At(
              value = "NEW",
              target =
                  "(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/world/phys/Vec3;)Lcom/simibubi/create/content/trains/graph/TrackNodeLocation$DiscoveredLocation;"),
      require = 2,
      allow = 2)
  private static com.simibubi.create.content.trains.graph.TrackNodeLocation.DiscoveredLocation
      laneIdentity(
          com.simibubi.create.content.trains.graph.TrackNodeLocation.DiscoveredLocation original,
          @Local(argsOnly = true) BezierConnection curve) {
    return com.damoc.morerailangle.track.LaneLocation.curveEnd(original, curve);
  }

  @ModifyVariable(
      method = "addToListIfConnected",
      at = @At("HEAD"),
      argsOnly = true,
      ordinal = 0,
      require = 1)
  private static BiFunction<Double, Boolean, Vec3> centeredEnds(
      BiFunction<Double, Boolean, Vec3> original, @Local(argsOnly = true) BezierConnection curve) {
    if (!CenteredCurve.active(curve)) return original;
    return (distance, first) ->
        distance == .5 ? CenteredCurve.graphEnd(curve, first) : original.apply(distance, first);
  }
}
