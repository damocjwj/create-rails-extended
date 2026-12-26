/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.LaneLocation;
import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.trains.graph.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Enable native intersection registration for non-node crossings of our straight/spatial edges. */
@Mixin(value = TrackGraph.class, remap = false)
abstract class TrackGraphIntersectionMixin {
  @WrapOperation(
      method = "connectNodes",
      at =
          @At(
              value = "INVOKE",
              target = "Lcom/simibubi/create/content/trains/graph/TrackEdge;isTurn()Z",
              ordinal = 0),
      require = 1,
      allow = 1)
  private boolean includePhysicalStraight(
      TrackEdge other, Operation<Boolean> original, @Local(name = "edge") TrackEdge edge) {
    return original.call(other)
        || tagged(edge)
        || tagged(other)
        || SpatialCurves.isSpatialEdge(edge)
        || SpatialCurves.isSpatialEdge(other);
  }

  private static boolean tagged(TrackEdge edge) {
    return LaneLocation.id(edge.node1.getLocation()) != 0
        || LaneLocation.id(edge.node2.getLocation()) != 0;
  }
}
