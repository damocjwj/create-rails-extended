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
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.foundation.blockEntity.SyncedBlockEntity;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SyncedBlockEntity.class, remap = false)
abstract class TrackSyncTraceMixin {
  @Inject(method = "getUpdateTag", at = @At("RETURN"), require = 1)
  private void serialized(
      HolderLookup.Provider registries, CallbackInfoReturnable<CompoundTag> cir) {
    if (TrackPlacementTrace.ENABLED
        && (Object) this instanceof TrackBlockEntity be
        && !be.getConnections().isEmpty()) TrackPlacementTrace.entity("SERIALIZE_UPDATE", be, 0);
  }
}
