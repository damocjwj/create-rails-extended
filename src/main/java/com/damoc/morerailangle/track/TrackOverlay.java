/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import com.damoc.morerailangle.registry.MRAContent;
import com.simibubi.create.content.trains.graph.*;
import com.simibubi.create.content.trains.track.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.level.*;

/** Atomic carrier conversion. Native curves survive replacement of their owner block. */
public final class TrackOverlay {
  private TrackOverlay() {}

  private record Conversion(Level level, BlockPos pos) {}

  private static final ThreadLocal<Conversion> CONVERTING = new ThreadLocal<>();

  public static boolean preserving(TrackBlockEntity be) {
    var c = CONVERTING.get();
    return c != null && c.level == be.getLevel() && c.pos.equals(be.getBlockPos());
  }

  public static Map<TrackLane, TrackMaterial> lanes(BlockGetter world, BlockPos pos) {
    if (world.getBlockEntity(pos) instanceof RationalTrackBlockEntity be) return be.lanes();
    var state = world.getBlockState(pos);
    if (!(state.getBlock() instanceof ITrackBlock track)) return Map.of();
    var result = new LinkedHashMap<TrackLane, TrackMaterial>();
    for (var vector : track.getTrackAxes(world, pos, state)) {
      var lane = TrackLane.from(vector);
      if (lane != null) result.put(lane, track.getMaterial());
    }
    return result;
  }

  public static boolean supported(Level world, BlockPos pos) {
    var state = world.getBlockState(pos);
    if (state.canBeReplaced()) return true;
    if (!(state.getBlock() instanceof TrackBlock track)
        || state.getBlock() instanceof com.damoc.morerailangle.track.spatial.SpatialTrackBlock)
      return false;
    if (world.getBlockEntity(pos) instanceof TrackBlockEntity be
        && (be.boundLocation != null || be.isTilted())) return false;
    return track.getTrackAxes(world, pos, state).stream().allMatch(v -> TrackLane.from(v) != null);
  }

  public static boolean bound(Level world, BlockPos pos) {
    for (var lane : lanes(world, pos).keySet())
      for (var direction : Direction.AxisDirection.values()) {
        var location = TrackGraphHelper.getGraphLocationAt(world, pos, direction, lane.vector());
        if (location == null) continue;
        var edge = location.graph.getConnection(location.edge.map(location.graph::locateNode));
        if (edge != null
            && edge.getEdgeData().getPoints().stream()
                .anyMatch(p -> Math.abs(p.getLocationOn(edge) - location.position) < .75))
          return true;
      }
    return false;
  }

  public static boolean add(
      Level world, BlockPos pos, Collection<TrackLane> additions, TrackMaterial material) {
    if (world.getBlockEntity(pos) instanceof TrackBlockEntity be && be.isTilted()) return false;
    if (world.getBlockEntity(pos) instanceof RationalTrackBlockEntity be) {
      boolean changed = false;
      for (var lane : additions) changed |= be.addLane(lane, material);
      return changed;
    }
    var existing = world.getBlockState(pos);
    var saved = new LinkedHashMap<>(lanes(world, pos));
    for (var lane : additions) saved.putIfAbsent(lane, material);
    var primary =
        saved.keySet().stream()
            .map(TrackLane::rational)
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(null);
    if (primary == null) return false; // Pure stock placement belongs to Create.
    var old = world.getBlockEntity(pos);
    var data =
        old instanceof TrackBlockEntity ? old.saveWithoutMetadata(world.registryAccess()) : null;
    var state =
        MRAContent.RATIONAL_TRACK_ANCHOR
            .get()
            .defaultBlockState()
            .setValue(RationalTrackBlock.AXIS, primary)
            .setValue(TrackBlock.HAS_BE, true);
    boolean changed;
    var previous = CONVERTING.get();
    CONVERTING.set(new Conversion(world, pos.immutable()));
    try {
      changed =
          world.setBlock(
              pos,
              com.simibubi.create.foundation.block.ProperWaterloggedBlock.withWater(
                  world, state, pos),
              3);
    } finally {
      if (previous == null) CONVERTING.remove();
      else CONVERTING.set(previous);
    }
    if (changed && world.getBlockEntity(pos) instanceof RationalTrackBlockEntity be) {
      if (data != null) be.loadWithComponents(data, world.registryAccess());
      be.replaceLanes(saved);
      world.scheduleTick(pos, state.getBlock(), 1);
    }
    return changed;
  }
}
