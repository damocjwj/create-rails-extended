/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track.spatial;

import com.damoc.morerailangle.mixin.TrackEntityAccessor;
import com.damoc.morerailangle.track.RationalAxis;
import com.simibubi.create.content.trains.track.TrackMaterial;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/** Paid, persisted, symmetric center-to-center links for rational wall and ceiling tracks. */
public final class SpatialStraightLinks {
  private SpatialStraightLinks() {}

  public static int mask(BlockGetter level, BlockPos pos, Direction normal, RationalAxis axis) {
    if (!(level.getBlockEntity(pos) instanceof SpatialTrackBlockEntity be)
        || be.getBlockState().getValue(SpatialTrackBlock.NORMAL) != normal
        || !be.hasAxis(axis)) {
      return 0;
    }
    int mask = 0;
    if (be.straightLinks().containsKey(SpatialPlane.offset(pos, normal, axis, -1))) {
      mask |= 1;
    }
    if (be.straightLinks().containsKey(SpatialPlane.offset(pos, normal, axis, 1))) {
      mask |= 2;
    }
    return mask;
  }

  public static void connect(Level level, BlockPos a, BlockPos b, TrackMaterial material) {
    Set<BlockPos> changed = new LinkedHashSet<>();
    connect(level, a, b, material, changed);
    flush(level, changed);
  }

  public static void connect(
      Level level, BlockPos a, BlockPos b, TrackMaterial material, Set<BlockPos> changed) {
    SpatialTrackBlockEntity first = SpatialTrackBlock.getAnchor(level, a);
    SpatialTrackBlockEntity second = SpatialTrackBlock.getAnchor(level, b);
    if (first == null || second == null) {
      throw new IllegalStateException("Missing spatial straight-link endpoint");
    }
    Direction face = first.getBlockState().getValue(SpatialTrackBlock.NORMAL);
    if (second.getBlockState().getValue(SpatialTrackBlock.NORMAL) != face) {
      throw new IllegalStateException("Spatial straight-link endpoints occupy different faces");
    }
    Vec3 localDelta = SpatialPlane.toLocalVector(face, Vec3.atLowerCornerOf(b.subtract(a)));
    RationalAxis axis = RationalAxis.fromDirection(localDelta);
    if (axis == null || !first.hasAxis(axis) || !second.hasAxis(axis)) {
      throw new IllegalStateException("Missing spatial straight-link axis");
    }
    Integer steps = SpatialPlane.primitiveCount(a, b, face, axis);
    if (steps == null || Math.abs(steps) != 1) {
      throw new IllegalArgumentException(
          "Spatial straight-link endpoints must be adjacent primitives");
    }
    TrackMaterial existing = first.straightLinks().get(b);
    if (existing != null) {
      material = existing;
    }
    if (existing == material && second.straightLinks().get(a) == material) {
      return;
    }
    first.putStraightLink(b, material);
    second.putStraightLink(a, material);
    changed.add(a.immutable());
    changed.add(b.immutable());
  }

  public static void flush(Level level, Set<BlockPos> changed) {
    for (BlockPos pos : changed) {
      SpatialTrackBlockEntity be = SpatialTrackBlock.getAnchor(level, pos);
      if (be == null) continue;
      be.notifyUpdate();
      level.scheduleTick(pos, be.getBlockState().getBlock(), 1);
    }
  }

  public static void removeAll(Level level, SpatialTrackBlockEntity be) {
    Direction face = be.carrierFace();
    for (var entry : List.copyOf(be.straightLinks().entrySet())) {
      Vec3 localDelta =
          SpatialPlane.toLocalVector(
              face, Vec3.atLowerCornerOf(entry.getKey().subtract(be.getBlockPos())));
      RationalAxis axis = RationalAxis.fromDirection(localDelta);
      level.getChunkAt(entry.getKey());
      SpatialTrackBlockEntity other = SpatialTrackBlock.getAnchor(level, entry.getKey());
      if (other != null) {
        other.removeStraightLink(be.getBlockPos());
        other.notifyUpdate();
        level.scheduleTick(other.getBlockPos(), other.getBlockState().getBlock(), 1);
      }
      if (axis != null && !((TrackEntityAccessor) be).morerailangle$cancelDrops()) {
        Block.popResource(
            level, be.getBlockPos(), entry.getValue().asStack().copyWithCount(axis.cost() - 1));
      }
    }
    be.clearStraightLinks();
  }
}
