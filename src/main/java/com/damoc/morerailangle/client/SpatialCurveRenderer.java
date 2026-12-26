/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

import com.damoc.morerailangle.track.TrackStyle;
import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.damoc.morerailangle.track.spatial.SpatialFrame;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.foundation.render.SpecialModels;
import dev.engine_room.flywheel.api.instance.Instancer;
import dev.engine_room.flywheel.api.instance.InstancerProvider;
import dev.engine_room.flywheel.lib.instance.InstanceTypes;
import dev.engine_room.flywheel.lib.instance.TransformedInstance;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import dev.engine_room.flywheel.lib.transform.TransformStack;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Render-only twist-adaptive sub-segmentation and helical strand baking for 3D spatial Bezier
 * connections. Logical segment counts, costs, physics, and collision shapes remain unchanged.
 */
public final class SpatialCurveRenderer {
  public static final double RAIL_OFFSET_Y = 3.0 / 16.0;
  private static final double MAX_SUBSEGMENT_ROLL_RAD = Math.toRadians(1.5);
  private static final double MAX_SUBSEGMENT_BEND_RAD = Math.toRadians(4.5);
  private static final float BASE_RAIL_Y = -0.12890625f;
  private static final float BASE_GIRDER_Y = 0.125f;
  private static final double RAIL_SECTION_RADIUS = 0.22;
  private static final double GIRDER_SECTION_RADIUS = 0.28;
  private static final double MONORAIL_MIDDLE_RADIUS = 0.34;
  private static final double MONORAIL_CAP_RADIUS = 0.27;
  private static final double DEFAULT_END_TUCK = 0.01875;
  private static final double GIRDER_END_TUCK = 0.04375;

  private record Stamp(
      Vec3 s1,
      Vec3 s2,
      Vec3 a1,
      Vec3 a2,
      Vec3 n1,
      Vec3 n2,
      BlockPos beOrigin,
      double handleLength,
      int segments,
      boolean hasGirder,
      ResourceLocation materialId,
      double twistRate1,
      double twistRate2) {
    static Stamp of(BezierConnection bc) {
      return new Stamp(
          bc.starts.getFirst(),
          bc.starts.getSecond(),
          bc.axes.getFirst(),
          bc.axes.getSecond(),
          bc.normals.getFirst(),
          bc.normals.getSecond(),
          bc.bePositions.getFirst(),
          bc.getHandleLength(),
          bc.getSegmentCount(),
          bc.hasGirder,
          bc.getMaterial().id,
          SpatialCurves.twistRateFirst(bc),
          SpatialCurves.twistRateSecond(bc));
    }
  }

  private record Strand(PartialModel model, PoseStack.Pose[] poses, BlockPos[] lightPositions) {}

  private record BakedCurve(Stamp stamp, List<Strand> strands) {}

  private static final Map<BezierConnection, BakedCurve> CACHE =
      Collections.synchronizedMap(new WeakHashMap<>());

  private SpatialCurveRenderer() {}

  public static double bendStepRadians(Vec3 t0, Vec3 t1) {
    Vec3 a = t0.normalize();
    Vec3 b = t1.normalize();
    return Math.acos(Math.clamp(a.dot(b), -1.0, 1.0));
  }

  public static double rollStepRadians(Vec3 t0, Vec3 n0, Vec3 t1, Vec3 n1) {
    Vec3 a = t0.normalize();
    Vec3 b = t1.normalize();
    Vec3 na = projectOrthogonal(n0, a);
    Vec3 nb = projectOrthogonal(n1, b);
    double dot = a.dot(b);
    Vec3 transported;
    if (1.0 + dot > 1e-12) {
      Vec3 sum = a.add(b);
      transported = projectOrthogonal(na.subtract(sum.scale(na.dot(b) / (1.0 + dot))), b);
    } else {
      transported = projectOrthogonal(na, b);
    }
    return Math.acos(Math.clamp(transported.dot(nb), -1.0, 1.0));
  }

