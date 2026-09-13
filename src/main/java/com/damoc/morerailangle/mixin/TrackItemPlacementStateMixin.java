/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.registry.MRAContent;
import com.damoc.morerailangle.track.*;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.trains.track.TrackBlockItem;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.foundation.block.ProperWaterloggedBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Preserve BlockItem.place's permission, collision, event, sound and inventory lifecycle. */
@Mixin(BlockItem.class)
abstract class TrackItemPlacementStateMixin {
  @WrapOperation(
      method = "getPlacementState",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/level/block/Block;getStateForPlacement(Lnet/minecraft/world/item/context/BlockPlaceContext;)Lnet/minecraft/world/level/block/state/BlockState;"),
      require = 1)
  private BlockState morerailangle$standaloneState(
      Block block, BlockPlaceContext context, Operation<BlockState> original) {
    if (!((Object) this instanceof TrackBlockItem)
        || context.getPlayer() == null
        || context.getItemInHand().has(AllDataComponents.TRACK_CONNECTING_FROM))
      return original.call(block, context);
    var angle =
        TrackAngleResolver.resolve(
            AngleLockState.look(context.getPlayer(), context.getPlayer().getLookAngle()));
    if (!angle.isRational()) return original.call(block, context);
    if (!RationalPlacementPlan.standalone(
            context.getLevel(),
            context.getClickedPos(),
            angle.rationalAxis(),
            TrackMaterial.fromItem(context.getItemInHand().getItem()))
        .validate(context.getLevel())) return null;
    var state =
        MRAContent.RATIONAL_TRACK_ANCHOR
            .get()
            .defaultBlockState()
            .setValue(RationalTrackBlock.AXIS, angle.rationalAxis());
    return ProperWaterloggedBlock.withWater(context.getLevel(), state, context.getClickedPos());
  }

  @WrapOperation(
      method = "canPlace",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/level/Level;isUnobstructed(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Z"),
      require = 1)
  private boolean morerailangle$materialCollision(
      Level level,
      BlockState state,
      BlockPos pos,
      CollisionContext collision,
      Operation<Boolean> original,
      @Local(argsOnly = true) BlockPlaceContext context) {
    if (!(state.getBlock() instanceof RationalTrackBlock)
        || !((Object) this instanceof TrackBlockItem))
      return original.call(level, state, pos, collision);
    var shape =
        RationalTrackBlock.placementCollisionShape(
            level,
            pos,
            state.getValue(RationalTrackBlock.AXIS),
            TrackMaterial.fromItem(context.getItemInHand().getItem()),
            collision);
    // Same entity obstruction check as Level.isUnobstructed(state, pos, context), including the
    // player.
    return level.isUnobstructed(null, shape.move(pos.getX(), pos.getY(), pos.getZ()));
  }
}
