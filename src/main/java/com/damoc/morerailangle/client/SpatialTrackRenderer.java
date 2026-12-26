/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

import com.damoc.morerailangle.track.TrackBody;
import com.damoc.morerailangle.track.TrackLane;
import com.damoc.morerailangle.track.spatial.SpatialPlane;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlock;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlockEntity;
import com.damoc.morerailangle.track.spatial.SpatialTrackSmoothing;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackRenderer;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/**
 * Renders spatial track nodes using Create's stock track block models for orthogonal/45-degree
 * lanes and RationalTrackModel for rational primitive lanes, rotated onto the face normal.
 */
public class SpatialTrackRenderer extends SafeBlockEntityRenderer<SpatialTrackBlockEntity> {
  public SpatialTrackRenderer(BlockEntityRendererProvider.Context context) {}

  @Override
  protected void renderSafe(
      SpatialTrackBlockEntity anchor,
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
    Direction normal = anchor.getBlockState().getValue(SpatialTrackBlock.NORMAL);
    if (!SpatialTrackSmoothing.isCenterSmoothed(anchor)) {
      var blockRenderer = Minecraft.getInstance().getBlockRenderer();
      RationalTrackModel.Lighting lighting = null;
      for (var entry : anchor.lanes().entrySet()) {
        TrackLane lane = entry.getKey();
        TrackMaterial material = entry.getValue();
        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);
        poseStack.mulPose(SpatialPlane.rotation(normal));
        poseStack.translate(-0.5, -0.5, -0.5);
        if (lane.rational() == null) {
          blockRenderer.renderSingleBlock(
              material
                  .getBlock()
                  .defaultBlockState()
                  .setValue(TrackBlock.SHAPE, lane.stockShape())
                  .setValue(TrackBlock.HAS_BE, false),
              poseStack,
              bufferSource,
              packedLight,
              packedOverlay);
        } else {
          if (lighting == null) {
            lighting = new RationalTrackModel.Lighting();
          }
          for (var range : TrackBody.spatialRanges(level, anchor.getBlockPos(), normal, lane)) {
            RationalTrackModel.renderSpatialRange(
                normal,
                lane.rational(),
                range.material(),
                poseStack,
                bufferSource.getBuffer(TrackModelParts.renderType(range.material())),
                packedLight,
                255,
                level,
                anchor.getBlockPos(),
                range.start(),
                range.end(),
                lighting);
          }
        }
        poseStack.popPose();
      }
    }
    for (BezierConnection connection : anchor.getConnections().values()) {
      TrackRenderer.renderBezierTurn(
          level,
          connection,
          poseStack,
          bufferSource.getBuffer(TrackModelParts.renderType(connection.getMaterial())));
    }
  }

  @Override
  public boolean shouldRenderOffScreen(SpatialTrackBlockEntity blockEntity) {
    return !blockEntity.getConnections().isEmpty()
        || !blockEntity.straightLinks().isEmpty()
        || blockEntity.hasRationalLane();
  }

  @Override
  public int getViewDistance() {
    return 192;
  }
}
