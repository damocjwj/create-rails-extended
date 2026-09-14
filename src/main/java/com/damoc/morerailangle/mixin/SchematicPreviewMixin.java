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
import com.simibubi.create.content.schematics.client.SchematicHandler;
import net.createmod.catnip.levelWrappers.SchematicLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SchematicHandler.class, remap = false)
abstract class SchematicPreviewMixin {
  @Inject(method = "fixControllerBlockEntities", at = @At("RETURN"), require = 1)
  private void sanitize(SchematicLevel level, CallbackInfo ci) {
    TrackSchematicData.sanitize(level);
  }
}
