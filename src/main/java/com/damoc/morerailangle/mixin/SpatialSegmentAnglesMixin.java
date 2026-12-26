/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.TrackStyle;
import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.damoc.morerailangle.track.spatial.SpatialFrame;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.trains.track.BezierConnection;
import net.createmod.catnip.data.Couple;
import net.createmod.catnip.data.Iterate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces Euler tie/rail angles with gimbal-lock-free quaternions for spatial Bezier segments.
 * Shared by both Flywheel instancing and fallback TrackRenderer.
 */
@Mixin(
    targets = "com.simibubi.create.content.trains.track.BezierConnection$SegmentAngles",
    remap = false)
abstract class SpatialSegmentAnglesMixin {
  @Shadow @Final public PoseStack.Pose[] tieTransform;
  @Shadow @Final public Couple<PoseStack.Pose>[] railTransforms;
  @Shadow @Final public BlockPos[] lightPosition;

  @Inject(method = "<init>", at = @At("RETURN"), require = 1)
  private void morerailangle$bakeQuaternionSegments(BezierConnection bc, CallbackInfo ci) {
    if (!SpatialCurves.isSpatial(bc)) {
      return;
    }
    int segments = bc.getSegmentCount();
    double railOffset = TrackStyle.of(bc.getMaterial()).railOffset();
    Couple<Vec3> prev = null;
    Vec3 prevNormal = null;
    for (BezierConnection.Segment segment : bc) {
      int i = segment.index;
      boolean end = i == 0 || i == segments;
      Vec3 lateral = segment.normal.scale(railOffset);
      Couple<Vec3> current =
          Couple.create(segment.position.add(lateral), segment.position.subtract(lateral));
      Vec3 center = current.getFirst().add(current.getSecond()).scale(0.5);
      if (prev == null) {
        prev = current;
        prevNormal = segment.faceNormal;
        continue;
      }
      Vec3 midNormal = prevNormal.add(segment.faceNormal);
      midNormal = midNormal.lengthSqr() < 1e-12 ? segment.faceNormal : midNormal.normalize();
      Vec3 prevCenter = prev.getFirst().add(prev.getSecond()).scale(0.5);
      Vec3 diff = center.subtract(prevCenter);
      lightPosition[i] = BlockPos.containing(center);

      PoseStack tiePose = new PoseStack();
      tiePose.translate(prevCenter.x, prevCenter.y, prevCenter.z);
      tiePose.mulPose(SpatialFrame.modelRotation(diff, midNormal));
      tiePose.translate(-0.5f, -0.12890625f, 0.0f);
      tieTransform[i] = tiePose.last();

      float scale = end ? 2.2f : 2.1f;
      Couple<PoseStack.Pose> rails = Couple.create(null, null);
      for (boolean first : Iterate.trueAndFalse) {
        Vec3 railPos = current.get(first);
        Vec3 prevRailPos = prev.get(first);
        Vec3 railDiff = railPos.subtract(prevRailPos);
        PoseStack railPose = new PoseStack();
        railPose.translate(prevRailPos.x, prevRailPos.y, prevRailPos.z);
        railPose.mulPose(SpatialFrame.modelRotation(railDiff, midNormal));
        railPose.translate(0.0f, -0.12890625f, -0.03125f);
        railPose.scale(1.0f, 1.0f, (float) railDiff.length() * scale);
        rails.set(first, railPose.last());
      }
      railTransforms[i] = rails;
      prev = current;
      prevNormal = segment.faceNormal;
    }
  }
}
