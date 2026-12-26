/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.spatial.SpatialPose;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = CarriageContraptionEntity.class, remap = false)
abstract class SpatialPoseStorageMixin implements SpatialPose.Holder {
  @Unique private final SpatialPose morerailangle$spatialPose = new SpatialPose();

  @Override
  public SpatialPose morerailangle$spatialPose() {
    return morerailangle$spatialPose;
  }
}
