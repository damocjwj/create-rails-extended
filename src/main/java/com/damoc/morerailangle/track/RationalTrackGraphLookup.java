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
import com.damoc.morerailangle.track.spatial.SpatialTrackBlock;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlockEntity;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import java.util.Collection;
import java.util.LinkedHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

public final class RationalTrackGraphLookup {
  private static final Direction[] SPATIAL_FACES = Direction.values();

  private RationalTrackGraphLookup() {}

  public static Collection<BlockPos> adjacent(BlockGetter world, TrackNodeLocation location) {
    var positions = new LinkedHashSet<>(location.allAdjacent());
    Vec3 port = location.getLocation();
    for (RationalAxis axis : RationalAxis.values()) {
      for (int sign : new int[] {-1, 1}) {
        Vec3 centre = port.subtract(axis.vector().scale(sign));
        BlockPos owner = BlockPos.containing(centre);
        if (Vec3.atBottomCenterOf(owner).distanceToSqr(centre) <= 1e-10
            && world.getBlockEntity(owner) instanceof RationalTrackBlockEntity be
            && be.hasAxis(axis)) {
          positions.add(owner);
        }
        for (Direction face : SPATIAL_FACES) {
          Vec3 sCentre = port.subtract(SpatialPlane.toWorldVector(face, axis.vector()).scale(sign));
          BlockPos sOwner =
              BlockPos.containing(sCentre.add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5)));
          if (SpatialPlane.faceCenter(sOwner, face).distanceToSqr(sCentre) <= 1e-10
              && world.getBlockEntity(sOwner) instanceof SpatialTrackBlockEntity sbe
              && sbe.getBlockState().getValue(SpatialTrackBlock.NORMAL) == face
              && sbe.hasAxis(axis)) {
            positions.add(sOwner);
          }
        }
      }
    }
    return positions;
  }
}
