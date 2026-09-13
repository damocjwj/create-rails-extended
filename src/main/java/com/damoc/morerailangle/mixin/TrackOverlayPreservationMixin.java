/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.TrackOverlay;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.simibubi.create.content.trains.track.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = TrackBlock.class, remap = false)
abstract class TrackOverlayPreservationMixin {
  @WrapOperation(
      method = "onRemove",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/simibubi/create/content/trains/track/TrackBlockEntity;removeInboundConnections(Z)V"),
      require = 1,
      allow = 1)
  private void preserveCurves(TrackBlockEntity be, boolean drops, Operation<Void> original) {
    if (!TrackOverlay.preserving(be)) original.call(be, drops);
  }
}
