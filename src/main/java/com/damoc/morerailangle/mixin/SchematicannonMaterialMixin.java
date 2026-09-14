/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.schematic.SchematicInventoryView;
import com.damoc.morerailangle.schematic.SchematicTrackRequirement;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import java.util.LinkedHashSet;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Rational requirements only: still use Create's matcher, consumer and pause handling. */
@Mixin(value = SchematicannonBlockEntity.class, remap = false)
abstract class SchematicannonMaterialMixin {
  @Shadow protected LinkedHashSet<IItemHandler> attachedInventories;
  @Unique private boolean morerailangle$reserve;
  @Unique private boolean morerailangle$trackRequirement;
  @Unique private ItemStackHandler morerailangle$simulation;

  @Inject(method = "tickPrinter", at = @At("RETURN"), require = 1)
  private void clear(CallbackInfo ci) {
    morerailangle$simulation = null;
    morerailangle$reserve = false;
    morerailangle$trackRequirement = false;
  }

  @ModifyExpressionValue(
      method = "tickPrinter",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/simibubi/create/content/schematics/SchematicPrinter;getCurrentRequirement()Lcom/simibubi/create/content/schematics/requirement/ItemRequirement;"),
      require = 1,
      allow = 1)
  private ItemRequirement begin(ItemRequirement requirement) {
    morerailangle$trackRequirement = requirement instanceof SchematicTrackRequirement;
    morerailangle$reserve =
        requirement instanceof SchematicTrackRequirement r && r.needsReservations;
    morerailangle$simulation = null;
    return requirement;
  }

  @WrapOperation(
      method = "tickPrinter",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/simibubi/create/content/schematics/cannon/SchematicannonBlockEntity;grabItemsFromAttachedInventories(Lcom/simibubi/create/content/schematics/requirement/ItemRequirement$StackRequirement;Z)Z"),
      require = 2,
      allow = 2)
  private boolean reserve(
      SchematicannonBlockEntity cannon,
      ItemRequirement.StackRequirement stack,
      boolean simulate,
      Operation<Boolean> original) {
    if (!morerailangle$trackRequirement
        || !morerailangle$reserve && attachedInventories.size() <= 1)
      return original.call(cannon, stack, simulate);
    // A single combined view also prevents native extraction from taking the full request
    // again from each separate inventory when only the remainder is still needed.
    var saved = attachedInventories;
    var combined = new SchematicInventoryView(saved);
    boolean reserve = simulate && morerailangle$reserve;
    if (reserve && morerailangle$simulation == null) {
      morerailangle$simulation = new ItemStackHandler(combined.getSlots());
      for (int slot = 0; slot < combined.getSlots(); slot++)
        morerailangle$simulation.setStackInSlot(
            slot, combined.extractItem(slot, Integer.MAX_VALUE, true).copy());
    }
    attachedInventories = new LinkedHashSet<>();
    attachedInventories.add(reserve ? morerailangle$simulation : combined);
    try {
      // Real extraction from a detached snapshot reserves simulation stock across requests.
      return original.call(cannon, stack, simulate && !reserve);
    } finally {
      attachedInventories = saved;
    }
  }
}
