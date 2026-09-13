/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.diagnostics;

import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import dev.engine_room.flywheel.lib.visualization.VisualizationHelper;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Update packets can precede the chunk renderer's first registration of a stock endpoint visual.
 */
@Mixin(value = TrackBlockEntity.class, remap = false)
abstract class StockTrackVisualRefreshMixin {
  @Inject(method = "read", at = @At("RETURN"), require = 1)
  private void ensureVisualRegistered(
      CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
    var be = (TrackBlockEntity) (Object) this;
    if (!clientPacket
        || be.getLevel() == null
        || !be.getLevel().isClientSide
        || be.isRemoved()
        || be.getConnections().values().stream().noneMatch(BezierConnection::isPrimary)) return;
    // Create already queues UPDATE. Flywheel ignores UPDATE for a not-yet-registered visual.
    // Its public ADD is idempotent: absent visuals are created; existing visuals are untouched.
    // Keep native batching/threading, TrackVisual, lighting, instance lifetime and backend choice.
    // Unregistered rational renderers and the disabled backend naturally remain no-ops.
    VisualizationHelper.tryAddBlockEntity(be);
  }
}
