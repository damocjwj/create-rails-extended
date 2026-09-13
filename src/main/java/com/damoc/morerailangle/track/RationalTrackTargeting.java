/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import com.damoc.morerailangle.registry.MRAContent;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackPlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Shared target substitution used by Create's click and preview paths. */
public final class RationalTrackTargeting {
  private RationalTrackTargeting() {}

  public static @Nullable ResolvedTarget resolve(
      Level level, Player player, BlockPos rawTarget, ItemStack stack) {
    TrackPlacement.ConnectingFrom connectingFrom =
        stack.get(AllDataComponents.TRACK_CONNECTING_FROM);
    if (connectingFrom == null
        || level.getBlockState(rawTarget).getBlock() instanceof ITrackBlock) {
      return null;
    }

    TrackAngleResolver.Result angle =
        TrackAngleResolver.resolve(AngleLockState.look(player, player.getLookAngle()));
    if (!angle.isRational()) {
      return null;
    }

    BlockState startState = level.getBlockState(connectingFrom.pos());
    TrackAngleResolver.Target target;
    if (startState.getBlock() instanceof RationalTrackBlock
        && RationalAxis.fromDirection(connectingFrom.axis()) == angle.rationalAxis()) {
      target = TrackAngleResolver.snap(connectingFrom.pos(), rawTarget, angle);
    } else {
      // A transition endpoint must not be constrained to a line through the start: doing so gives
      // Create's two endpoint tangents a zero-radius intersection. The clicked block is already an
      // integer-grid endpoint; subsequent same-axis extensions will use strict rational snapping.
      target = new TrackAngleResolver.Target(angle.rationalAxis(), 0, rawTarget);
    }
    BlockState state =
        MRAContent.RATIONAL_TRACK_ANCHOR
            .get()
            .defaultBlockState()
            .setValue(RationalTrackBlock.AXIS, target.axis())
            .setValue(TrackBlock.HAS_BE, true);
    return new ResolvedTarget(target.position(), state, angle, target);
  }

  public record ResolvedTarget(
      BlockPos position,
      BlockState state,
      TrackAngleResolver.Result angle,
      TrackAngleResolver.Target target) {}
}
