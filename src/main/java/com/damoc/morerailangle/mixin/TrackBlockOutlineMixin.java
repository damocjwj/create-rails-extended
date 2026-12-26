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
import com.damoc.morerailangle.track.RationalTrackBlockEntity;
import com.damoc.morerailangle.track.TrackLane;
import com.damoc.morerailangle.track.TrackStyle;
import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.damoc.morerailangle.track.spatial.SpatialFrame;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.AllTags;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.BezierTrackPointLocation;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackBlockOutline;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackRenderer;
import com.simibubi.create.foundation.utility.RaycastHelper;
import dev.engine_room.flywheel.lib.transform.TransformStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces Create's hard-coded XO/ZO block highlight for rational endpoints and adds exact
 * quaternion picking/outlines for 3D spatial Bezier curves.
 */
@Mixin(value = TrackBlockOutline.class, priority = 900, remap = false)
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

  @Inject(method = "pickCurves", at = @At("RETURN"), require = 1)
  private static void morerailangle$pickSpatialCurves(CallbackInfo ci) {
    Minecraft mc = Minecraft.getInstance();
    if (!(mc.cameraEntity instanceof LocalPlayer player) || mc.level == null) {
      return;
    }
    Map<BlockPos, TrackBlockEntity> turns = TrackBlockOutline.TRACKS_WITH_TURNS.get(mc.level);
    if (turns == null || turns.isEmpty()) {
      return;
    }
    boolean hasSpatial = false;
    for (TrackBlockEntity be : turns.values()) {
      for (BezierConnection bc : be.getConnections().values()) {
        if (bc.isPrimary() && SpatialCurves.isSpatial(bc)) {
          hasSpatial = true;
          break;
        }
      }
      if (hasSpatial) {
        break;
      }
    }
    if (!hasSpatial) {
      return;
    }

    float partialTicks = AnimationTickHolder.getPartialTicks(mc.level);
    double maxRange = player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE);
    if (TrackBlockOutline.result != null) {
      BezierConnection existing =
          TrackBlockOutline.result
              .blockEntity()
              .getConnections()
              .get(TrackBlockOutline.result.loc().curveTarget());
      if (SpatialCurves.isSpatial(existing)) {
        TrackBlockOutline.result = null;
        if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.MISS) {
          mc.hitResult = player.pick(maxRange, partialTicks, false);
        }
      }
    }

    Vec3 origin = player.getEyePosition(partialTicks);
    double bestMaxDistSqr =
        mc.hitResult == null ? Double.MAX_VALUE : mc.hitResult.getLocation().distanceToSqr(origin);
    double traceDist = Math.min(Math.sqrt(bestMaxDistSqr), maxRange) + 1.0;
    Vec3 target = RaycastHelper.getTraceTarget(player, traceDist, origin);
    Vec3 rayDir = target.subtract(origin);
    Quaternionf qInv = new Quaternionf();
    Vector3f localOriginVec = new Vector3f();
    Vector3f localDirVec = new Vector3f();
    boolean hitSpatial = false;

    for (TrackBlockEntity be : turns.values()) {
      for (BezierConnection bc : be.getConnections().values()) {
        if (!bc.isPrimary() || !SpatialCurves.isSpatial(bc)) {
          continue;
        }
        AABB bounds = bc.getBounds();
        if (!bounds.contains(origin) && bounds.clip(origin, target).isEmpty()) {
          continue;
        }
        TrackStyle style = TrackStyle.of(bc.getMaterial());
        AABB localBox =
            new AABB(-style.halfWidth(), 0.0, -0.5, style.halfWidth(), style.height(), 0.5);
        double centerY = style.height() * 0.5;
        float[] lut = bc.getStepLUT();
        int segments = Math.max(1, (int) (bc.getLength() * 2.0));
        int bestSeg = -1;
        double bestCenterDistSqr = Double.MAX_VALUE;
        double bestCurveDistSqr = bestMaxDistSqr;

        for (int k = 0; k < lut.length - 2; k++) {
          double t0 = Math.clamp(lut[k] * k / (double) segments, 0.0, 1.0);
          double t1 = Math.clamp(lut[k + 1] * (k + 1) / (double) segments, 0.0, 1.0);
          double t2 = Math.clamp(lut[k + 2] * (k + 2) / (double) segments, 0.0, 1.0);
          Vec3 p0 = bc.getPosition(t0);
          Vec3 p2 = bc.getPosition(t2);
          Vec3 diff = p2.subtract(p0);
          if (diff.lengthSqr() < 1e-12) {
            continue;
          }
          Vec3 midPos = p0.add(diff.scale(0.5));
          Vec3 faceNormal = SpatialCurves.normal(bc, t1);
          SpatialFrame.modelRotation(diff, faceNormal).conjugate(qInv);
          localOriginVec.set(
              (float) (origin.x - midPos.x),
              (float) (origin.y - midPos.y),
              (float) (origin.z - midPos.z));
          qInv.transform(localOriginVec);
          localDirVec.set((float) rayDir.x, (float) rayDir.y, (float) rayDir.z);
          qInv.transform(localDirVec);
          Vec3 localOrigin = new Vec3(localOriginVec.x, localOriginVec.y, localOriginVec.z);
          Vec3 localEnd =
              new Vec3(
                  localOriginVec.x + localDirVec.x,
                  localOriginVec.y + localDirVec.y,
                  localOriginVec.z + localDirVec.z);
          var hitOpt = localBox.clip(localOrigin, localEnd);
          if (hitOpt.isEmpty()) {
            continue;
          }
          Vec3 hit = hitOpt.get();
          double centerDistSqr = hit.distanceToSqr(0.0, centerY, 0.0);
          if (bestSeg != -1 && bestCenterDistSqr < centerDistSqr) {
            continue;
          }
          double distSqr = hit.distanceToSqr(localOrigin);
          if (distSqr > bestMaxDistSqr) {
            continue;
          }
          bestSeg = k;
          bestCurveDistSqr = distSqr;
          bestCenterDistSqr = centerDistSqr;
          hitSpatial = true;
          TrackBlockOutline.result =
              new TrackBlockOutline.BezierPointSelection(
                  be,
                  new BezierTrackPointLocation(bc.getKey(), k),
                  midPos,
                  TrackRenderer.getModelAngles(bc.getNormal(t1), diff),
                  diff.normalize());
        }
        if (bestSeg != -1) {
          bestMaxDistSqr = bestCurveDistSqr;
        }
      }
    }

    if (hitSpatial && mc.hitResult != null && mc.hitResult.getType() != HitResult.Type.MISS) {
      Vec3 loc = mc.hitResult.getLocation();
      mc.hitResult = BlockHitResult.miss(loc, Direction.UP, BlockPos.containing(loc));
    }
  }

  @Inject(method = "drawCurveSelection", at = @At("HEAD"), cancellable = true, require = 1)
  private static void morerailangle$drawSpatialCurveSelection(
      PoseStack ms, MultiBufferSource buffer, Vec3 camera, CallbackInfo ci) {
    Minecraft mc = Minecraft.getInstance();
    if (mc.options.hideGui
        || mc.gameMode == null
        || mc.gameMode.getPlayerMode() == GameType.SPECTATOR
        || mc.player == null) {
      return;
    }
    TrackBlockOutline.BezierPointSelection selected = TrackBlockOutline.result;
    if (selected == null) {
      return;
    }
    BezierConnection bc = selected.blockEntity().getConnections().get(selected.loc().curveTarget());
    if (bc == null || !SpatialCurves.isSpatial(bc)) {
      return;
    }
    int segments = Math.max(1, (int) (bc.getLength() * 2.0));
    float[] lut = bc.getStepLUT();
    int idx = Math.clamp(selected.loc().segment() + 1, 0, lut.length - 1);
    double t1 = Math.clamp(lut[idx] * idx / (double) segments, 0.0, 1.0);
    Vec3 faceNormal = SpatialCurves.normal(bc, t1);
    Vec3 offset = selected.vec().subtract(camera);
    ms.pushPose();
    ms.translate(offset.x, offset.y, offset.z);
    ms.mulPose(SpatialFrame.modelRotation(selected.direction(), faceNormal));
    ms.translate(-0.5, 0.0, -0.5);
    Boolean trackColor =
        AllTags.AllBlockTags.TRACKS.matches(mc.player.getMainHandItem()) ? Boolean.FALSE : null;
    TrackStyle style = TrackStyle.of(bc.getMaterial());
    TrackBlockOutline.renderShape(
        Shapes.box(0.5 - style.halfWidth(), 0.0, 0.0, 0.5 + style.halfWidth(), style.height(), 1.0),
        ms,
        buffer.getBuffer(RenderType.lines()),
        trackColor);
    ms.popPose();
    ci.cancel();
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
    if (state.getBlock()
        instanceof com.damoc.morerailangle.track.spatial.SpatialTrackBlock spatial) {
      var sbe =
          minecraft.level.getBlockEntity(pos)
                  instanceof com.damoc.morerailangle.track.spatial.SpatialTrackBlockEntity found
              ? found
              : null;
      if (sbe == null || !sbe.hasRestoredTrackData()) {
        event.setCanceled(true);
        ci.cancel();
        return;
      }
      Vec3 camera = event.getCamera().getPosition();
      PoseStack poseStack = event.getPoseStack();
      VertexConsumer buffer = event.getMultiBufferSource().getBuffer(RenderType.lines());
      Direction normal =
          state.getValue(com.damoc.morerailangle.track.spatial.SpatialTrackBlock.NORMAL);
      var shape = state.getValue(com.simibubi.create.content.trains.track.TrackBlock.SHAPE);
      poseStack.pushPose();
      poseStack.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
      poseStack.translate(0.5, 0.5, 0.5);
      poseStack.mulPose(com.damoc.morerailangle.track.spatial.SpatialPlane.rotation(normal));
      poseStack.translate(-0.5, -0.5, -0.5);
      boolean centered =
          (sbe != null && sbe.usesCenteredGraph())
              || com.damoc.morerailangle.track.spatial.SpatialTrackBlock.rationalAxis(state)
                  != null;
      if (centered) {
        var vector =
            spatial
                .getNearestTrackAxis(minecraft.level, pos, state, minecraft.player.getLookAngle())
                .getFirst();
        var local =
            com.damoc.morerailangle.track.spatial.SpatialPlane.toLocalVector(normal, vector);
        var lane = com.damoc.morerailangle.track.TrackLane.from(local);
        TransformStack.of(poseStack)
            .rotateCentered((float) Math.atan2(local.x, local.z), Direction.Axis.Y);
        Boolean trackColor =
            AllTags.AllBlockTags.TRACKS.matches(minecraft.player.getMainHandItem())
                ? (spatial.getTrackAxes(minecraft.level, pos, state).size() > 1
                    ? Boolean.FALSE
                    : Boolean.TRUE)
                : null;
        if (lane != null) {
          for (var range :
              com.damoc.morerailangle.track.TrackBody.spatialOutlineRanges(
                  minecraft.level, pos, normal, lane)) {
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
        }
      } else {
        Boolean trackColor =
            AllTags.AllBlockTags.TRACKS.matches(minecraft.player.getMainHandItem())
                ? (shape.isJunction() ? Boolean.FALSE : Boolean.TRUE)
                : null;
        List<TrackLane> stockLanes =
            sbe != null && !sbe.lanes().isEmpty()
                ? new ArrayList<>(sbe.lanes().keySet())
                : SpatialTrackBlock.stateLanes(state);
        for (TrackLane lane : stockLanes) {
          if (lane.rational() != null) continue;
          TrackMaterial mat = sbe != null ? sbe.material(lane) : TrackMaterial.ANDESITE;
          VoxelShape laneShape =
              mat.getBlock()
                  .defaultBlockState()
                  .setValue(TrackBlock.SHAPE, lane.stockShape())
                  .getShape(minecraft.level, pos);
          TrackBlockOutline.renderShape(laneShape, poseStack, buffer, trackColor);
        }
      }
      poseStack.popPose();
      event.setCanceled(true);
      ci.cancel();
      return;
    }
    if (!(state.getBlock() instanceof RationalTrackBlock)) {
      return;
    }
    if (!(minecraft.level.getBlockEntity(pos) instanceof RationalTrackBlockEntity rbe)
        || !rbe.hasRestoredTrackData()) {
      event.setCanceled(true);
      ci.cancel();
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
