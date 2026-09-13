/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.*;
import com.simibubi.create.content.trains.graph.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value = TrackNodeLocation.class, remap = false)
abstract class LaneLocationMixin implements LaneLocation {
  @Unique private int morerailangle$lane;

  public int morerailangle$lane() {
    return morerailangle$lane;
  }

  public void morerailangle$lane(int id) {
    if (id != 0 && TrackLane.byId(id) == null)
      throw new IllegalArgumentException("Unknown track lane " + id);
    morerailangle$lane = id;
  }

  @Inject(method = "equalsIgnoreDim", at = @At("RETURN"), cancellable = true, require = 1)
  private void sameLane(Object other, CallbackInfoReturnable<Boolean> cir) {
    if (cir.getReturnValue()
        && (!(other instanceof LaneLocation lane)
            || lane.morerailangle$lane() != morerailangle$lane)) cir.setReturnValue(false);
  }

  @Inject(method = "hashCode", at = @At("RETURN"), cancellable = true, require = 1)
  private void laneHash(CallbackInfoReturnable<Integer> cir) {
    if (morerailangle$lane != 0) cir.setReturnValue(31 * cir.getReturnValue() + morerailangle$lane);
  }

  @Inject(method = "write", at = @At("RETURN"), require = 1)
  private void saveLane(DimensionPalette palette, CallbackInfoReturnable<CompoundTag> cir) {
    if (morerailangle$lane != 0) cir.getReturnValue().putInt("MRA_Lane", morerailangle$lane);
  }

  @Inject(method = "read", at = @At("RETURN"), require = 1)
  private static void loadLane(
      CompoundTag tag, DimensionPalette palette, CallbackInfoReturnable<TrackNodeLocation> cir) {
    ((LaneLocation) cir.getReturnValue()).morerailangle$lane(tag.getInt("MRA_Lane"));
  }

  @Inject(method = "send", at = @At("TAIL"), require = 1)
  private void sendLane(FriendlyByteBuf buffer, DimensionPalette palette, CallbackInfo ci) {
    buffer.writeVarInt(morerailangle$lane);
  }

  @Inject(method = "receive", at = @At("RETURN"), require = 1)
  private static void receiveLane(
      FriendlyByteBuf buffer,
      DimensionPalette palette,
      CallbackInfoReturnable<TrackNodeLocation> cir) {
    ((LaneLocation) cir.getReturnValue()).morerailangle$lane(buffer.readVarInt());
  }
}
