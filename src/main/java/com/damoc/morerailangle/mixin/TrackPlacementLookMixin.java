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
import com.simibubi.create.content.trains.track.TrackBlock;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Only the placement solver sees the selected axis; the camera and existing-track selection are
 * untouched.
 */
@Mixin(value = TrackBlock.class, remap = false)
abstract class TrackPlacementLookMixin {
  @Redirect(
      method = "getStateForPlacement",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/entity/player/Player;getLookAngle()Lnet/minecraft/world/phys/Vec3;"),
      require = 1,
      allow = 1)
  private Vec3 morerailangle$lockedAxis(Player player) {
    return AngleLockState.look(player, player.getLookAngle());
  }
}
