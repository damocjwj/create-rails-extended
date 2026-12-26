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
import com.damoc.morerailangle.track.spatial.SpatialPlane;
import com.damoc.morerailangle.track.spatial.SpatialStraightLinks;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlock;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlockEntity;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.trains.track.*;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Runs outside NeoForge's onPlaceItemIntoWorld transaction, so canceled events cannot lose extra
 * items.
 */
@Mixin(ItemStack.class)
abstract class StandaloneTrackCostMixin {
  @WrapMethod(method = "useOn", require = 1)
  private InteractionResult morerailangle$pricedNode(
      UseOnContext use, Operation<InteractionResult> original) {
    var stack = (ItemStack) (Object) this;
    var player = use.getPlayer();
    var level = use.getLevel();
    if (player == null
        || !(stack.getItem() instanceof TrackBlockItem item)
        || stack.has(AllDataComponents.TRACK_CONNECTING_FROM)
        || (use.getHand() == InteractionHand.MAIN_HAND
            && level.getBlockState(use.getClickedPos()).getBlock() instanceof ITrackBlock))
      return original.call(use);
    var context = item.updatePlacementContext(new BlockPlaceContext(use));
    if (context == null || !context.canPlace()) return original.call(use);
    var state = item.getPlacementState(use);
    if (state == null) return original.call(use);
    if (state.getBlock() instanceof SpatialTrackBlock
        && SpatialTrackBlock.rationalAxis(state) != null) {
      var pos = context.getClickedPos();
      var face = state.getValue(SpatialTrackBlock.NORMAL);
      var axis = SpatialTrackBlock.rationalAxis(state);
      var mat = TrackMaterial.fromItem(item);
      var style = TrackStyle.of(mat);
      if (!SpatialPlane.clearance(level, pos, face, axis, RationalTrackGeometry.CORE_SPAN, style)) {
        return InteractionResult.FAIL;
      }
      List<BlockPos> linkPeers = new ArrayList<>(2);
      int extra = 0;
      for (int sign : new int[] {-1, 1}) {
        BlockPos peer = SpatialPlane.offset(pos, face, axis, sign);
        if (level.getBlockEntity(peer) instanceof SpatialTrackBlockEntity sbe
            && sbe.carrierFace() == face
            && sbe.hasAxis(axis)
            && !sbe.straightLinks().containsKey(pos)) {
          var selfSpan =
              new RationalTrackGeometry.Span(
                  sign < 0 ? axis.length() / 2.0 : -RationalTrackGeometry.CORE_HALF_LENGTH,
                  sign > 0 ? axis.length() / 2.0 : -RationalTrackGeometry.CORE_HALF_LENGTH);
          var peerSpan =
              new RationalTrackGeometry.Span(
                  sign > 0 ? axis.length() / 2.0 : -RationalTrackGeometry.CORE_HALF_LENGTH,
                  sign < 0 ? axis.length() / 2.0 : -RationalTrackGeometry.CORE_HALF_LENGTH);
          if (!SpatialPlane.clearance(level, pos, face, axis, selfSpan, style)
              || !SpatialPlane.clearance(level, peer, face, axis, peerSpan, style)) {
            return InteractionResult.FAIL;
          }
          linkPeers.add(peer);
          extra += axis.cost() - 1;
        }
      }
      int cost = 1 + extra;
      if (!player.isCreative() && TrackInventory.count(player, item) < cost) {
        if (!level.isClientSide)
          player.displayClientMessage(
              com.simibubi.create.foundation.utility.CreateLang.translateDirect(
                  "track.not_enough_tracks"),
              true);
        return InteractionResult.FAIL;
      }
      var before = level.getBlockState(pos);
      var result = original.call(use);
      if (!level.isClientSide
          && result.consumesAction()
          && before.canBeReplaced()
          && level.getBlockState(pos).getBlock() instanceof SpatialTrackBlock
          && level.getBlockState(pos).getValue(SpatialTrackBlock.NORMAL) == face
          && SpatialTrackBlock.rationalAxis(level.getBlockState(pos)) == axis) {
        if (!player.isCreative() && cost > 1) TrackInventory.consume(player, item, cost - 1);
        for (BlockPos peer : linkPeers) {
          if (SpatialTrackBlock.getAnchor(level, peer) != null) {
            SpatialStraightLinks.connect(level, pos, peer, mat);
          }
        }
      }
      return result;
    }
    if (!(state.getBlock() instanceof RationalTrackBlock)) return original.call(use);
    var pos = context.getClickedPos();
    var axis = state.getValue(RationalTrackBlock.AXIS);
    var plan = RationalPlacementPlan.standalone(level, pos, axis, TrackMaterial.fromItem(item));
    if (!plan.validate(level)) return InteractionResult.FAIL;
    int cost = 1 + plan.extraCost();
    if (!player.isCreative() && TrackInventory.count(player, item) < cost) {
      if (!level.isClientSide)
        player.displayClientMessage(
            com.simibubi.create.foundation.utility.CreateLang.translateDirect(
                "track.not_enough_tracks"),
            true);
      return InteractionResult.FAIL;
    }
    var before = level.getBlockState(pos);
    var result = original.call(use);
    if (!level.isClientSide
        && result.consumesAction()
        && before.canBeReplaced()
        && level.getBlockState(pos).getBlock() instanceof RationalTrackBlock
        && level.getBlockState(pos).getValue(RationalTrackBlock.AXIS) == axis) {
      if (!player.isCreative()) TrackInventory.consume(player, item, cost - 1);
      plan.applyLinks(level, TrackMaterial.fromItem(item));
    }
    return result;
  }
}
