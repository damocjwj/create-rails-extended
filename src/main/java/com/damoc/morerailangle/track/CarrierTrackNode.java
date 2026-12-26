/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackMaterial;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Common read/schematic surface shared by ground rational and wall/ceiling spatial carriers. */
public interface CarrierTrackNode {
  BlockPos getBlockPos();

  BlockState getBlockState();

  Level getLevel();

  Direction carrierFace();

  Map<TrackLane, TrackMaterial> lanes();

  Map<BlockPos, TrackMaterial> straightLinks();

  Map<BlockPos, BezierConnection> getConnections();

  boolean hasAxis(RationalAxis axis);

  void retainSchematicLinks(Set<BlockPos> retained);
}
