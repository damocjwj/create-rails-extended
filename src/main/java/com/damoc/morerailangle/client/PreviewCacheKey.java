/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Exact state comparison, not a display string or a potentially colliding inventory hash. */
public record PreviewCacheKey(
    BlockPos target,
    BlockState state,
    Vec3 axis,
    Direction.AxisDirection direction,
    StackState held,
    StackState offhand,
    List<StackState> inventory,
    boolean creative,
    boolean girder,
    boolean smooth,
    long revision) {
  public PreviewCacheKey {
    target = target.immutable();
    inventory = List.copyOf(inventory);
  }

  public record StackState(Item item, int count, DataComponentPatch components) {
    public static StackState of(ItemStack stack) {
      return new StackState(stack.getItem(), stack.getCount(), stack.getComponentsPatch());
    }
  }

  public static PreviewCacheKey capture(
      Player player,
      BlockPos pos,
      BlockState state,
      Vec3 axis,
      Direction.AxisDirection direction,
      ItemStack held,
      boolean girder,
      boolean smooth,
      long revision) {
    return new PreviewCacheKey(
        pos,
        state,
        axis,
        direction,
        StackState.of(held),
        StackState.of(player.getOffhandItem()),
        player.getInventory().items.stream().map(StackState::of).toList(),
        player.isCreative(),
        girder,
        smooth,
        revision);
  }
}
