/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import com.damoc.morerailangle.track.spatial.SpatialPlane;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackMaterial;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;

/** Material ownership of the immutable core and each paid half-link. No network traversal. */
public final class TrackBody {
  private TrackBody() {}

  public record Range(double start, double end, TrackMaterial material) {
    public TrackStyle style() {
      return TrackStyle.of(material);
    }

    public RationalTrackGeometry.Span span() {
      return new RationalTrackGeometry.Span(-start, end);
    }
  }

  public static List<Range> ranges(BlockGetter level, BlockPos pos, TrackLane lane) {
    TrackMaterial material =
        TrackOverlay.lanes(level, pos).getOrDefault(lane, TrackMaterial.ANDESITE);
    if (lane.rational() == null)
      return List.of(new Range(-lane.vector().length() / 2, lane.vector().length() / 2, material));
    var result = new ArrayList<Range>(3);
    result.add(
        new Range(
            -RationalTrackGeometry.CORE_HALF_LENGTH,
            RationalTrackGeometry.CORE_HALF_LENGTH,
            material));
    if (level.getBlockEntity(pos) instanceof RationalTrackBlockEntity be) {
      var axis = lane.rational();
      for (int sign : new int[] {-1, 1}) {
        var linked = be.straightLinks().get(axis.offset(pos, sign, pos.getY()));
        if (linked != null)
          result.add(
              new Range(
                  sign < 0 ? -axis.length() / 2 : RationalTrackGeometry.CORE_HALF_LENGTH,
                  sign < 0 ? -RationalTrackGeometry.CORE_HALF_LENGTH : axis.length() / 2,
                  linked));
      }
    }
    return List.copyOf(result);
  }

  public static List<Range> outlineRanges(BlockGetter level, BlockPos pos, TrackLane lane) {
    return mergeRanges(ranges(level, pos, lane));
  }

  public static List<Range> spatialRanges(
      BlockGetter level, BlockPos pos, Direction normal, TrackLane lane) {
    TrackMaterial material =
        level.getBlockEntity(pos) instanceof SpatialTrackBlockEntity be
            ? be.material(lane)
            : TrackMaterial.ANDESITE;
    if (lane.rational() == null) {
      return List.of(new Range(-lane.vector().length() / 2, lane.vector().length() / 2, material));
    }
    var result = new ArrayList<Range>(3);
    result.add(
        new Range(
            -RationalTrackGeometry.CORE_HALF_LENGTH,
            RationalTrackGeometry.CORE_HALF_LENGTH,
            material));
    if (level.getBlockEntity(pos) instanceof SpatialTrackBlockEntity be) {
      var axis = lane.rational();
      for (int sign : new int[] {-1, 1}) {
        var linked = be.straightLinks().get(SpatialPlane.offset(pos, normal, axis, sign));
        if (linked != null) {
          result.add(
              new Range(
                  sign < 0 ? -axis.length() / 2 : RationalTrackGeometry.CORE_HALF_LENGTH,
                  sign < 0 ? -RationalTrackGeometry.CORE_HALF_LENGTH : axis.length() / 2,
                  linked));
        }
      }
    }
    return List.copyOf(result);
  }

  public static List<Range> spatialOutlineRanges(
      BlockGetter level, BlockPos pos, Direction normal, TrackLane lane) {
    return mergeRanges(spatialRanges(level, pos, normal, lane));
  }

  private static List<Range> mergeRanges(List<Range> input) {
    var sorted = new ArrayList<>(input);
    sorted.sort(java.util.Comparator.comparingDouble(Range::start));
    var result = new ArrayList<Range>();
    for (var range : sorted) {
      if (!result.isEmpty()) {
        var last = result.getLast();
        if (last.style().equals(range.style()) && Math.abs(last.end() - range.start()) < 1e-9) {
          result.set(result.size() - 1, new Range(last.start(), range.end(), last.material()));
          continue;
        }
      }
      result.add(range);
    }
    return List.copyOf(result);
  }
}
