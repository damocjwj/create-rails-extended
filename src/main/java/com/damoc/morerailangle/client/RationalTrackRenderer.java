/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

import com.damoc.morerailangle.track.RationalAxis;
import com.damoc.morerailangle.track.RationalTrackBlockEntity;
import com.damoc.morerailangle.track.RationalTrackGeometry;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackRenderer;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Renders curves originating at, and the material-aware model of, a technical endpoint. */
public class RationalTrackRenderer extends SafeBlockEntityRenderer<RationalTrackBlockEntity> {
  public RationalTrackRenderer(BlockEntityRendererProvider.Context context) {}

  @Override
  protected void renderSafe(
      RationalTrackBlockEntity anchor,
      float partialTicks,
      PoseStack poseStack,
      MultiBufferSource bufferSource,
      int packedLight,
      int packedOverlay) {
    Level level = anchor.getLevel();
    if (level == null) {
      return;
    }
    if (level instanceof ClientLevel && !anchor.hasRestoredTrackData()) {
      return;
    }

    if (!com.damoc.morerailangle.track.spatial.SpatialTrackSmoothing.isCenterSmoothed(anchor)) {
      var lighting = new RationalTrackModel.Lighting();
      anchor
          .lanes()
          .forEach(
              (lane, material) -> {
                if (lane.rational() != null)
                  RationalTrackModel.renderRange(
                      lane.rational(),
                      material,
                      poseStack,
                      bufferSource.getBuffer(renderType(material)),
                      packedLight,
                      255,
                      level,
                      anchor.getBlockPos(),
                      -RationalTrackGeometry.CORE_HALF_LENGTH,
                      RationalTrackGeometry.CORE_HALF_LENGTH,
                      lighting);
                else
                  Minecraft.getInstance()
                      .getBlockRenderer()
                      .renderSingleBlock(
                          material
                              .getBlock()
                              .defaultBlockState()
                              .setValue(TrackBlock.SHAPE, lane.stockShape()),
                          poseStack,
                          bufferSource,
                          packedLight,
                          packedOverlay);
              });
      anchor
          .straightLinks()
          .forEach(
              (peer, material) -> {
                var axis =
                    RationalAxis.fromDirection(
                        Vec3.atLowerCornerOf(peer.subtract(anchor.getBlockPos())));
                if (axis == null) return;
                boolean positive =
                    Vec3.atLowerCornerOf(peer.subtract(anchor.getBlockPos())).dot(axis.vector())
                        > 0;
                RationalTrackModel.renderRange(
                    axis,
                    material,
                    poseStack,
                    bufferSource.getBuffer(renderType(material)),
                    packedLight,
                    255,
                    level,
                    anchor.getBlockPos(),
                    positive ? RationalTrackGeometry.CORE_HALF_LENGTH : -axis.length() / 2,
                    positive ? axis.length() / 2 : -RationalTrackGeometry.CORE_HALF_LENGTH,
                    lighting);
              });
    }
    // No Flywheel visual is registered for this technical BE.  This guarantees that its endpoint
    // model is not suppressed while Create's ordinary TrackVisual still handles ordinary anchors.
    anchor
        .getConnections()
        .values()
        .forEach(
            connection ->
                TrackRenderer.renderBezierTurn(
                    level,
                    connection,
                    poseStack,
                    bufferSource.getBuffer(renderType(connection.getMaterial()))));
  }

  private static RenderType renderType(TrackMaterial material) {
    return TrackModelParts.renderType(material);
  }

  @Override
  public boolean shouldRenderOffScreen(RationalTrackBlockEntity blockEntity) {
    return !blockEntity.getConnections().isEmpty();
  }

  @Override
  public int getViewDistance() {
    return 192;
  }
}
