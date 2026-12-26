/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

import com.damoc.morerailangle.MoreRailAngle;
import com.damoc.morerailangle.registry.MRAContent;
import com.simibubi.create.content.trains.track.TrackBlock;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(
    modid = MoreRailAngle.MOD_ID,
    bus = EventBusSubscriber.Bus.MOD,
    value = Dist.CLIENT)
public final class MoreRailAngleClient {
  private MoreRailAngleClient() {}

  @SubscribeEvent
  public static void registerBlockExtensions(RegisterClientExtensionsEvent event) {
    // Reuse Create's reduced destroy particles and connected-track breaking overlay.
    var props = new TrackBlock.RenderProperties();
    event.registerBlock(props, MRAContent.RATIONAL_TRACK_ANCHOR.get());
    event.registerBlock(props, MRAContent.SPATIAL_TRACK_ANCHOR.get());
  }

  @SubscribeEvent
  public static void registerKeys(
      net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event) {
    event.register(PreciseAngleControl.KEY);
  }

  @SubscribeEvent
  public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
    event.registerBlockEntityRenderer(
        MRAContent.RATIONAL_TRACK_ANCHOR_BE.get(), RationalTrackRenderer::new);
    event.registerBlockEntityRenderer(
        MRAContent.SPATIAL_TRACK_ANCHOR_BE.get(), SpatialTrackRenderer::new);
  }

  @SubscribeEvent
  public static void registerGuiLayers(RegisterGuiLayersEvent event) {
    event.registerAbove(
        VanillaGuiLayers.HOTBAR,
        ResourceLocation.fromNamespaceAndPath(MoreRailAngle.MOD_ID, "rational_track_preview"),
        RationalTrackPreviewOverlay.INSTANCE);
  }

  @SubscribeEvent
  public static void registerModels(
      net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional event) {
    RationalTrackModel.registerModels(event);
  }

  @SubscribeEvent
  public static void modelReload(
      net.neoforged.neoforge.client.event.ModelEvent.BakingCompleted event) {
    RationalTrackModel.clear();
  }
}
