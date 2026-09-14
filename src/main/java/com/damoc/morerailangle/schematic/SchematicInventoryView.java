/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.schematic;

import java.util.ArrayList;
import java.util.Collection;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/** Slot-only concatenation; extraction rules and storage remain owned by the original handlers. */
public final class SchematicInventoryView implements IItemHandler {
  private record Slot(IItemHandler inventory, int index) {}

  private final ArrayList<Slot> slots = new ArrayList<>();

  public SchematicInventoryView(Collection<IItemHandler> handlers) {
    for (var handler : handlers) {
      if (handler == null) continue;
      for (int i = 0; i < handler.getSlots(); i++) slots.add(new Slot(handler, i));
    }
  }

  @Override
  public int getSlots() {
    return slots.size();
  }

  @Override
  public ItemStack getStackInSlot(int slot) {
    var s = slots.get(slot);
    return s.inventory.getStackInSlot(s.index);
  }

  @Override
  public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
    var s = slots.get(slot);
    return s.inventory.insertItem(s.index, stack, simulate);
  }

  @Override
  public ItemStack extractItem(int slot, int amount, boolean simulate) {
    var s = slots.get(slot);
    return s.inventory.extractItem(s.index, amount, simulate);
  }

  @Override
  public int getSlotLimit(int slot) {
    var s = slots.get(slot);
    return s.inventory.getSlotLimit(s.index);
  }

  @Override
  public boolean isItemValid(int slot, ItemStack stack) {
    var s = slots.get(slot);
    return s.inventory.isItemValid(s.index, stack);
  }
}
