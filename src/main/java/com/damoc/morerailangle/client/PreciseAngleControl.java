/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

import com.damoc.morerailangle.MoreRailAngle;
import com.damoc.morerailangle.network.AngleSelectionPayload;
import com.damoc.morerailangle.track.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = MoreRailAngle.MOD_ID, value = Dist.CLIENT)
public final class PreciseAngleControl {
  public static final KeyMapping KEY =
      new KeyMapping(
          "key.morerailangle.precise_angle",
          KeyConflictContext.IN_GAME,
          InputConstants.Type.KEYSYM,
          GLFW.GLFW_KEY_LEFT_ALT,
          "key.categories.morerailangle");
  private static long sequence;
  private static boolean active, blocked;
  private static Object world;
  private static InteractionHand hand;
  private static Item item;
  private static double scroll;

  private PreciseAngleControl() {}

  private static void send(int axis, InteractionHand effective) {
    var mc = Minecraft.getInstance();
    if (mc.player == null || mc.getConnection() == null) return;
    InteractionHand used = effective == null ? InteractionHand.MAIN_HAND : effective;
    AngleLockState.predict(mc.player, ++sequence, used, axis);
    PacketDistributor.sendToServer(new AngleSelectionPayload(sequence, used, axis));
  }

  private static void release() {
    if (active) send(-1, hand);
    active = false;
    scroll = 0;
    world = null;
    item = null;
    hand = null;
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Pre event) {
    var mc = Minecraft.getInstance();
    boolean down = KEY.isDown();
    if (mc.player == null
        || mc.level == null
        || mc.screen != null
        || !mc.isWindowActive()
        || mc.player.isSpectator()) {
      release();
      blocked = true;
      return;
    }
    if (!down) {
      release();
      blocked = false;
      return;
    }
    var effective = AngleLockState.effectiveHand(mc.player);
    if (effective == null
        || active
            && (world != mc.level
                || hand != effective
                || item != mc.player.getItemInHand(effective).getItem())) {
      release();
      blocked = true;
      return;
    }
    if (active || blocked) return;
    var snapshot = RationalTrackPreview.snapshot();
    if (snapshot == null) return;
    world = mc.level;
    hand = effective;
    item = mc.player.getItemInHand(effective).getItem();
    active = true;
    if (snapshot.state().getBlock()
        instanceof com.damoc.morerailangle.track.spatial.SpatialTrackBlock) {
      var normal =
          snapshot.state().getValue(com.damoc.morerailangle.track.spatial.SpatialTrackBlock.NORMAL);
      var local =
          com.damoc.morerailangle.track.spatial.SpatialPlane.toLocalVector(normal, snapshot.axis());
      int index =
          TrackAngleResolver.indexOf(new net.minecraft.world.phys.Vec3(local.x, 0, local.z));
      send(AngleLockState.SPATIAL_AXIS_OFFSET + index, hand);
    } else {
      send(TrackAngleResolver.indexOf(snapshot.axis()), hand);
    }
  }

  @SubscribeEvent
  public static void scroll(InputEvent.MouseScrollingEvent event) {
    var mc = Minecraft.getInstance();
    if (!active || !KEY.isDown() || mc.player == null || mc.screen != null || !mc.isWindowActive())
      return;
    if (hand != AngleLockState.effectiveHand(mc.player)
        || item != mc.player.getItemInHand(hand).getItem()) return;
    var snapshot = RationalTrackPreview.snapshot();
    if (snapshot == null) return;
    var value = AngleLockState.get(mc.player);
    if (value == null || value.axis() < 0) return;
    if (event.getScrollDeltaY() == 0) return;
    event.setCanceled(true);
    scroll += event.getScrollDeltaY();
    int steps = (int) scroll;
    if (steps == 0) return;
    scroll -= steps;
    int base = AngleLockState.candidateIndex(value.axis());
    if (base < 0) return;
    boolean isSpatial =
        snapshot.state().getBlock()
            instanceof com.damoc.morerailangle.track.spatial.SpatialTrackBlock;
    int next = Math.floorMod(base + steps, TrackAngleResolver.candidates().size());
    send((isSpatial ? AngleLockState.SPATIAL_AXIS_OFFSET : 0) + next, hand);
  }

  @SubscribeEvent
  public static void logout(
      net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
    var player = Minecraft.getInstance().player;
    if (player != null) AngleLockState.clear(player);
    active = false;
    blocked = false;
    world = null;
    hand = null;
    item = null;
    scroll = 0;
  }
}
