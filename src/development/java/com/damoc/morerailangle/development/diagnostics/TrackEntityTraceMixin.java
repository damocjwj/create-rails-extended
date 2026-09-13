/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.diagnostics;

import com.damoc.morerailangle.development.trace.TrackPlacementTrace;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.trains.track.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = TrackBlockEntity.class, remap = false)
abstract class TrackEntityTraceMixin {
  @WrapMethod(method = "addConnection", require = 1)
  private void adding(BezierConnection curve, Operation<Void> original) {
    if (!TrackPlacementTrace.ENABLED) {
      original.call(curve);
      return;
    }
    long begin = System.nanoTime();
    TrackPlacementTrace.log("ADD_BEGIN", curve.bePositions, 0);
    try {
      original.call(curve);
    } finally {
      TrackPlacementTrace.entity("ADD_END", (TrackBlockEntity) (Object) this, begin);
    }
  }

  @WrapMethod(method = "read", require = 1)
  private void reading(
      CompoundTag tag,
      HolderLookup.Provider registries,
      boolean clientPacket,
      Operation<Void> original) {
    if (!TrackPlacementTrace.ENABLED || !clientPacket) {
      original.call(tag, registries, clientPacket);
      return;
    }
    long begin = System.nanoTime();
    original.call(tag, registries, clientPacket);
    var be = (TrackBlockEntity) (Object) this;
    if (!be.getConnections().isEmpty()) TrackPlacementTrace.entity("CLIENT_READ", be, begin);
  }
}
