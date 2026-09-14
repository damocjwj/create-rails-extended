/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.schematic;

import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import java.util.ArrayList;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Legal display/projectile stacks, with a marker for cumulative native cannon simulation. */
public final class SchematicTrackRequirement extends ItemRequirement {
  public final boolean needsReservations;

  public SchematicTrackRequirement(Map<Item, Integer> totals) {
    super(new ArrayList<StackRequirement>());
    boolean split = false;
    for (var entry : totals.entrySet()) {
      var prototype = new ItemStack(entry.getKey());
      int maximum = prototype.getMaxStackSize();
      split |= entry.getValue() > maximum;
      for (int left = entry.getValue(); left > 0; left -= maximum)
        requiredItems.add(
            new StackRequirement(
                prototype.copyWithCount(Math.min(left, maximum)), ItemUseType.CONSUME));
    }
    needsReservations = split;
  }
}
