/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.performance;

import static com.simibubi.create.content.trains.track.TrackBlock.SHAPE;
import static net.minecraft.world.level.block.Block.box;

import com.damoc.morerailangle.track.*;
import com.simibubi.create.content.trains.track.ITrackBlock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Frozen pre-optimization implementation, for development-only parity and A/B checks. */
public final class BaselineBodyShapes {
  private record ShapeKey(
      RationalAxis axis,
      RationalTrackGeometry.Span span,
      double halfWidth,
      double bottom,
      double top) {}

  private static final Map<ShapeKey, VoxelShape> INTERACTION_SHAPES =
      new java.util.concurrent.ConcurrentHashMap<>();

  public static VoxelShape bodyShape(
      BlockGetter level,
      BlockPos pos,
      BlockState state,
      CollisionContext context,
      boolean collision) {
    VoxelShape result = net.minecraft.world.phys.shapes.Shapes.empty();
    for (var vector : ((ITrackBlock) state.getBlock()).getTrackAxes(level, pos, state)) {
      var axis = RationalAxis.fromDirection(vector);
      var ranges =
          collision
              ? TrackBody.ranges(level, pos, TrackLane.from(vector))
              : TrackBody.outlineRanges(level, pos, TrackLane.from(vector));
      for (var range : ranges) {
        var original =
            range
                .material()
                .getBlock()
                .defaultBlockState()
                .setValue(
                    SHAPE,
                    axis == null
                        ? TrackLane.from(vector).stockShape()
                        : com.simibubi.create.content.trains.track.TrackShape.ZO);
        var shape =
            collision
                ? original.getCollisionShape(level, pos, context)
                : original.getShape(level, pos, context);
        if (axis == null) {
          ShapeQueryMetrics.merge();
          result = net.minecraft.world.phys.shapes.Shapes.or(result, shape);
          continue;
        }
        if (collision && shape.isEmpty()) continue;
        var style = range.style();
        double bottom = collision ? shape.bounds().minY : 0;
        double top = collision ? shape.bounds().maxY : style.height();
        var key = new ShapeKey(axis, range.span(), style.halfWidth(), bottom, top);
        ShapeQueryMetrics.merge();
        result =
            net.minecraft.world.phys.shapes.Shapes.or(
                result,
                INTERACTION_SHAPES.computeIfAbsent(
                    key, BaselineBodyShapes::createInteractionShape));
      }
    }
    return result;
  }

  private static VoxelShape createInteractionShape(ShapeKey key) {
    ShapeQueryMetrics.build();
    RationalAxis axis = key.axis();
    RationalTrackGeometry.Span span = key.span();
    Vec3 along = axis.unit(1);
    Vec3 across = new Vec3(-along.z, 0, along.x);
    // Same local selection length as Create's smooth LONG_ORTHO outline.  The stepped voxelisation
    // is used only for ray casting; TrackBlockOutlineMixin draws one rotated cuboid instead.
    double halfWidth = key.halfWidth();
    double cellPadding = (Math.abs(along.x) + Math.abs(along.z)) / 32.0;
    double acrossLimit = halfWidth + cellPadding;
    int minCell =
        (int) Math.floor((0.5 - RationalTrackGeometry.horizontalReach(axis, halfWidth)) * 16) - 1;
    int maxCell =
        (int) Math.ceil((0.5 + RationalTrackGeometry.horizontalReach(axis, halfWidth)) * 16) + 1;
    List<VoxelShape> rows = new ArrayList<>();

    for (int zCell = minCell; zCell < maxCell; zCell++) {
      int runStart = Integer.MIN_VALUE;
      for (int xCell = minCell; xCell <= maxCell; xCell++) {
        boolean inside = false;
        if (xCell < maxCell) {
          double x = (xCell + 0.5) / 16.0 - 0.5;
          double z = (zCell + 0.5) / 16.0 - 0.5;
          inside =
              x * along.x + z * along.z >= -span.negative() - cellPadding
                  && x * along.x + z * along.z <= span.positive() + cellPadding
                  && Math.abs(x * across.x + z * across.z) <= acrossLimit;
        }
        if (inside && runStart == Integer.MIN_VALUE) {
          runStart = xCell;
        } else if (!inside && runStart != Integer.MIN_VALUE) {
          rows.add(box(runStart, key.bottom() * 16, zCell, xCell, key.top() * 16, zCell + 1));
          runStart = Integer.MIN_VALUE;
        }
      }
    }
    return net.minecraft.world.phys.shapes.Shapes.or(
            rows.getFirst(), rows.subList(1, rows.size()).toArray(VoxelShape[]::new))
        .optimize();
  }
}
