/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.spatial;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.trains.track.*;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Quaternionf;

@EventBusSubscriber(modid = "morerailangle_development", value = Dist.CLIENT)
public final class SpatialTrackRenderer extends SafeBlockEntityRenderer<SpatialTrackEntity> {
  public SpatialTrackRenderer(BlockEntityRendererProvider.Context context) {}

  @SubscribeEvent
  public static void register(EntityRenderersEvent.RegisterRenderers event) {
    event.registerBlockEntityRenderer(SpatialTrackContent.ENTITY.get(), SpatialTrackRenderer::new);
  }

  @Override
  protected void renderSafe(
      SpatialTrackEntity be,
      float partial,
      PoseStack pose,
      MultiBufferSource buffers,
      int light,
      int overlay) {
    var state = be.getBlockState();
    var frame =
        SpatialFrame.of(
            be.center().subtract(Vec3.atLowerCornerOf(be.getBlockPos())),
            SpatialTrackBlock.tangent(state),
            SpatialTrackBlock.normal(state));
    pose.pushPose();
    var origin = frame.origin();
    pose.translate(origin.x, origin.y, origin.z);
    pose.mulPose(new Quaternionf(frame.rotation()));
    pose.translate(-.5, 0, -.5);
    Minecraft.getInstance()
        .getBlockRenderer()
        .renderSingleBlock(
            AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, TrackShape.XO),
            pose,
            buffers,
            light,
            overlay);
    pose.popPose();
    for (var curve : be.getConnections().values())
      TrackRenderer.renderBezierTurn(
          be.getLevel(), curve, pose, buffers.getBuffer(RenderType.cutoutMipped()));
  }

  @Override
  public boolean shouldRenderOffScreen(SpatialTrackEntity be) {
    return true;
  }

  @Override
  public int getViewDistance() {
    return 256;
  }
}
