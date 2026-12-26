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
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.simibubi.create.content.trains.graph.*;
import com.simibubi.create.content.trains.track.*;
import java.util.Collection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;

/** Run Create's unchanged discovery once per disconnected carrier lane, not once per block. */
@Mixin(value = TrackPropagator.class, remap = false)
abstract class TrackLanePropagationMixin {
  @Unique private static final ThreadLocal<Seed> morerailangle$seed = new ThreadLocal<>();

  private record Seed(BlockGetter world, BlockPos pos, TrackLane lane, Vec3 center) {}

  @WrapMethod(method = "onRailAdded", require = 1)
  private static TrackGraph propagateLanes(
      LevelAccessor world, BlockPos pos, BlockState state, Operation<TrackGraph> original) {
    Collection<TrackLane> lanes = null;
    Vec3 center = null;
    if (world.getBlockEntity(pos) instanceof RationalTrackBlockEntity be
        && be.lanes().size() >= 2) {
      lanes = be.lanes().keySet();
      center = Vec3.atBottomCenterOf(pos);
    } else if (world.getBlockEntity(pos) instanceof SpatialTrackBlockEntity sbe
        && sbe.usesCenteredGraph()
        && sbe.lanes().size() >= 2) {
      lanes = sbe.lanes().keySet();
      center = SpatialPlane.faceCenter(pos, sbe.carrierFace());
    }
    if (lanes == null) return original.call(world, pos, state);
    var previous = morerailangle$seed.get();
    TrackGraph first = null;
    try {
      for (var lane : lanes) {
        morerailangle$seed.set(new Seed(world, pos.immutable(), lane, center));
        var graph = original.call(world, pos, state);
        if (first == null) first = graph;
      }
    } finally {
      if (previous == null) morerailangle$seed.remove();
      else morerailangle$seed.set(previous);
    }
    return first;
  }

  @WrapOperation(
      method = "addInitialEndsOf",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/simibubi/create/content/trains/track/ITrackBlock;getConnected(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;ZLcom/simibubi/create/content/trains/graph/TrackNodeLocation;)Ljava/util/Collection;"),
      require = 1,
      allow = 1)
  private static Collection<TrackNodeLocation.DiscoveredLocation> laneSeed(
      ITrackBlock track,
      BlockGetter world,
      BlockPos pos,
      BlockState state,
      boolean linear,
      TrackNodeLocation connectedTo,
      Operation<Collection<TrackNodeLocation.DiscoveredLocation>> original) {
    var points = original.call(track, world, pos, state, linear, connectedTo);
    var seed = morerailangle$seed.get();
    if (seed == null || seed.world() != world || !seed.pos().equals(pos)) return points;
    return points.stream()
        .filter(
            p ->
                LaneLocation.id(p) == seed.lane().id()
                    && p.getLocation().distanceToSqr(seed.center()) < 1e-10)
        .toList();
  }
}
