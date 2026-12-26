/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.RationalPlacementInfoHolder;
import com.damoc.morerailangle.track.RationalPlacementPlan;
import com.damoc.morerailangle.track.RationalTrackBlock;
import com.damoc.morerailangle.track.RationalTrackGeometry;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackPaver;
import com.simibubi.create.content.trains.track.TrackPlacement;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Expands Create's rational straight extents into complete physical primitives. */
@Mixin(value = TrackPlacement.class, remap = false)
abstract class TrackPlacementMixin {
  @Inject(method = "tryConnect", at = @At("HEAD"), cancellable = true, require = 1)
  private static void morerailangle$trySpatialConnect(
      Level level,
      Player player,
      BlockPos pos2,
      BlockState state2,
      ItemStack stack,
      boolean girder,
      boolean maximiseTurn,
      CallbackInfoReturnable<TrackPlacement.PlacementInfo> cir) {
    if (com.damoc.morerailangle.track.spatial.SpatialTrackPlacement.handles(
        level, pos2, state2, stack)) {
      cir.setReturnValue(
          com.damoc.morerailangle.track.spatial.SpatialTrackPlacement.tryConnect(
              level, player, pos2, state2, stack, girder, maximiseTurn));
    }
  }

  @org.spongepowered.asm.mixin.injection.ModifyVariable(
      method = "placeTracks",
      at = @At("HEAD"),
      argsOnly = true,
      ordinal = 0,
      require = 1)
  private static BlockState stockStartState(
      BlockState state, @Local(argsOnly = true) TrackPlacement.PlacementInfo info) {
    return stockLaneState(state, ((PlacementInfoAccessor) (Object) info).morerailangle$getAxis1());
  }

  @org.spongepowered.asm.mixin.injection.ModifyVariable(
      method = "placeTracks",
      at = @At("HEAD"),
      argsOnly = true,
      ordinal = 1,
      require = 1)
  private static BlockState stockEndState(
      BlockState state, @Local(argsOnly = true) TrackPlacement.PlacementInfo info) {
    return stockLaneState(state, ((PlacementInfoAccessor) (Object) info).morerailangle$getAxis2());
  }

  private static BlockState stockLaneState(BlockState state, Vec3 vector) {
    var lane = com.damoc.morerailangle.track.TrackLane.from(vector);
    if (state.getBlock() instanceof RationalTrackBlock && lane != null && lane.rational() == null)
      return state.setValue(
          com.simibubi.create.content.trains.track.TrackBlock.SHAPE, lane.stockShape());
    return state;
  }

  @Redirect(
      method = "tryConnect",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/entity/player/Player;getLookAngle()Lnet/minecraft/world/phys/Vec3;"),
      require = 1,
      allow = 1)
  private static Vec3 morerailangle$lockedTargetLook(
      Player instance,
      Level level,
      Player player,
      BlockPos pos2,
      BlockState state2,
      ItemStack stack,
      boolean girder,
      boolean maximiseTurn) {
    Vec3 look = instance.getLookAngle();
    return level.getBlockState(pos2).getBlock() instanceof ITrackBlock
        ? look
        : com.damoc.morerailangle.track.AngleLockState.look(instance, look);
  }

  @Redirect(
      method = "placeTracks",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"),
      require = 3,
      allow = 3)
  private static boolean morerailangle$placeTechnicalEndpoint(
      Level instance,
      BlockPos pos,
      BlockState state,
      int flags,
      Level level,
      TrackPlacement.PlacementInfo info,
      BlockState state1,
      BlockState state2,
      BlockPos targetPos1,
      BlockPos targetPos2,
      boolean simulate) {
    RationalPlacementPlan plan =
        ((RationalPlacementInfoHolder) (Object) info).morerailangle$getRationalPlan();
    if (plan == null || !plan.contains(pos)) {
      return instance.setBlock(pos, state, flags);
    }
    return plan.placeAt(instance, pos, info.trackMaterial);
  }

  @Inject(method = "placeTracks", at = @At("HEAD"), require = 1)
  private static void morerailangle$prepareRationalPlan(
      Level level,
      TrackPlacement.PlacementInfo info,
      BlockState state1,
      BlockState state2,
      BlockPos targetPos1,
      BlockPos targetPos2,
      boolean simulate,
      CallbackInfoReturnable<TrackPlacement.PlacementInfo> cir) {
    var plan = RationalPlacementPlan.create(level, info);
    plan.captureCosts(level);
    ((RationalPlacementInfoHolder) (Object) info).morerailangle$setRationalPlan(plan);
  }

