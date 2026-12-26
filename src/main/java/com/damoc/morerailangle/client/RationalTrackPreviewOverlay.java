/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

import com.damoc.morerailangle.mixin.PlacementInfoAccessor;
import java.util.ArrayList;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Read-only projection of this tick's main preview; Create keeps all status/cost messages. */
public final class RationalTrackPreviewOverlay implements LayeredDraw.Layer {
  public static final RationalTrackPreviewOverlay INSTANCE = new RationalTrackPreviewOverlay();

  private RationalTrackPreviewOverlay() {}

  @Override
  public void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
    var snapshot = RationalTrackPreview.snapshot();
    if (snapshot == null) return;
    var mc = Minecraft.getInstance();
    var angle = snapshot.direction();
    boolean invalid =
        snapshot.placement() != null
            && !((PlacementInfoAccessor) (Object) snapshot.placement()).morerailangle$isValid();
    Component first;
    Component second;
    if (snapshot.state().getBlock()
        instanceof com.damoc.morerailangle.track.spatial.SpatialTrackBlock) {
      var normal =
          snapshot.state().getValue(com.damoc.morerailangle.track.spatial.SpatialTrackBlock.NORMAL);
      var local =
          com.damoc.morerailangle.track.spatial.SpatialPlane.toLocalVector(normal, snapshot.axis());
      TrackAngleDisplay localDisplay = TrackAngleDisplay.of(local);
      Component face =
          Component.translatable("message.morerailangle.face." + normal.getSerializedName());
      first =
          Component.translatable("message.morerailangle.plane_angle", face)
              .withStyle(ChatFormatting.GRAY)
              .append(
                  Component.literal(" " + localDisplay.angle())
                      .withStyle(invalid ? ChatFormatting.RED : ChatFormatting.WHITE));
      net.minecraft.core.Vec3i step3d =
          com.damoc.morerailangle.track.spatial.SpatialPlane.toWorldStep(
              normal, localDisplay.x(), localDisplay.z());
      String stepText =
          String.format(
              java.util.Locale.ROOT,
              "ΔX:ΔY:ΔZ = %+d:%+d:%+d · ",
              step3d.getX(),
              step3d.getY(),
              step3d.getZ());
      second =
          Component.literal(stepText)
              .withStyle(ChatFormatting.GRAY)
              .append(
                  Component.translatable("message.morerailangle.mode." + snapshot.selectionMode()));
    } else {
      first =
          Component.translatable("message.morerailangle.horizontal_angle")
              .withStyle(ChatFormatting.GRAY)
              .append(
                  Component.literal(" " + angle.angle())
                      .withStyle(invalid ? ChatFormatting.RED : ChatFormatting.WHITE));
      second =
          Component.literal(angle.ratio() + " · ")
              .withStyle(ChatFormatting.GRAY)
              .append(
                  Component.translatable("message.morerailangle.mode." + snapshot.selectionMode()));
    }
    int maxWidth = PreviewHudLayout.textWidth(graphics.guiWidth());
    var lines = new ArrayList<FormattedCharSequence>();
    lines.addAll(mc.font.split(first, maxWidth));
    lines.addAll(mc.font.split(second, maxWidth));
    int lineHeight = mc.font.lineHeight + 2;
    int width = lines.stream().mapToInt(mc.font::width).max().orElse(0);
    var box =
        PreviewHudLayout.fit(
            graphics.guiWidth(), graphics.guiHeight(), width, lines.size() * lineHeight - 2);
    graphics.enableScissor(box.x(), box.y(), box.x() + box.width(), box.y() + box.height());
    graphics.fill(box.x(), box.y(), box.x() + box.width(), box.y() + box.height(), 0xA0101010);
    int y = box.y() + PreviewHudLayout.PADDING;
    for (var line : lines) {
      graphics.drawString(
          mc.font, line, box.x() + (box.width() - mc.font.width(line)) / 2, y, 0xFFFFFF, false);
      y += lineHeight;
    }
    graphics.disableScissor();
  }
}
