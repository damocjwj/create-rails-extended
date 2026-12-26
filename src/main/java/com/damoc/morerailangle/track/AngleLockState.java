/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import com.simibubi.create.AllTags;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;

/**
 * Per-player, side-local ephemeral selection. No world or player reference in the weak-map value.
 */
public final class AngleLockState {
  public record Selection(
      long sequence, InteractionHand hand, Item item, int axis, boolean confirmed) {}

  private static final Map<Player, Selection> STATES =
      Collections.synchronizedMap(new WeakHashMap<>());

  private AngleLockState() {}

  public static InteractionHand effectiveHand(Player player) {
    if (AllTags.AllBlockTags.TRACKS.matches(player.getMainHandItem()))
      return InteractionHand.MAIN_HAND;
    if (AllTags.AllBlockTags.TRACKS.matches(player.getOffhandItem()))
      return InteractionHand.OFF_HAND;
    return null;
  }

  public static Selection get(Player player) {
    var value = STATES.get(player);
    if (value != null
        && value.axis() >= 0
        && (value.hand() != effectiveHand(player)
            || player.getItemInHand(value.hand()).getItem() != value.item())) {
      value = new Selection(value.sequence(), value.hand(), value.item(), -1, true);
      STATES.put(player, value);
    }
    return value;
  }

  public static final int SPATIAL_AXIS_OFFSET = 20;
  public static final int SPATIAL_AXIS_COUNT = TrackAngleResolver.candidates().size();

  public static boolean validAxis(int axis) {
    return axis >= -1 && axis < TrackAngleResolver.candidates().size() + SPATIAL_AXIS_COUNT;
  }

  public static int candidateIndex(int axis) {
    if (axis < 0) {
      return -1;
    }
    int idx = axis >= SPATIAL_AXIS_OFFSET ? axis - SPATIAL_AXIS_OFFSET : axis;
    return idx >= 0 && idx < TrackAngleResolver.candidates().size() ? idx : -1;
  }

  public static TrackAngleResolver.Result resolveSpatialAngle(
      Player player, net.minecraft.core.Direction normal, Vec3 fallbackLook) {
    var selected = get(player);
    int idx = selected == null ? -1 : candidateIndex(selected.axis());
    if (idx >= 0) {
      return TrackAngleResolver.candidates().get(idx);
    }
    return com.damoc.morerailangle.track.spatial.SpatialPlane.resolveAngleFromLook(
        normal, fallbackLook);
  }

  public static com.simibubi.create.content.trains.track.TrackShape resolveSpatialShape(
      Player player, net.minecraft.core.Direction normal, Vec3 fallbackLook) {
    var angle = resolveSpatialAngle(player, normal, fallbackLook);
    if (!angle.isRational()) {
      var shape =
          com.damoc.morerailangle.track.spatial.SpatialPlane.matchShape(
              normal,
              com.damoc.morerailangle.track.spatial.SpatialPlane.toWorldVector(
                  normal, new Vec3(angle.stepX(), 0, angle.stepZ())));
      if (shape != null) {
        return shape;
      }
    }
    return com.damoc.morerailangle.track.spatial.SpatialPlane.resolveShapeFromLook(
        normal, fallbackLook);
  }

  public static void predict(Player player, long sequence, InteractionHand hand, int axis) {
    STATES.put(
        player, new Selection(sequence, hand, player.getItemInHand(hand).getItem(), axis, false));
  }

  public static int accept(Player player, long sequence, InteractionHand hand, int axis) {
    var previous = STATES.get(player);
    if (previous != null && sequence <= previous.sequence()) return previous.axis();
    if (sequence < 0
        || !validAxis(axis)
        || player.isSpectator()
        || (axis != -1 && hand != effectiveHand(player))) axis = -1;
    STATES.put(
        player, new Selection(sequence, hand, player.getItemInHand(hand).getItem(), axis, true));
    return axis;
  }

  public static void acknowledge(Player player, long sequence, int axis) {
    var value = STATES.get(player);
    if (value != null && value.sequence() == sequence && validAxis(axis))
      STATES.put(player, new Selection(sequence, value.hand(), value.item(), axis, true));
  }

  public static void clear(Player player) {
    STATES.remove(player);
  }

  public static boolean pending(Player player) {
    var s = get(player);
    return s != null && !s.confirmed();
  }

  public static Vec3 look(Player player, Vec3 fallback) {
    var selected = get(player);
    int idx = selected == null ? -1 : candidateIndex(selected.axis());
    if (idx < 0) return fallback;
    var axis = TrackAngleResolver.candidates().get(idx);
    var vector = new Vec3(axis.stepX(), 0, axis.stepZ());
    return vector.normalize().scale(vector.dot(fallback) < 0 ? -1 : 1);
  }
}