  @Inject(method = "placeTracks", at = @At("RETURN"), require = 1)
  private static void morerailangle$finishRationalPlan(
      Level level,
      TrackPlacement.PlacementInfo info,
      BlockState state1,
      BlockState state2,
      BlockPos targetPos1,
      BlockPos targetPos2,
      boolean simulate,
      CallbackInfoReturnable<TrackPlacement.PlacementInfo> cir) {
    RationalPlacementPlan plan =
        ((RationalPlacementInfoHolder) (Object) info).morerailangle$getRationalPlan();
    if (plan == null || !plan.active()) {
      return;
    }
    info.requiredTracks += plan.extraCost();
    if (!simulate) plan.applyLinks(level, info.trackMaterial);
    if (simulate && !plan.validate(level)) {
      PlacementInfoAccessor accessor = (PlacementInfoAccessor) (Object) info;
      accessor.morerailangle$setValid(false);
      info.withMessage(plan.failure());
      return;
    }
  }

  @Redirect(
      method = "paveTracks",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/simibubi/create/content/trains/track/TrackPaver;paveStraight(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/Vec3;ILnet/minecraft/world/level/block/Block;ZLjava/util/Set;)I"),
      require = 1,
      allow = 1)
  private static int morerailangle$paveRationalNodes(
      Level level,
      BlockPos startPos,
      net.minecraft.world.phys.Vec3 direction,
      int extent,
      Block block,
      boolean simulate,
      Set<BlockPos> visited,
      Level enclosingLevel,
      TrackPlacement.PlacementInfo info,
      BlockItem blockItem,
      boolean enclosingSimulate) {
    RationalPlacementPlan plan =
        ((RationalPlacementInfoHolder) (Object) info).morerailangle$getRationalPlan();
    if (plan != null && plan.active() && RationalPlacementPlan.isRationalDirection(direction)) {
      return plan.paveNodes(
          level,
          startPos.above(),
          com.damoc.morerailangle.track.RationalAxis.fromDirection(direction),
          block,
          simulate,
          visited,
          info.trackMaterial);
    }
    return TrackPaver.paveStraight(level, startPos, direction, extent, block, simulate, visited);
  }

  @Inject(
      method = "tryConnect",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/simibubi/create/content/trains/track/TrackPlacement;placeTracks(Lnet/minecraft/world/level/Level;Lcom/simibubi/create/content/trains/track/TrackPlacement$PlacementInfo;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Z)Lcom/simibubi/create/content/trains/track/TrackPlacement$PlacementInfo;",
              ordinal = 0,
              shift = At.Shift.AFTER),
      cancellable = true,
      require = 1,
      allow = 1)
  private static void morerailangle$stopObstructedRationalPlacement(
      Level level,
      Player player,
      BlockPos pos2,
      BlockState state2,
      ItemStack stack,
      boolean girder,
      boolean maximiseTurn,
      CallbackInfoReturnable<TrackPlacement.PlacementInfo> cir,
      @Local(name = "info") TrackPlacement.PlacementInfo info) {
    if (!((PlacementInfoAccessor) (Object) info).morerailangle$isValid()) {
      cir.setReturnValue(info);
    }
  }

  @Inject(
      method = "tryConnect",
      at =
          @At(
              value = "FIELD",
              target =
                  "Lcom/simibubi/create/content/trains/track/TrackPlacement$PlacementInfo;end1Extent:I",
              opcode = Opcodes.GETFIELD,
              ordinal = 3),
      require = 1,
      allow = 1)
  private static void morerailangle$splitAlignedRationalConnection(
      Level level,
      Player player,
      BlockPos pos2,
      BlockState state2,
      ItemStack stack,
      boolean girder,
      boolean maximiseTurn,
      CallbackInfoReturnable<TrackPlacement.PlacementInfo> cir,
      @Local(name = "info") TrackPlacement.PlacementInfo info,
      @Local(name = "pos1") BlockPos pos1,
      @Local(name = "axis1") Vec3 firstAxis,
      @Local(name = "axis2") Vec3 secondAxis,
      @Local(name = "skipCurve") LocalBooleanRef skipCurve) {
    PlacementInfoAccessor accessor = (PlacementInfoAccessor) (Object) info;
    boolean rationalStart = level.getBlockState(pos1).getBlock() instanceof RationalTrackBlock;
    if (!rationalStart || !(state2.getBlock() instanceof RationalTrackBlock)) {
      return;
    }
    var axis = com.damoc.morerailangle.track.RationalAxis.fromDirection(firstAxis);
    if (axis == null
        || axis != com.damoc.morerailangle.track.RationalAxis.fromDirection(secondAxis)) {
      return;
    }

    Integer k = RationalTrackGeometry.primitiveCount(pos1, pos2, axis);
    if (k == null || k == 0) return;
    // Native no-curve loop excludes extent: exactly |k| + 1 complete blocks are needed.
    accessor.morerailangle$setEnd1Extent(Math.abs(k) + 1);
    accessor.morerailangle$setEnd2Extent(0);
    skipCurve.set(true);
  }

  @Redirect(
      method = "tryConnect",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/simibubi/create/content/trains/track/ITrackBlock;getCurveStart(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"),
      require = 3,
      allow = 3)
  private static Vec3 morerailangle$dispatchCurveStart(
      ITrackBlock track, BlockGetter world, BlockPos pos, BlockState state, Vec3 axis) {
    return ((ITrackBlock) state.getBlock()).getCurveStart(world, pos, state, axis);
  }
}