  public static int computeSubdivisions(
      double maxSegmentRollRad, double maxSegmentBendRad, TrackStyle style) {
    double lever =
        style.monorail()
            ? 1.15
            : Math.max(1.0, style.railOffset() / TrackStyle.STANDARD_RAIL_OFFSET);
    int maxSubs = style.phantom() ? 4 : 10;
    int rollSubs = (int) Math.ceil((maxSegmentRollRad * lever) / MAX_SUBSEGMENT_ROLL_RAD);
    int bendSubs = (int) Math.ceil(maxSegmentBendRad / MAX_SUBSEGMENT_BEND_RAD);
    return Math.clamp(Math.max(1, Math.max(rollSubs, bendSubs)), 1, maxSubs);
  }

  public static int subdivisionsPerSegment(BezierConnection bc) {
    int segments = bc.getSegmentCount();
    if (segments <= 0) {
      return 1;
    }
    double maxRoll = 0.0;
    double maxBend = 0.0;
    Vec3 prevT = null;
    Vec3 prevN = null;
    for (int i = 0; i <= segments; i++) {
      double t = bc.getSegmentT(i);
      Vec3 currT = SpatialCurves.tangent(bc, t);
      Vec3 currN = SpatialCurves.normal(bc, t);
      if (prevT != null) {
        maxRoll = Math.max(maxRoll, rollStepRadians(prevT, prevN, currT, currN));
        maxBend = Math.max(maxBend, bendStepRadians(prevT, currT));
      }
      prevT = currT;
      prevN = currN;
    }
    return computeSubdivisions(maxRoll, maxBend, TrackStyle.of(bc.getMaterial()));
  }

  public static boolean handles(BezierConnection bc) {
    if (bc == null || !bc.isPrimary() || !SpatialCurves.isSpatial(bc)) {
      return false;
    }
    TrackStyle style = TrackStyle.of(bc.getMaterial());
    if (style.monorail()) {
      return !TrackModelParts.monorail().isEmpty();
    }
    return subdivisionsPerSegment(bc) > 1;
  }

  public static PoseStack.Pose[] bakeStrandPoses(
      Vec3[] points,
      Vec3[] faceNormals,
      float baseLocalY,
      boolean girderJitter,
      double sectionRadius,
      double endTuck,
      boolean phantom) {
    int count = points.length - 1;
    if (count <= 0) {
      return new PoseStack.Pose[0];
    }
    double[] lengths = new double[count];
    Quaternionf[] rots = new Quaternionf[count];
    for (int i = 0; i < count; i++) {
      Vec3 diff = points[i + 1].subtract(points[i]);
      double len = diff.length();
      lengths[i] = len;
      Vec3 midNormal = faceNormals[i].add(faceNormals[i + 1]);
      midNormal = midNormal.lengthSqr() < 1e-12 ? faceNormals[i + 1] : midNormal.normalize();
      if (len < 1e-9) {
        rots[i] = i > 0 ? new Quaternionf(rots[i - 1]) : new Quaternionf();
      } else {
        rots[i] = SpatialFrame.modelRotation(diff, midNormal);
      }
    }

    double[] margins = new double[count + 1];
    margins[0] = Math.min(0.03125, 0.45 * lengths[0]);
    margins[count] = Math.min(endTuck, 0.45 * lengths[count - 1]);
    for (int j = 1; j < count; j++) {
      double dot = Math.clamp(Math.abs(rots[j - 1].dot(rots[j])), 0.0, 1.0);
      double angle = 2.0 * Math.acos(dot);
      double raw =
          (phantom ? 0.6 * sectionRadius : sectionRadius) * Math.tan(0.5 * angle)
              + (phantom ? 0.0 : 0.0005);
      margins[j] = Math.min(0.25 * Math.min(lengths[j - 1], lengths[j]), raw);
    }

    PoseStack.Pose[] poses = new PoseStack.Pose[count];
    for (int i = 0; i < count; i++) {
      double startMargin = margins[i];
      double endMargin = margins[i + 1];
      float xyScale = phantom ? 1.0f : (1.0f + (((i & 1) == 0 ? 1.0f : -1.0f) / 2048.0f));
      float yShift = baseLocalY;
      if (girderJitter) {
        yShift += ((i & 1) == 0 ? 1.0f : -1.0f) / 2048.0f - (1.0f / 1024.0f);
      }
      PoseStack ps = new PoseStack();
      ps.translate(points[i].x, points[i].y, points[i].z);
      ps.mulPose(rots[i]);
      ps.translate(0.0f, yShift, (float) -startMargin);
      ps.scale(xyScale, xyScale, (float) (2.0 * (lengths[i] + startMargin + endMargin)));
      poses[i] = ps.last().copy();
    }
    return poses;
  }

