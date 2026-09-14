/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.diagnostics;

import com.damoc.morerailangle.development.performance.*;
import com.damoc.morerailangle.track.RationalTrackBlock;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RationalTrackBlock.class, remap = false)
abstract class ShapeQueryMixin {
  @WrapMethod(method = "bodyShape", require = 1)
  private static VoxelShape measure(
      BlockGetter world,
      BlockPos pos,
      BlockState state,
      CollisionContext context,
      boolean collision,
      Operation<VoxelShape> original) {
    boolean active = ShapeQueryMetrics.active();
    long start = active ? System.nanoTime() : 0;
    try {
      if (world instanceof ClientLevel && Boolean.getBoolean("morerailangle.shapeBaseline"))
        return BaselineBodyShapes.bodyShape(world, pos, state, context, collision);
      return original.call(world, pos, state, context, collision);
    } finally {
      if (active) {
        ShapeQueryMetrics.calls++;
        ShapeQueryMetrics.nanos += System.nanoTime() - start;
      }
    }
  }

  @Inject(method = "createInteractionShape", at = @At("HEAD"), require = 1)
  private static void build(CallbackInfoReturnable<VoxelShape> ci) {
    ShapeQueryMetrics.build();
  }
}
