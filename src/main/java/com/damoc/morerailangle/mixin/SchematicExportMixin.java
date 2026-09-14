/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.schematic.TrackSchematicData;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.schematics.SchematicExport;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SchematicExport.class, remap = false)
abstract class SchematicExportMixin {
  @ModifyExpressionValue(
      method = "saveSchematic",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate;save(Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/nbt/CompoundTag;"),
      require = 1,
      allow = 1)
  private static CompoundTag clean(
      CompoundTag copy,
      @Local(argsOnly = true) Level level,
      @Local(argsOnly = true, ordinal = 0) BlockPos first,
      @Local(argsOnly = true, ordinal = 1) BlockPos second) {
    var origin =
        new BlockPos(
            Math.min(first.getX(), second.getX()),
            Math.min(first.getY(), second.getY()),
            Math.min(first.getZ(), second.getZ()));
    return TrackSchematicData.sanitizeExport(copy, level, origin);
  }
}
