/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackPlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = TrackPlacement.PlacementInfo.class, remap = false)
public interface PlacementInfoAccessor {
  @Accessor("curve")
  BezierConnection morerailangle$getCurve();

  @Accessor("valid")
  boolean morerailangle$isValid();

  @Accessor("valid")
  void morerailangle$setValid(boolean valid);

  @Accessor("message")
  String morerailangle$getMessage();

  @Accessor("end1Extent")
  int morerailangle$getEnd1Extent();

  @Accessor("end2Extent")
  int morerailangle$getEnd2Extent();

  @Accessor("end1Extent")
  void morerailangle$setEnd1Extent(int extent);

  @Accessor("end2Extent")
  void morerailangle$setEnd2Extent(int extent);

  @Accessor("end1")
  Vec3 morerailangle$getEnd1();

  @Accessor("end2")
  Vec3 morerailangle$getEnd2();

  @Accessor("axis1")
  Vec3 morerailangle$getAxis1();

  @Accessor("axis2")
  Vec3 morerailangle$getAxis2();

  @Accessor("pos1")
  BlockPos morerailangle$getPos1();

  @Accessor("pos2")
  BlockPos morerailangle$getPos2();
}
