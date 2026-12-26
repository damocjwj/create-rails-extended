/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.client.PreviewCacheKey;
import com.damoc.morerailangle.client.PreviewLineGeometry;
import com.damoc.morerailangle.client.RationalTrackPreview;
import com.damoc.morerailangle.client.TrackAngleDisplay;
import com.damoc.morerailangle.track.*;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.trains.track.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Version-pinned client preview hooks, deliberately excluded from dedicated servers. */
@Mixin(value = TrackPlacement.class, remap = false)
abstract class TrackPlacementClientMixin {
  private static boolean morerailangle$captured;

  @Inject(method = "clientTick", at = @At("HEAD"), require = 1)
  private static void morerailangle$beginFrame(CallbackInfo ci) {
    RationalTrackPreview.begin();
    morerailangle$rationalPreviewActive = false;
    morerailangle$captured = false;
  }

  @Inject(method = "clientTick", at = @At("RETURN"), require = 1)
  private static void morerailangle$finishFrame(CallbackInfo ci) {
    RationalTrackPreview.complete();
    if (!morerailangle$captured) {
      RationalTrackPreview.clearConnection();
    }
  }

  private static boolean morerailangle$rationalPreviewActive;

  @Redirect(
      method = "clientTick",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/simibubi/create/content/trains/track/TrackPlacement;tryConnect(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/item/ItemStack;ZZ)Lcom/simibubi/create/content/trains/track/TrackPlacement$PlacementInfo;",
              ordinal = 0),
      require = 1,
      allow = 1)
  private static TrackPlacement.PlacementInfo morerailangle$substituteRationalPreviewTarget(
      Level level,
      Player player,
      BlockPos rawTarget,
      BlockState state,
      ItemStack stack,
      boolean girder,
      boolean smooth) {
    RationalTrackTargeting.ResolvedTarget target =
        RationalTrackTargeting.resolve(level, player, rawTarget, state, stack);
    var from = stack.get(AllDataComponents.TRACK_CONNECTING_FROM);
    BlockPos pos = target == null ? rawTarget : target.position();
    BlockState resolvedState = target == null ? state : target.state();
    boolean spatialPreview =
        resolvedState.getBlock() instanceof com.damoc.morerailangle.track.spatial.SpatialTrackBlock
            || (from != null
                && (!com.damoc.morerailangle.track.spatial.SpatialCurves.isWorldUp(from.normal())
                    || level.getBlockState(from.pos()).getBlock()
                        instanceof com.damoc.morerailangle.track.spatial.SpatialTrackBlock));
    morerailangle$rationalPreviewActive =
        target != null
            || spatialPreview
            || resolvedState.getBlock() instanceof RationalTrackBlock
            || (from != null
                && level.getBlockState(from.pos()).getBlock() instanceof RationalTrackBlock);
    var nearest =
        ((ITrackBlock) resolvedState.getBlock())
            .getNearestTrackAxis(level, pos, resolvedState, player.getLookAngle());
    morerailangle$captured = true;
    var lock = AngleLockState.get(player);
    var context =
        new RationalTrackPreview.ConnectionContext(
            level,
            from,
            RationalTrackPreview.effectiveHand(),
            stack.getItem(),
            lock == null ? 0 : lock.sequence(),
            lock == null ? -1 : lock.axis());
    if (RationalTrackPreview.CONNECTION.enter(context, morerailangle$rationalPreviewActive)) {
      TrackPlacement.cached = null;
      RationalPreviewCache.main = null;
    }
    TrackPlacement.PlacementInfo info;
    if (!morerailangle$rationalPreviewActive) {
      // No inventory hash or world revision invalidation on the entirely stock path.
      info = TrackPlacement.tryConnect(level, player, pos, resolvedState, stack, girder, smooth);
    } else {
      var key =
          PreviewCacheKey.capture(
              player,
              pos,
              resolvedState,
              nearest.getFirst(),
              nearest.getSecond(),
              stack,
              girder,
              smooth,
              RationalPreviewCache.worldRevision);
      info = RationalTrackPreview.CONNECTION.get(key);
      if (info == null) {
        TrackPlacement.cached = null;
        info = TrackPlacement.tryConnect(level, player, pos, resolvedState, stack, girder, smooth);
        RationalTrackPreview.CONNECTION.put(key, info);
      }
    }
    RationalPreviewCache.main = info;
    Vec3 axis = nearest.getFirst();
    Vec3 reference = player.getLookAngle();
    if (from != null) {
      var startState = level.getBlockState(from.pos());
      if (startState.getBlock() instanceof ITrackBlock startTrack) {
        var sourceAxis =
            startTrack.getNearestTrackAxis(level, from.pos(), startState, from.axis()).getFirst();
        if (Math.abs(sourceAxis.normalize().dot(axis.normalize())) > 1 - 1e-6) {
          Vec3 displacement = Vec3.atLowerCornerOf(pos.subtract(from.pos()));
          if (displacement.lengthSqr() > 0) reference = displacement;
        }
      }
    }
    Vec3 displayedAxis =
        spatialPreview
            ? axis.scale(axis.dot(reference) < 0 ? -1 : 1)
            : TrackAngleDisplay.directed(axis, reference);
    RationalTrackPreview.capture(pos, resolvedState, displayedAxis, info);
    return info;
  }

  @WrapOperation(
      method = "clientTick",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/simibubi/create/content/trains/track/TrackPlacement;line(ILnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)V"),
      require = 4,
      allow = 4)
  private static void morerailangle$physicalStraightPreview(
      int id, Vec3 v, Vec3 inset, Vec3 extent, Operation<Void> original) {
    var info = RationalPreviewCache.main;
    if (info == null) {
      original.call(id, v, inset, extent);
      return;
    }
    var a = (PlacementInfoAccessor) (Object) info;
    boolean first = id <= 2;
    BlockPos pos = first ? a.morerailangle$getPos1() : a.morerailangle$getPos2();
    Vec3 step = first ? a.morerailangle$getAxis1() : a.morerailangle$getAxis2();
    if (a.morerailangle$isValid()
        && pos != null
        && step != null
        && RationalPlacementPlan.isRationalDirection(step)) {
      int count =
          (first ? a.morerailangle$getEnd1Extent() : a.morerailangle$getEnd2Extent())
              + (a.morerailangle$getCurve() == null ? 0 : 1);
      if (count == 0) return;
      var plan = ((RationalPlacementInfoHolder) (Object) info).morerailangle$getRationalPlan();
      var axis = RationalAxis.fromDirection(step);
      var level = Minecraft.getInstance().level;
      BlockPos last = pos.offset(BlockPos.containing(step.scale(count - 1)));
      int sign = step.dot(axis.vector()) < 0 ? -1 : 1;
      var startSpan =
          plan != null
              ? plan.spanAt(level, pos, axis)
              : RationalTrackGeometry.span(
                  axis,
                  RationalStraightLinks.mask(level, pos, axis)
                      | (count > 1 ? (sign > 0 ? 2 : 1) : 0));
      var lastSpan =
          plan != null
              ? plan.spanAt(level, last, axis)
              : RationalTrackGeometry.span(
                  axis,
                  RationalStraightLinks.mask(level, last, axis)
                      | (count > 1 ? (sign > 0 ? 1 : 2) : 0));
      Vec3 begin = RationalTrackGeometry.modelEnd(pos, axis, startSpan, -sign);
      Vec3 finish = RationalTrackGeometry.modelEnd(last, axis, lastSpan, sign);
      var geometry =
          PreviewLineGeometry.relocate(
              v, first ? a.morerailangle$getEnd1() : a.morerailangle$getEnd2(), begin, finish);
      v = geometry.start();
      inset = geometry.inset();
      extent = geometry.extent();
    } else {
      Vec3 normal = first ? a.morerailangle$getNormal1() : a.morerailangle$getNormal2();
      if (normal != null
          && !com.damoc.morerailangle.track.spatial.SpatialCurves.isWorldUp(normal)) {
        var face = com.damoc.morerailangle.track.spatial.SpatialPlane.normalFromVector(normal);
        var lane =
            face == null || step == null
                ? null
                : com.damoc.morerailangle.track.spatial.SpatialPlane.matchLane(face, step);
        if (a.morerailangle$isValid() && pos != null && lane != null && lane.rational() != null) {
          int count =
              (first ? a.morerailangle$getEnd1Extent() : a.morerailangle$getEnd2Extent())
                  + (a.morerailangle$getCurve() == null ? 0 : 1);
          if (count == 0) return;
          var axis = lane.rational();
          var level = Minecraft.getInstance().level;
          var local = com.damoc.morerailangle.track.spatial.SpatialPlane.toLocalVector(face, step);
          int sign = (local.x * axis.dx() + local.z * axis.dz()) < 0 ? -1 : 1;
          BlockPos last =
              com.damoc.morerailangle.track.spatial.SpatialPlane.offset(
                  pos, face, axis, sign * (count - 1));
          int mask1 =
              com.damoc.morerailangle.track.spatial.SpatialStraightLinks.mask(
                  level, pos, face, axis);
          int mask2 =
              com.damoc.morerailangle.track.spatial.SpatialStraightLinks.mask(
                  level, last, face, axis);
          var span1 =
              RationalTrackGeometry.span(axis, mask1 | (count > 1 ? (sign > 0 ? 2 : 1) : 0));
          var span2 =
              RationalTrackGeometry.span(axis, mask2 | (count > 1 ? (sign > 0 ? 1 : 2) : 0));
          Vec3 unit =
              com.damoc.morerailangle.track.spatial.SpatialPlane.toWorldVector(face, axis.unit(1));
          Vec3 begin =
              com.damoc.morerailangle.track.spatial.SpatialPlane.faceCenter(pos, face)
                  .add(unit.scale(sign < 0 ? span1.positive() : -span1.negative()));
          Vec3 finish =
              com.damoc.morerailangle.track.spatial.SpatialPlane.faceCenter(last, face)
                  .add(unit.scale(sign < 0 ? -span2.negative() : span2.positive()));
          var geometry =
              PreviewLineGeometry.relocate(
                  v, first ? a.morerailangle$getEnd1() : a.morerailangle$getEnd2(), begin, finish);
          Vec3 shift = normal.normalize().scale(0.25).add(0, -0.25, 0);
          v = geometry.start().add(shift);
          inset = geometry.inset();
          extent = geometry.extent();
        } else {
          v = v.add(0, -0.25, 0).add(normal.normalize().scale(0.25));
        }
      }
      original.call(id, v, inset, extent);
      return;
    }
    original.call(id, v, inset, extent);
  }

  @WrapOperation(
      method = "clientTick",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/createmod/catnip/outliner/Outliner;showLine(Ljava/lang/Object;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/createmod/catnip/outliner/Outline$OutlineParams;"),
      require = 2,
      allow = 2)
  private static net.createmod.catnip.outliner.Outline.OutlineParams
      morerailangle$spatialCurvePreview(
          net.createmod.catnip.outliner.Outliner outliner,
          Object key,
          Vec3 start,
          Vec3 end,
          Operation<net.createmod.catnip.outliner.Outline.OutlineParams> original) {
    var info = RationalPreviewCache.main;
    if (info != null) {
      var curve = ((PlacementInfoAccessor) (Object) info).morerailangle$getCurve();
      if (com.damoc.morerailangle.track.spatial.SpatialCurves.isSpatial(curve)
          && key instanceof net.createmod.catnip.data.Pair<?, ?> pair
          && pair.getSecond() instanceof Integer idx) {
        int seg = Math.max(1, curve.getSegmentCount());
        double t = Math.clamp((idx / 2) / (double) seg, 0.0, 1.0);
        Vec3 normal =
            com.damoc.morerailangle.track.spatial.SpatialCurves.normal(curve, t).normalize();
        Vec3 shift = normal.scale(0.25).add(0, -0.25, 0);
        return original.call(outliner, key, start.add(shift), end.add(shift));
      }
    }
    return original.call(outliner, key, start, end);
  }

  @Redirect(
      method = "clientTick",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/phys/BlockHitResult;getDirection()Lnet/minecraft/core/Direction;",
              ordinal = 1),
      require = 1,
      allow = 1)
  private static Direction morerailangle$suppressStockHintsForRational(BlockHitResult hit) {
    return morerailangle$rationalPreviewActive ? Direction.DOWN : hit.getDirection();
  }
}
