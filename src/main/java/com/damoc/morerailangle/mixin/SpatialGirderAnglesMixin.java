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
 * Replaces Euler girder beam and cap angles with gimbal-lock-free quaternions for spatial Bezier
 * connections. Shared by both Flywheel instancing and fallback TrackRenderer.
 */
@Mixin(
    targets = "com.simibubi.create.content.trains.track.BezierConnection$GirderAngles",
    remap = false)
abstract class SpatialGirderAnglesMixin {
  @Shadow @Final public Couple<PoseStack.Pose>[] beams;
  @Shadow @Final public Couple<Couple<PoseStack.Pose>>[] beamCaps;
  @Shadow @Final public BlockPos[] lightPosition;

  @Inject(method = "<init>", at = @At("RETURN"), require = 1)
  private void morerailangle$bakeQuaternionGirders(BezierConnection bc, CallbackInfo ci) {
    if (!SpatialCurves.isSpatial(bc)) {
      return;
    }
    int segments = bc.getSegmentCount();
    double railOffset = TrackStyle.of(bc.getMaterial()).railOffset();
    double girderOffset = railOffset + (1.0 - TrackStyle.STANDARD_RAIL_OFFSET);
    Couple<Couple<Vec3>> prev = null;
    Vec3 prevNormal = null;
    for (BezierConnection.Segment segment : bc) {
      int i = segment.index;
      boolean end = i == 0 || i == segments;
      Vec3 rail1 = segment.position.add(segment.normal.scale(railOffset));
      Vec3 rail2 = segment.position.subtract(segment.normal.scale(railOffset));
      Vec3 upNormal = segment.derivative.normalize().cross(segment.normal);
      Vec3 topOffset = upNormal.scale(-0.5);
      Vec3 bottomOffset = upNormal.scale(-0.625);
      Vec3 top1 = segment.position.add(segment.normal.scale(girderOffset)).add(topOffset);
      Vec3 top2 = segment.position.subtract(segment.normal.scale(girderOffset)).add(topOffset);
      Vec3 bottom1 = top1.add(bottomOffset);
      Vec3 bottom2 = top2.add(bottomOffset);
      lightPosition[i] = BlockPos.containing(rail1.add(rail2).scale(0.5));
      Couple<Couple<Vec3>> current =
          Couple.create(Couple.create(top1, top2), Couple.create(bottom1, bottom2));
      if (prev == null) {
        prev = current;
        prevNormal = segment.faceNormal;
        continue;
      }

      Vec3 midNormal = prevNormal.add(segment.faceNormal);
      midNormal = midNormal.lengthSqr() < 1e-12 ? segment.faceNormal : midNormal.normalize();
      float scale = end ? 2.3f : 2.2f;
      float yShift = 0.125f + (i % 2 == 0 ? 1 : -1) / 2048.0f - (1.0f / 1024.0f);
      Couple<PoseStack.Pose> beamPair = Couple.create(null, null);
      Couple<Couple<PoseStack.Pose>> capPairs =
          Couple.create(Couple.create(null, null), Couple.create(null, null));

      for (boolean first : Iterate.trueAndFalse) {
        Vec3 beamPos = current.getFirst().get(first).add(current.getSecond().get(first)).scale(0.5);
        Vec3 prevBeamPos = prev.getFirst().get(first).add(prev.getSecond().get(first)).scale(0.5);
        Vec3 beamDiff = beamPos.subtract(prevBeamPos);
        PoseStack beamPose = new PoseStack();
        beamPose.translate(prevBeamPos.x, prevBeamPos.y, prevBeamPos.z);
        beamPose.mulPose(SpatialFrame.modelRotation(beamDiff, midNormal));
        beamPose.translate(0.0f, yShift, -0.03125f);
        beamPose.scale(1.0f, 1.0f, (float) beamDiff.length() * scale);
        beamPair.set(first, beamPose.last());

        for (boolean top : Iterate.trueAndFalse) {
          Vec3 capPos = current.get(top).get(first);
          Vec3 prevCapPos = prev.get(top).get(first);
          Vec3 capDiff = capPos.subtract(prevCapPos);
          PoseStack capPose = new PoseStack();
          capPose.translate(prevCapPos.x, prevCapPos.y, prevCapPos.z);
          capPose.mulPose(SpatialFrame.modelRotation(capDiff, midNormal));
          capPose.translate(0.0f, yShift, -0.03125f);
          capPose.scale(1.0f, 1.0f, (float) capDiff.length() * scale);
          capPairs.get(top).set(first, capPose.last());
        }
      }
      beams[i] = beamPair;
      beamCaps[i] = capPairs;
      prev = current;
      prevNormal = segment.faceNormal;
    }
  }
}
