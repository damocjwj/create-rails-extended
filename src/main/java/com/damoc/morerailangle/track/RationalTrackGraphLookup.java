/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import java.util.Collection;
import java.util.LinkedHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

public final class RationalTrackGraphLookup {
  private RationalTrackGraphLookup() {}

  public static Collection<BlockPos> adjacent(BlockGetter world, TrackNodeLocation location) {
    var positions = new LinkedHashSet<>(location.allAdjacent());
    Vec3 port = location.getLocation();
    for (RationalAxis axis : RationalAxis.values()) {
      for (int sign : new int[] {-1, 1}) {
        Vec3 centre = port.subtract(axis.vector().scale(sign));
        BlockPos owner = BlockPos.containing(centre);
        if (Vec3.atBottomCenterOf(owner).distanceToSqr(centre) > 1e-10) continue;
        var state = world.getBlockState(owner);
        if (world.getBlockEntity(owner) instanceof RationalTrackBlockEntity be && be.hasAxis(axis))
          positions.add(owner);
      }
    }
    return positions;
  }
}
