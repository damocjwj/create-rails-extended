/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Upstream fake-track rasterization projects curves onto XZ; skip it for spatial connections. */
@Mixin(value = TrackBlockEntity.class, remap = false)
abstract class SpatialFakeTrackMixin {
  @Inject(method = "manageFakeTracksAlong", at = @At("HEAD"), cancellable = true, require = 1)
  private void morerailangle$skipSpatialFakeTracks(
      BezierConnection connection, boolean remove, CallbackInfo ci) {
    if (SpatialCurves.isSpatial(connection)) {
      ci.cancel();
    }
  }
}