  public static void renderBezierTurn(
      Level level, BezierConnection bc, PoseStack ms, VertexConsumer vb) {
    BakedCurve baked = baked(bc);
    BlockState air = Blocks.AIR.defaultBlockState();
    for (Strand strand : baked.strands()) {
      BlockPos lastLightPos = null;
      int lastLight = 0;
      PartialModel model = strand.model();
      PoseStack.Pose[] poses = strand.poses();
      BlockPos[] lights = strand.lightPositions();
      for (int i = 0; i < poses.length; i++) {
        BlockPos lightPos = lights[i];
        if (!lightPos.equals(lastLightPos)) {
          lastLightPos = lightPos;
          lastLight = LevelRenderer.getLightColor(level, lightPos);
        }
        CachedBuffers.partial(model, air)
            .mulPose(poses[i].pose())
            .mulNormal(poses[i].normal())
            .light(lastLight)
            .renderInto(ms, vb);
      }
    }
  }

  public static void createFlywheelInstances(
      InstancerProvider provider,
      BlockPos visualPos,
      BezierConnection bc,
      List<TransformedInstance> out) {
    BakedCurve baked = baked(bc);
    PoseStack base = new PoseStack();
    TransformStack.of(base).translate(visualPos);
    for (Strand strand : baked.strands()) {
      Instancer<TransformedInstance> instancer =
          provider.instancer(InstanceTypes.TRANSFORMED, SpecialModels.flatChunk(strand.model()));
      for (PoseStack.Pose pose : strand.poses()) {
        TransformedInstance inst = instancer.createInstance();
        inst.setTransform(base).mul(pose).setChanged();
        out.add(inst);
      }
    }
  }

  private static BakedCurve baked(BezierConnection bc) {
    Stamp stamp = Stamp.of(bc);
    synchronized (CACHE) {
      BakedCurve cached = CACHE.get(bc);
      if (cached != null && cached.stamp().equals(stamp)) {
        return cached;
      }
      BakedCurve fresh = bake(bc, stamp);
      CACHE.put(bc, fresh);
      return fresh;
    }
  }

