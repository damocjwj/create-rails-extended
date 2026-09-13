/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

import com.simibubi.create.AllDataComponents;
import com.simibubi.create.AllTags;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockItem;
import com.simibubi.create.content.trains.track.TrackPlacement;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** One producer for the HUD; connections are captured inside Create's main preview call. */
@net.neoforged.fml.common.EventBusSubscriber(
    modid = com.damoc.morerailangle.MoreRailAngle.MOD_ID,
    value = net.neoforged.api.distmarker.Dist.CLIENT)
public final class RationalTrackPreview {
  public record ConnectionContext(
      Object world, Object from, InteractionHand hand, Object item, long sequence, int axis) {}

  public static final PreviewSession<
          ConnectionContext, PreviewCacheKey, TrackPlacement.PlacementInfo>
      CONNECTION = new PreviewSession<>();
  private static final PreviewState<PreviewSnapshot> FRAME = new PreviewState<>();
  private static Object world;
  private static Object selection;
  private static Object item;
  private static BlockPos hitPos;

  private RationalTrackPreview() {}

  /**
   * Exactly the hand priority used by Create 6.0.10 clientTick, not new offhand interaction rules.
   */
  public static InteractionHand effectiveHand() {
    var player = Minecraft.getInstance().player;
    if (player == null) return null;
    if (AllTags.AllBlockTags.TRACKS.matches(player.getMainHandItem()))
      return InteractionHand.MAIN_HAND;
    if (AllTags.AllBlockTags.TRACKS.matches(player.getOffhandItem()))
      return InteractionHand.OFF_HAND;
    return null;
  }

  public static boolean visibleContext() {
    var mc = Minecraft.getInstance();
    return mc.level != null
        && mc.player != null
        && !mc.options.hideGui
        && mc.screen == null
        && !mc.player.isSpectator()
        && effectiveHand() != null
        && mc.hitResult instanceof BlockHitResult hit
        && hit.getType() == HitResult.Type.BLOCK;
  }

  public static void begin() {
    FRAME.begin();
    world = selection = item = null;
    hitPos = null;
  }

  @net.neoforged.bus.api.SubscribeEvent
  public static void logout(
      net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
    begin();
    clearConnection();
  }

  public static void clearConnection() {
    CONNECTION.clear();
    com.damoc.morerailangle.track.RationalPreviewCache.main = null;
    TrackPlacement.cached = null;
  }

  public static void capture(
      BlockPos pos, BlockState state, Vec3 axis, TrackPlacement.PlacementInfo info) {
    publish(
        new PreviewSnapshot(
            effectiveHand(), PreviewSnapshot.Mode.CONNECTING, pos, state, axis, info));
  }

  private static void publish(PreviewSnapshot snapshot) {
    if (!visibleContext()) return;
    var mc = Minecraft.getInstance();
    var stack = mc.player.getItemInHand(snapshot.hand());
    world = mc.level;
    selection = stack.get(AllDataComponents.TRACK_CONNECTING_FROM);
    item = stack.getItem();
    hitPos = ((BlockHitResult) mc.hitResult).getBlockPos();
    FRAME.publish(snapshot);
  }

  /** Called after every native clientTick return, including the no-selection path. */
  public static void complete() {
    if (!visibleContext() || FRAME.current() != null) return;
    var mc = Minecraft.getInstance();
    var hand = effectiveHand();
    var stack = mc.player.getItemInHand(hand);
    if (stack.has(AllDataComponents.TRACK_CONNECTING_FROM)
        || !(stack.getItem() instanceof TrackBlockItem trackItem)) return;
    var hit = (BlockHitResult) mc.hitResult;
    BlockPos pos = hit.getBlockPos();
    BlockState state = mc.level.getBlockState(pos);
    var mode = PreviewSnapshot.Mode.EXISTING;
    // Only main-hand clicks select an existing track. Offhand still uses BlockItem placement.
    if (hand != InteractionHand.MAIN_HAND || !(state.getBlock() instanceof ITrackBlock)) {
      var use = new UseOnContext(mc.player, hand, hit);
      var context = trackItem.updatePlacementContext(new BlockPlaceContext(use));
      if (context == null || !context.canPlace()) return;
      state = trackItem.getPlacementState(use);
      if (state == null) return;
      pos = context.getClickedPos();
      mode = PreviewSnapshot.Mode.STANDALONE;
    }
    if (!(state.getBlock() instanceof ITrackBlock track)) return;
    Vec3 axis =
        track.getNearestTrackAxis(mc.level, pos, state, mc.player.getLookAngle()).getFirst();
    publish(
        new PreviewSnapshot(
            hand,
            mode,
            pos,
            state,
            TrackAngleDisplay.directed(axis, mc.player.getLookAngle()),
            null));
  }

  public static PreviewSnapshot snapshot() {
    var value = FRAME.current();
    var mc = Minecraft.getInstance();
    if (value == null) return null;
    if (!visibleContext()
        || world != mc.level
        || value.hand() != effectiveHand()
        || item != mc.player.getItemInHand(value.hand()).getItem()
        || !java.util.Objects.equals(
            selection,
            mc.player.getItemInHand(value.hand()).get(AllDataComponents.TRACK_CONNECTING_FROM))
        || !hitPos.equals(((BlockHitResult) mc.hitResult).getBlockPos())) {
      begin();
      clearConnection();
      return null;
    }
    return value;
  }
}
