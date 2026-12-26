/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.RationalTrackTargeting;
import com.simibubi.create.content.trains.track.TrackBlockItem;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** Substitutes a snapped rational endpoint without replacing Create's item interaction flow. */
@Mixin(value = TrackBlockItem.class, remap = false)
abstract class TrackBlockItemMixin {
  @ModifyArgs(
      method = "useOn",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/simibubi/create/content/trains/track/TrackPlacement;tryConnect(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/item/ItemStack;ZZ)Lcom/simibubi/create/content/trains/track/TrackPlacement$PlacementInfo;"),
      require = 1,
      allow = 1)
  private void morerailangle$substituteRationalTarget(Args args) {
    Level level = args.get(0);
    Player player = args.get(1);
    BlockPos rawTarget = args.get(2);
    net.minecraft.world.level.block.state.BlockState candidateState = args.get(3);
    ItemStack stack = args.get(4);
    RationalTrackTargeting.ResolvedTarget target =
        RationalTrackTargeting.resolve(level, player, rawTarget, candidateState, stack);
    if (target == null) {
      return;
    }
    args.set(2, target.position());
    args.set(3, target.state());
  }
}
