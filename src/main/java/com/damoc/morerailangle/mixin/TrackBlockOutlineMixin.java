/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.RationalTrackBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.AllTags;
import com.simibubi.create.content.trains.track.TrackBlockOutline;
import dev.engine_room.flywheel.lib.transform.TransformStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replaces Create's hard-coded XO/ZO block highlight for rational technical endpoints. */
@Mixin(value = TrackBlockOutline.class, remap = false)
abstract class TrackBlockOutlineMixin {
  @Inject(method = "pickCurves", at = @At("HEAD"), cancellable = true, require = 1)
  private static void morerailangle$preferRationalEndpointBlock(CallbackInfo ci) {
    Minecraft minecraft = Minecraft.getInstance();
    if (minecraft.level != null
        && minecraft.player != null
        && AllTags.AllBlockTags.TRACKS.matches(minecraft.player.getMainHandItem())) {
      BlockHitResult picked = com.damoc.morerailangle.client.RationalTrackPicking.pick(minecraft);
      if (picked != null) {
        minecraft.hitResult = picked;
        TrackBlockOutline.result = null;
        ci.cancel();
        return;
      }
    }
  }

  @Inject(method = "drawCustomBlockSelection", at = @At("HEAD"), cancellable = true, require = 1)
  private static void morerailangle$drawRationalEndpointOutline(
      RenderHighlightEvent.Block event, CallbackInfo ci) {
    Minecraft minecraft = Minecraft.getInstance();
    if (minecraft.level == null || minecraft.player == null) {
      return;
    }
    BlockPos pos = event.getTarget().getBlockPos();
    BlockState state = minecraft.level.getBlockState(pos);
    if (!(state.getBlock() instanceof RationalTrackBlock)) {
      return;
    }

    Vec3 camera = event.getCamera().getPosition();
    PoseStack poseStack = event.getPoseStack();
    VertexConsumer buffer = event.getMultiBufferSource().getBuffer(RenderType.lines());
    poseStack.pushPose();
    poseStack.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
    var vector =
        ((RationalTrackBlock) state.getBlock())
            .getNearestTrackAxis(minecraft.level, pos, state, minecraft.player.getLookAngle())
            .getFirst();
    TransformStack.of(poseStack)
        .rotateCentered((float) Math.atan2(vector.x, vector.z), Direction.Axis.Y);
    // Stock TrackBlockOutline uses TRUE (white) for a connectable block endpoint and FALSE (red)
    // only for an invalid start such as a Bezier curve.  Rational endpoints are valid starts.
    Boolean trackColor =
        AllTags.AllBlockTags.TRACKS.matches(minecraft.player.getMainHandItem())
            ? Boolean.TRUE
            : null;
    for (var range :
        com.damoc.morerailangle.track.TrackBody.outlineRanges(
            minecraft.level, pos, com.damoc.morerailangle.track.TrackLane.from(vector))) {
      var style = range.style();
      TrackBlockOutline.renderShape(
          net.minecraft.world.phys.shapes.Shapes.box(
              0.5 - style.halfWidth(),
              0,
              0.5 + range.start(),
              0.5 + style.halfWidth(),
              style.height(),
              0.5 + range.end()),
          poseStack,
          buffer,
          trackColor);
    }
    poseStack.popPose();

    event.setCanceled(true);
    ci.cancel();
  }
}
