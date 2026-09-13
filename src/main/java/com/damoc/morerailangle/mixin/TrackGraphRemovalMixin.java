/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.RationalTrackGraphLookup;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.track.TrackPropagator;
import java.util.Collection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(value = TrackPropagator.class, remap = false)
abstract class TrackGraphRemovalMixin {
  @Redirect(
      method = "onRailRemoved",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/simibubi/create/content/trains/graph/TrackNodeLocation$DiscoveredLocation;allAdjacent()Ljava/util/Collection;"),
      require = 1)
  private static Collection<BlockPos> morerailangle$owners(
      TrackNodeLocation.DiscoveredLocation node,
      LevelAccessor world,
      BlockPos pos,
      BlockState state) {
    return RationalTrackGraphLookup.adjacent(world, node);
  }
}
