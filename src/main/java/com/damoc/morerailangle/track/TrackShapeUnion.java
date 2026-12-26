/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import java.util.List;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Geometry only: no owner, level, entity, or collision-context references in cache keys. */
public final class TrackShapeUnion {
  private static final LoadingCache<List<VoxelShape>, VoxelShape> CACHE =
      CacheBuilder.newBuilder().maximumSize(1024).build(CacheLoader.from(TrackShapeUnion::merge));

  private TrackShapeUnion() {}

  /** Callers supply the current nonempty components in their original order. */
  public static VoxelShape of(List<VoxelShape> components) {
    return switch (components.size()) {
      case 0 -> Shapes.empty();
      case 1 -> components.getFirst();
      default -> CACHE.getUnchecked(List.copyOf(components));
    };
  }

  private static VoxelShape merge(List<VoxelShape> components) {
    VoxelShape result = Shapes.empty();
    for (VoxelShape component : components) result = Shapes.or(result, component);
    return result;
  }
}
