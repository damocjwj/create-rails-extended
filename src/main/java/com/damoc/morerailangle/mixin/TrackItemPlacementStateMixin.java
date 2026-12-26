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
import com.damoc.morerailangle.track.spatial.SpatialPlane;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlock;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockItem;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackShape;
import com.simibubi.create.foundation.block.ProperWaterloggedBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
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
    if (!((Object) this instanceof TrackBlockItem) || context.getPlayer() == null) {
      return original.call(block, context);
    }
    BlockPos pos = context.getClickedPos();
    Level level = context.getLevel();
    Direction face = context.getClickedFace();
    BlockState existing = level.getBlockState(pos);
    if (existing.getBlock() instanceof SpatialTrackBlock) {
      face = existing.getValue(SpatialTrackBlock.NORMAL);
    }
    if (face != Direction.UP && SpatialPlane.hasSupport(level, pos, face)) {
      TrackAngleResolver.Result angle =
          AngleLockState.resolveSpatialAngle(
              context.getPlayer(), face, context.getPlayer().getLookAngle());
      if (angle.isRational()) {
        if (!context.getItemInHand().has(AllDataComponents.TRACK_CONNECTING_FROM)
            && !SpatialPlane.clearance(
                level,
                pos,
                face,
                angle.rationalAxis(),
                RationalTrackGeometry.CORE_SPAN,
                TrackStyle.of(TrackMaterial.fromItem(context.getItemInHand().getItem())))) {
          return null;
        }
        BlockState state =
            MRAContent.SPATIAL_TRACK_ANCHOR
                .get()
                .defaultBlockState()
                .setValue(SpatialTrackBlock.NORMAL, face)
                .setValue(TrackBlock.SHAPE, TrackShape.XO)
                .setValue(SpatialTrackBlock.RATIONAL_LANE, angle.rationalAxis().ordinal() + 1)
                .setValue(TrackBlock.HAS_BE, true);
        return ProperWaterloggedBlock.withWater(level, state, pos);
      }
      TrackShape shape =
          SpatialPlane.matchShape(
              face, SpatialPlane.toWorldVector(face, new Vec3(angle.stepX(), 0, angle.stepZ())));
      if (shape == null) {
        shape = SpatialPlane.resolveShapeFromLook(face, context.getPlayer().getLookAngle());
      }
      BlockState state =
          MRAContent.SPATIAL_TRACK_ANCHOR
              .get()
              .defaultBlockState()
              .setValue(SpatialTrackBlock.NORMAL, face)
              .setValue(TrackBlock.SHAPE, shape)
              .setValue(SpatialTrackBlock.RATIONAL_LANE, 0)
              .setValue(TrackBlock.HAS_BE, true);
      return ProperWaterloggedBlock.withWater(level, state, pos);
    }
    if (context.getItemInHand().has(AllDataComponents.TRACK_CONNECTING_FROM)) {
      return original.call(block, context);
    }
    var angle =
        TrackAngleResolver.resolve(
            AngleLockState.look(context.getPlayer(), context.getPlayer().getLookAngle()));
    if (!angle.isRational()) return original.call(block, context);
    if (!RationalPlacementPlan.standalone(
            level,
            pos,
            angle.rationalAxis(),
            TrackMaterial.fromItem(context.getItemInHand().getItem()))
        .validate(level)) return null;
    var state =
        MRAContent.RATIONAL_TRACK_ANCHOR
            .get()
            .defaultBlockState()
            .setValue(RationalTrackBlock.AXIS, angle.rationalAxis());
    return ProperWaterloggedBlock.withWater(level, state, pos);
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
    if (!((Object) this instanceof TrackBlockItem)) {
      return original.call(level, state, pos, collision);
    }
    if (state.getBlock() instanceof SpatialTrackBlock) {
      var shape =
          SpatialTrackBlock.placementCollisionShape(
              level,
              pos,
              state,
              TrackMaterial.fromItem(context.getItemInHand().getItem()),
              collision);
      return level.isUnobstructed(null, shape.move(pos.getX(), pos.getY(), pos.getZ()));
    }
    if (!(state.getBlock() instanceof RationalTrackBlock)) {
      return original.call(level, state, pos, collision);
    }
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