  private static BakedCurve bake(BezierConnection bc, Stamp stamp) {
    int segments = stamp.segments();
    if (segments <= 0) {
      return new BakedCurve(stamp, List.of());
    }
    TrackMaterial material = bc.getMaterial();
    TrackStyle style = TrackStyle.of(material);
    BlockPos beOriginPos = stamp.beOrigin();
    Vec3 beOrigin = Vec3.atLowerCornerOf(beOriginPos);

    double[] logicalT = new double[segments + 1];
    Vec3[] logicalTangents = new Vec3[segments + 1];
    Vec3[] logicalNormals = new Vec3[segments + 1];
    double maxRoll = 0.0;
    double maxBend = 0.0;
    for (int i = 0; i <= segments; i++) {
      double t = bc.getSegmentT(i);
      logicalT[i] = t;
      logicalTangents[i] = SpatialCurves.tangent(bc, t);
      logicalNormals[i] = SpatialCurves.normal(bc, t);
      if (i > 0) {
        maxRoll =
            Math.max(
                maxRoll,
                rollStepRadians(
                    logicalTangents[i - 1],
                    logicalNormals[i - 1],
                    logicalTangents[i],
                    logicalNormals[i]));
        maxBend = Math.max(maxBend, bendStepRadians(logicalTangents[i - 1], logicalTangents[i]));
      }
    }

    int k = computeSubdivisions(maxRoll, maxBend, style);
    int totalSub = segments * k;
    Vec3[] relCenter = new Vec3[totalSub + 1];
    Vec3[] tangents = new Vec3[totalSub + 1];
    Vec3[] normals = new Vec3[totalSub + 1];
    for (int i = 0; i < segments; i++) {
      double t0 = logicalT[i];
      double t1 = logicalT[i + 1];
      for (int s = 0; s < k; s++) {
        int idx = i * k + s;
        double u = t0 + (s / (double) k) * (t1 - t0);
        relCenter[idx] = SpatialCurves.position(bc, u).subtract(beOrigin);
        tangents[idx] = SpatialCurves.tangent(bc, u);
        normals[idx] = SpatialCurves.normal(bc, u);
      }
    }
    double tEnd = logicalT[segments];
    relCenter[totalSub] = SpatialCurves.position(bc, tEnd).subtract(beOrigin);
    tangents[totalSub] = logicalTangents[segments];
    normals[totalSub] = logicalNormals[segments];

    boolean phantom = style.phantom();
    List<Strand> strands = new ArrayList<>();
    if (style.monorail()) {
      for (TrackModelParts.BeamPart part : TrackModelParts.monorail()) {
        Vec3[] partPoints = new Vec3[totalSub + 1];
        for (int i = 0; i <= totalSub; i++) {
          partPoints[i] = relCenter[i].add(normals[i].scale(part.centerHeight()));
        }
        double radius =
            part.centerHeight() > 0.4 && part.centerHeight() < 0.6
                ? MONORAIL_MIDDLE_RADIUS
                : MONORAIL_CAP_RADIUS;
        PoseStack.Pose[] poses =
            bakeStrandPoses(partPoints, normals, 0.0f, false, radius, DEFAULT_END_TUCK, phantom);
        strands.add(new Strand(part.model(), poses, lightPositions(partPoints, beOriginPos)));
      }
      return new BakedCurve(stamp, List.copyOf(strands));
    }

    double railOffset = style.railOffset();
    Vec3[] railBase = new Vec3[totalSub + 1];
    Vec3[] sideVecs = new Vec3[totalSub + 1];
    Vec3[] leftPoints = new Vec3[totalSub + 1];
    Vec3[] rightPoints = new Vec3[totalSub + 1];
    for (int i = 0; i <= totalSub; i++) {
      Vec3 base = relCenter[i].add(normals[i].scale(RAIL_OFFSET_Y));
      Vec3 side = normals[i].cross(tangents[i]).normalize();
      railBase[i] = base;
      sideVecs[i] = side;
      leftPoints[i] = base.add(side.scale(railOffset));
      rightPoints[i] = base.subtract(side.scale(railOffset));
    }

    TrackMaterial.TrackModelHolder models = material.getModelHolder();
    PoseStack.Pose[] tiePoses = new PoseStack.Pose[segments];
    BlockPos[] tieLights = new BlockPos[segments];
    for (int i = 1; i <= segments; i++) {
      int prevIdx = (i - 1) * k;
      int currIdx = i * k;
      Vec3 prevPos = railBase[prevIdx];
      Vec3 currPos = railBase[currIdx];
      Vec3 diff = currPos.subtract(prevPos);
      Vec3 midNormal = normals[prevIdx].add(normals[currIdx]);
      midNormal = midNormal.lengthSqr() < 1e-12 ? normals[currIdx] : midNormal.normalize();
      PoseStack tiePose = new PoseStack();
      tiePose.translate(prevPos.x, prevPos.y, prevPos.z);
      tiePose.mulPose(SpatialFrame.modelRotation(diff, midNormal));
      tiePose.translate(-0.5f, BASE_RAIL_Y, (float) (0.5 * diff.length() - 0.25));
      tiePoses[i - 1] = tiePose.last().copy();
      tieLights[i - 1] = BlockPos.containing(prevPos.add(currPos).scale(0.5)).offset(beOriginPos);
    }
    strands.add(new Strand(models.tie(), tiePoses, tieLights));

    PoseStack.Pose[] leftPoses =
        bakeStrandPoses(
            leftPoints,
            normals,
            BASE_RAIL_Y,
            false,
            RAIL_SECTION_RADIUS,
            DEFAULT_END_TUCK,
            phantom);
    PoseStack.Pose[] rightPoses =
        bakeStrandPoses(
            rightPoints,
            normals,
            BASE_RAIL_Y,
            false,
            RAIL_SECTION_RADIUS,
            DEFAULT_END_TUCK,
            phantom);
    strands.add(
        new Strand(models.leftSegment(), leftPoses, lightPositions(leftPoints, beOriginPos)));
    strands.add(
        new Strand(models.rightSegment(), rightPoses, lightPositions(rightPoints, beOriginPos)));

    if (stamp.hasGirder()) {
      double girderOffset = railOffset + (1.0 - TrackStyle.STANDARD_RAIL_OFFSET);
      for (double sign : new double[] {1.0, -1.0}) {
        Vec3[] topPoints = new Vec3[totalSub + 1];
        Vec3[] bottomPoints = new Vec3[totalSub + 1];
        Vec3[] midPoints = new Vec3[totalSub + 1];
        for (int i = 0; i <= totalSub; i++) {
          Vec3 top =
              railBase[i].add(sideVecs[i].scale(sign * girderOffset)).add(normals[i].scale(-0.5));
          Vec3 bottom = top.add(normals[i].scale(-0.625));
          topPoints[i] = top;
          bottomPoints[i] = bottom;
          midPoints[i] = top.add(bottom).scale(0.5);
        }
        strands.add(
            new Strand(
                AllPartialModels.GIRDER_SEGMENT_MIDDLE,
                bakeStrandPoses(
                    midPoints,
                    normals,
                    BASE_GIRDER_Y,
                    true,
                    GIRDER_SECTION_RADIUS,
                    GIRDER_END_TUCK,
                    false),
                lightPositions(midPoints, beOriginPos)));
        strands.add(
            new Strand(
                AllPartialModels.GIRDER_SEGMENT_TOP,
                bakeStrandPoses(
                    topPoints,
                    normals,
                    BASE_GIRDER_Y,
                    true,
                    GIRDER_SECTION_RADIUS,
                    GIRDER_END_TUCK,
                    false),
                lightPositions(topPoints, beOriginPos)));
        strands.add(
            new Strand(
                AllPartialModels.GIRDER_SEGMENT_BOTTOM,
                bakeStrandPoses(
                    bottomPoints,
                    normals,
                    BASE_GIRDER_Y,
                    true,
                    GIRDER_SECTION_RADIUS,
                    GIRDER_END_TUCK,
                    false),
                lightPositions(bottomPoints, beOriginPos)));
      }
    }

    return new BakedCurve(stamp, List.copyOf(strands));
  }

  private static BlockPos[] lightPositions(Vec3[] points, BlockPos beOrigin) {
    BlockPos[] lights = new BlockPos[points.length - 1];
    for (int i = 0; i < lights.length; i++) {
      lights[i] = BlockPos.containing(points[i].add(points[i + 1]).scale(0.5)).offset(beOrigin);
    }
    return lights;
  }

  private static Vec3 projectOrthogonal(Vec3 candidate, Vec3 unitTangent) {
    Vec3 ortho = candidate.subtract(unitTangent.scale(candidate.dot(unitTangent)));
    if (ortho.lengthSqr() < 1e-16) {
      Vec3 fallback = Math.abs(unitTangent.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
      ortho = fallback.subtract(unitTangent.scale(fallback.dot(unitTangent)));
    }
    return ortho.normalize();
  }
}
