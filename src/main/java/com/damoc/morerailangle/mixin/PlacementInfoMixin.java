/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.RationalPlacementInfoHolder;
import com.damoc.morerailangle.track.RationalPlacementPlan;
import com.simibubi.create.content.trains.track.TrackPlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = TrackPlacement.PlacementInfo.class, remap = false)
abstract class PlacementInfoMixin implements RationalPlacementInfoHolder {
  @Unique private RationalPlacementPlan morerailangle$rationalPlan;

  @Override
  public RationalPlacementPlan morerailangle$getRationalPlan() {
    return morerailangle$rationalPlan;
  }

  @Override
  public void morerailangle$setRationalPlan(RationalPlacementPlan plan) {
    morerailangle$rationalPlan = plan;
  }
}
