/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

import com.simibubi.create.content.trains.track.TrackPlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Client-internal, ephemeral observation of the main preview, never persisted or sent. */
public record PreviewSnapshot(
    InteractionHand hand,
    Mode mode,
    BlockPos target,
    BlockState state,
    Vec3 axis,
    TrackPlacement.PlacementInfo placement,
    TrackAngleDisplay direction,
    String selectionMode) {
  public PreviewSnapshot(
      InteractionHand hand,
      Mode mode,
      BlockPos target,
      BlockState state,
      Vec3 axis,
      TrackPlacement.PlacementInfo placement) {
    this(hand, mode, target, state, axis, placement, TrackAngleDisplay.of(axis), currentMode());
  }

  private static String currentMode() {
    var player = net.minecraft.client.Minecraft.getInstance().player;
    var value = player == null ? null : com.damoc.morerailangle.track.AngleLockState.get(player);
    return value == null
        ? "auto"
        : !value.confirmed() ? "pending" : value.axis() < 0 ? "auto" : "locked";
  }

  public enum Mode {
    STANDALONE,
    EXISTING,
    CONNECTING
  }
}
