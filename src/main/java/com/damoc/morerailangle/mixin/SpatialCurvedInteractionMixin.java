/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.simibubi.create.AllItems;
import com.simibubi.create.AllTags;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.CurvedTrackInteraction;
import com.simibubi.create.content.trains.track.TrackBlockOutline;
import com.simibubi.create.content.trains.track.TrackTargetingBlockItem;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.InputEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prevents addon casing handlers from consuming slabs on 3D spatial Bezier curves while preserving
 * Create's native track, targeting-item, and sneak-wrench interactions.
 */
@Mixin(value = CurvedTrackInteraction.class, priority = 900, remap = false)
abstract class SpatialCurvedInteractionMixin {
  @Inject(method = "onClickInput", at = @At("HEAD"), cancellable = true, require = 1)
  private static void morerailangle$blockSpatialCurveCasings(
      InputEvent.InteractionKeyMappingTriggered event, CallbackInfoReturnable<Boolean> cir) {
    if (!event.isUseItem() || TrackBlockOutline.result == null) {
      return;
    }
    BezierConnection bc =
        TrackBlockOutline.result
            .blockEntity()
            .getConnections()
            .get(TrackBlockOutline.result.loc().curveTarget());
    if (!SpatialCurves.isSpatial(bc)) {
      return;
    }
    Minecraft mc = Minecraft.getInstance();
    if (mc.player == null) {
      return;
    }
    ItemStack held = mc.player.getMainHandItem();
    boolean allowed =
        AllTags.AllBlockTags.TRACKS.matches(held)
            || held.getItem() instanceof TrackTargetingBlockItem
            || (AllItems.WRENCH.isIn(held) && mc.player.isShiftKeyDown());
    if (!allowed) {
      cir.setReturnValue(false);
    }
  }
}
