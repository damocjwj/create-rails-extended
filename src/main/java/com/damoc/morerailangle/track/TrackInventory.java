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
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Same item/tag matching and selected-slot-last policy as Create's connection inventory scan. */
public final class TrackInventory {
  private TrackInventory() {}

  private static List<ItemStack> stacks(Player player) {
    var inventory = player.getInventory();
    var result = new ArrayList<ItemStack>();
    for (int i = 0; i < inventory.items.size(); i++)
      if (i != inventory.selected) result.add(inventory.items.get(i));
    result.add(inventory.items.get(inventory.selected));
    result.addAll(inventory.offhand);
    return result;
  }

  private static boolean matches(ItemStack stack, Item item) {
    return stack.is(item) && AllTags.AllBlockTags.TRACKS.matches(stack);
  }

  public static int count(Player player, Item item) {
    return stacks(player).stream()
        .filter(s -> matches(s, item))
        .mapToInt(ItemStack::getCount)
        .sum();
  }

  public static int countItem(Player player, Item item) {
    return stacks(player).stream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
  }

  public static void consume(Player player, Item item, int amount) {
    for (var stack : stacks(player)) {
      if (!matches(stack, item)) continue;
      int take = Math.min(stack.getCount(), amount);
      stack.shrink(take);
      amount -= take;
      if (amount == 0) break;
    }
    player.getInventory().setChanged();
  }

  public static void consumeItem(Player player, Item item, int amount) {
    for (var stack : stacks(player)) {
      if (!stack.is(item)) continue;
      int take = Math.min(stack.getCount(), amount);
      stack.shrink(take);
      amount -= take;
      if (amount == 0) break;
    }
    player.getInventory().setChanged();
  }
}
