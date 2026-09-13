/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.AngleLockState;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Before startPrediction sends the vanilla use packet; never queues a deferred click. */
@Mixin(MultiPlayerGameMode.class)
abstract class ClientPlacementConfirmationMixin {
  @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true, require = 1)
  private void morerailangle$awaitConfirmation(
      LocalPlayer player,
      InteractionHand hand,
      BlockHitResult hit,
      CallbackInfoReturnable<InteractionResult> cir) {
    if (AngleLockState.pending(player) && AngleLockState.effectiveHand(player) == hand)
      cir.setReturnValue(InteractionResult.FAIL);
  }
}
