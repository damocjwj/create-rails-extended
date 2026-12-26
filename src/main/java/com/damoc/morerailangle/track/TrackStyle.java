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
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

/** Optional Railways 0.2.1 profiles: common-side values only, no optional class linkage. */
public record TrackStyle(
    double railOffset, double halfWidth, double height, boolean monorail, boolean phantom) {
  public static final double STANDARD_RAIL_OFFSET = (double) .965f;
  public static final TrackStyle STANDARD =
      new TrackStyle(STANDARD_RAIL_OFFSET, 1.375, .25, false, false);
  public static final double MAX_HALF_WIDTH = 1.875;
  public static final double MAX_HEIGHT = 1;
  private static final java.util.Map<TrackMaterial, TrackStyle> CACHE =
      new java.util.concurrent.ConcurrentHashMap<>();

  public static TrackStyle of(TrackMaterial material) {
    if (material == null) return STANDARD;
    return CACHE.computeIfAbsent(
        material, m -> resolve(m.trackType.id.toString(), m.id.toString()));
  }

  // IDs are the registry contract, not localized names; phantom STANDARD is a UNIVERSAL exception.
  public static TrackStyle resolve(String type, String material) {
    boolean phantom =
        material.equals("railways:phantom") || material.startsWith("railways:phantom_");
    if (type.equals("railways:monorail")) return new TrackStyle(0, .5, 1, true, phantom);
    double adjustment =
        switch (type) {
          case "railways:wide_gauge" -> .5;
          case "railways:narrow_gauge" -> -.4375;
          case "railways:universal" ->
              material.endsWith("_wide") ? .5 : (material.equals("railways:phantom") ? 0 : -.4375);
          default -> 0;
        };
    return new TrackStyle(
        STANDARD_RAIL_OFFSET + adjustment, STANDARD.halfWidth + adjustment, .25, false, phantom);
  }

  public double minSpatialTurnRadius() {
    if (monorail) return 5.5;
    if (railOffset > STANDARD_RAIL_OFFSET + 0.1) return 7.0;
    if (railOffset < STANDARD_RAIL_OFFSET - 0.1) return 3.8;
    return 5.5;
  }

  public double minSpatialTurnHandleFactor() {
    if (monorail) return 6.5;
    if (railOffset > STANDARD_RAIL_OFFSET + 0.1) return 8.5;
    if (railOffset < STANDARD_RAIL_OFFSET - 0.1) return 4.5;
    return 6.5;
  }

  public static void evict(TrackMaterial material) {
    if (material != null) CACHE.remove(material);
  }

  public static TrackMaterial materialAt(BlockGetter world, BlockPos pos, Vec3 direction) {
    var lane = TrackLane.from(direction);
    return TrackOverlay.lanes(world, pos).getOrDefault(lane, TrackMaterial.ANDESITE);
  }
}
