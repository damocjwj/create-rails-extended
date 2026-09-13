/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import com.simibubi.create.content.trains.track.TrackMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/** Paid, persisted, symmetric center-to-center connections; never Bezier entities. */
public final class RationalStraightLinks {
  private RationalStraightLinks() {}

  public static int mask(BlockGetter level, BlockPos pos) {
    if (!(level.getBlockEntity(pos) instanceof RationalTrackBlockEntity be)) return 0;
    var axis = be.getBlockState().getValue(RationalTrackBlock.AXIS);
    return mask(level, pos, axis);
  }

  public static int mask(BlockGetter level, BlockPos pos, RationalAxis axis) {
    if (!(level.getBlockEntity(pos) instanceof RationalTrackBlockEntity be) || !be.hasAxis(axis))
      return 0;
    int mask = 0;
    if (be.straightLinks().containsKey(axis.offset(pos, -1, pos.getY()))) mask |= 1;
    if (be.straightLinks().containsKey(axis.offset(pos, 1, pos.getY()))) mask |= 2;
    return mask;
  }

  public static void connect(Level level, BlockPos a, BlockPos b, TrackMaterial material) {
    var changed = new java.util.LinkedHashSet<BlockPos>();
    connect(level, a, b, material, changed);
    flush(level, changed);
  }

  public static void connect(
      Level level,
      BlockPos a,
      BlockPos b,
      TrackMaterial material,
      java.util.Set<BlockPos> changed) {
    var first = RationalTrackBlock.getAnchor(level, a);
    var second = RationalTrackBlock.getAnchor(level, b);
    if (first == null || second == null)
      throw new IllegalStateException("Missing straight-link endpoint");
    var axis = RationalAxis.fromDirection(Vec3.atLowerCornerOf(b.subtract(a)));
    if (axis == null || !first.hasAxis(axis) || !second.hasAxis(axis))
      throw new IllegalStateException("Missing straight-link axis");
    Integer steps = RationalTrackGeometry.primitiveCount(a, b, axis);
    if (steps == null || Math.abs(steps) != 1)
      throw new IllegalArgumentException("Straight-link endpoints must be adjacent primitives");
    var existing = first.straightLinks().get(b);
    if (existing != null) material = existing;
    if (existing == material && second.straightLinks().get(a) == material) return;
    first.putStraightLink(b, material);
    second.putStraightLink(a, material);
    changed.add(a.immutable());
    changed.add(b.immutable());
  }

  public static void flush(Level level, java.util.Set<BlockPos> changed) {
    for (var pos : changed) {
      var be = RationalTrackBlock.getAnchor(level, pos);
      if (be == null) continue;
      be.notifyUpdate();
      level.scheduleTick(pos, be.getBlockState().getBlock(), 1);
    }
  }

  public static void removeAll(Level level, RationalTrackBlockEntity be) {
    for (var entry : java.util.List.copyOf(be.straightLinks().entrySet())) {
      var axis =
          RationalAxis.fromDirection(
              Vec3.atLowerCornerOf(entry.getKey().subtract(be.getBlockPos())));
      level.getChunkAt(entry.getKey());
      var other = RationalTrackBlock.getAnchor(level, entry.getKey());
      if (other != null) {
        other.removeStraightLink(be.getBlockPos());
        other.notifyUpdate();
        level.scheduleTick(other.getBlockPos(), other.getBlockState().getBlock(), 1);
      }
      if (axis != null
          && !((com.damoc.morerailangle.mixin.TrackEntityAccessor) be).morerailangle$cancelDrops())
        Block.popResource(
            level, be.getBlockPos(), entry.getValue().asStack().copyWithCount(axis.cost() - 1));
    }
    be.clearStraightLinks();
  }
}
