/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track.spatial;

import com.damoc.morerailangle.mixin.PlacementInfoAccessor;
import com.damoc.morerailangle.registry.MRAContent;
import com.damoc.morerailangle.track.RationalAxis;
import com.damoc.morerailangle.track.RationalStraightLinks;
import com.damoc.morerailangle.track.RationalTrackBlock;
import com.damoc.morerailangle.track.RationalTrackGeometry;
import com.damoc.morerailangle.track.TrackInventory;
import com.damoc.morerailangle.track.TrackLane;
import com.damoc.morerailangle.track.TrackOverlay;
import com.damoc.morerailangle.track.TrackStyle;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.trains.graph.TrackGraphHelper;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackPlacement;
import com.simibubi.create.content.trains.track.TrackPropagator;
import com.simibubi.create.content.trains.track.TrackShape;
import com.simibubi.create.foundation.block.ProperWaterloggedBlock;
import com.simibubi.create.infrastructure.config.AllConfigs;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;

/**
 * Two-point placement solver for wall- and ceiling-mounted tracks (all 20 in-plane axes) and
 * cross-plane 3D Bezier curves. Reuses Create's PlacementInfo, TrackMaterial, BezierConnection, and
 * TRACK_CONNECTING_FROM.
 */
public final class SpatialTrackPlacement {
  private static final double MAX_TWIST_RADIANS = Math.toRadians(125.0);

  private record PendingLink(
      BlockPos first, BlockPos second, Direction face, RationalAxis axis, boolean spatial) {}

  private record CurveCandidate(
      int s1,
      int s2,
      Vec3 axis1,
      Vec3 axis2,
      Vec3 end1,
      Vec3 end2,
      Vec3i step1,
      Vec3i step2,
      int extent1,
      int extent2,
      BlockPos curvePos1,
      BlockPos curvePos2,
      BezierConnection curve,
      double length,
      double minRadius,
      double twist,
      boolean validLength,
      boolean validRadius,
      boolean validTwist,
      boolean geometricallyValid,
      double score) {}

  private SpatialTrackPlacement() {}

  public static boolean handles(Level level, BlockPos pos2, BlockState state2, ItemStack stack) {
    TrackPlacement.ConnectingFrom from = stack.get(AllDataComponents.TRACK_CONNECTING_FROM);
    if (from == null) {
      return false;
    }
    if (!SpatialCurves.isWorldUp(from.normal())
        || level.getBlockState(from.pos()).getBlock() instanceof SpatialTrackBlock
        || state2.getBlock() instanceof SpatialTrackBlock) {
      return true;
    }
    return state2.getBlock() instanceof ITrackBlock t2
        && !SpatialCurves.isWorldUp(t2.getUpNormal(level, pos2, state2));
  }

  private static boolean isSpatialBlockOnFace(Level level, BlockPos pos, Direction face) {
    BlockState state = level.getBlockState(pos);
    return state.getBlock() instanceof SpatialTrackBlock
        && state.getValue(SpatialTrackBlock.NORMAL) == face;
  }

  public static TrackPlacement.PlacementInfo tryConnect(
      Level level,
      Player player,
      BlockPos pos2,
      BlockState state2,
      ItemStack stack,
      boolean girder,
      boolean maximiseTurn) {
    return tryConnect(
        level,
        player,
        pos2,
        state2,
        stack,
        TrackMaterial.fromItem(stack.getItem()),
        girder,
        maximiseTurn);
  }

  public static TrackPlacement.PlacementInfo tryConnect(
      Level level,
      Player player,
      BlockPos pos2,
      BlockState state2,
      ItemStack stack,
      TrackMaterial material,
      boolean girder,
      boolean maximiseTurn) {
    boolean effectiveGirder = girder && !TrackStyle.of(material).monorail();
    TrackPlacement.PlacementInfo info = new TrackPlacement.PlacementInfo(material);
    PlacementInfoAccessor acc = (PlacementInfoAccessor) (Object) info;
    TrackPlacement.ConnectingFrom from = stack.get(AllDataComponents.TRACK_CONNECTING_FROM);
    populateFallbackPreview(level, player, acc, from, pos2, state2);
    if (from == null || !(state2.getBlock() instanceof ITrackBlock t2)) {
      return info.withMessage("invalid");
    }

    BlockPos pos1 = from.pos();
    BlockState state1 = level.getBlockState(pos1);
    if (!(state1.getBlock() instanceof ITrackBlock t1)) {
      return info.withMessage("original_missing");
    }
    if (pos1.equals(pos2)) {
      return info.withMessage("second_point");
    }
    if (level.getBlockEntity(pos1) instanceof TrackBlockEntity be1 && be1.isTilted()) {
      return info.withMessage("turn_start");
    }
    if (level.getBlockEntity(pos2) instanceof TrackBlockEntity be2 && be2.isTilted()) {
      return info.withMessage("turn_start");
    }

    int maxLength = AllConfigs.server().trains.maxTrackPlacementLength.get();
    Vec3 normal1 = from.normal().normalize();
    Vec3 normal2 = t2.getUpNormal(level, pos2, state2).normalize();
    Direction face1 = SpatialPlane.normalFromVector(normal1);
    Direction face2 = SpatialPlane.normalFromVector(normal2);
    if (face1 == null || face2 == null) {
      return info.withMessage("invalid");
    }

    Vec3 rawAxis1 = from.axis();
    if (rawAxis1.lengthSqr() < 1e-12) {
      return info.withMessage("invalid");
    }
    Vec3 baseAxis2 = t2.getNearestTrackAxis(level, pos2, state2, player.getLookAngle()).getFirst();
    if (baseAxis2.lengthSqr() < 1e-12) {
      return info.withMessage("invalid");
    }

    TrackLane lane1 = SpatialPlane.matchLane(face1, rawAxis1);
    TrackLane lane2 = SpatialPlane.matchLane(face2, baseAxis2);
    if (lane1 == null || lane2 == null) {
      return info.withMessage("invalid");
    }

    boolean samePlane = face1 == face2;
    boolean parallelLanes = samePlane && lane1.equals(lane2);
    BlockPos diff = pos2.subtract(pos1);
    if (parallelLanes) {
      for (int s1 : new int[] {1, -1}) {
        Vec3 candAxis1 = rawAxis1.scale(s1);
        Vec3i candStep1 = primitiveStep(face1, lane1, candAxis1);
        Integer collinearSteps = stepCount(diff, candStep1);
        if (collinearSteps != null && collinearSteps >= 1) {
          Vec3 candAxis2 = candAxis1.scale(-1.0);
          Vec3 end1 = t1.getCurveStart(level, pos1, state1, candAxis1);
          Vec3 end2 = t2.getCurveStart(level, pos2, state2, candAxis2);
          acc.morerailangle$setPos1(pos1);
          acc.morerailangle$setPos2(pos2);
          acc.morerailangle$setNormal1(normal1);
          acc.morerailangle$setNormal2(normal2);
          acc.morerailangle$setAxis1(Vec3.atLowerCornerOf(candStep1));
          acc.morerailangle$setAxis2(Vec3.atLowerCornerOf(candStep1).scale(-1.0));
          acc.morerailangle$setEnd1(end1);
          acc.morerailangle$setEnd2(end2);
          return handleStraight(
              level,
              player,
              stack,
              info,
              acc,
              pos1,
              face1,
              lane1,
              candStep1,
              collinearSteps,
              maxLength,
              material);
        }
      }
    }

    Vec3 baseChord = Vec3.atCenterOf(pos2).subtract(Vec3.atCenterOf(pos1));
    int preferredS1 =
        (baseChord.lengthSqr() > 1e-9 && rawAxis1.normalize().dot(baseChord.normalize()) < -0.25)
            ? -1
            : 1;
    Vec3 playerLook = player.getLookAngle();
    List<CurveCandidate> candidates = new ArrayList<>(4);
    for (int s1 : new int[] {1, -1}) {
      for (int s2 : new int[] {1, -1}) {
        candidates.add(
            evaluateCandidate(
                level,
                pos1,
                state1,
                t1,
                normal1,
                lane1,
                face1,
                rawAxis1,
                s1,
                pos2,
                state2,
                t2,
                normal2,
                lane2,
                face2,
                baseAxis2,
                s2,
                playerLook,
                effectiveGirder,
                maximiseTurn,
                maxLength,
                material));
      }
    }
    CurveCandidate chosen = selectCandidate(candidates, preferredS1);

    acc.morerailangle$setPos1(pos1);
    acc.morerailangle$setPos2(pos2);
    acc.morerailangle$setNormal1(normal1);
    acc.morerailangle$setNormal2(normal2);
    acc.morerailangle$setAxis1(Vec3.atLowerCornerOf(chosen.step1()));
    acc.morerailangle$setAxis2(Vec3.atLowerCornerOf(chosen.step2()));
    acc.morerailangle$setEnd1(chosen.end1());
    acc.morerailangle$setEnd2(chosen.end2());

    return handleCurve(
        level,
        player,
        stack,
        info,
        acc,
        pos1,
        face1,
        lane1,
        pos2,
        face2,
        lane2,
        chosen,
        effectiveGirder,
        material);
  }

  private static void populateFallbackPreview(
      Level level,
      Player player,
      PlacementInfoAccessor acc,
      @Nullable TrackPlacement.ConnectingFrom from,
      BlockPos pos2,
      BlockState state2) {
    BlockPos pos1 = from != null ? from.pos() : pos2;
    Vec3 rawNormal1 = from != null ? from.normal() : null;
    Vec3 normal1 =
        rawNormal1 != null && rawNormal1.lengthSqr() > 1e-12
            ? rawNormal1.normalize()
            : new Vec3(0, 1, 0);
    Vec3 rawAxis1 = from != null ? from.axis() : null;
    Vec3 safeAxis1 =
        rawAxis1 != null && rawAxis1.lengthSqr() > 1e-12 ? rawAxis1 : new Vec3(1, 0, 0);
    Vec3 end1 = from != null && from.end() != null ? from.end() : Vec3.atBottomCenterOf(pos1);

    Vec3 normal2 = new Vec3(0, 1, 0);
    Vec3 signedAxis2 = new Vec3(1, 0, 0);
    Vec3 end2 = Vec3.atBottomCenterOf(pos2);
    if (state2.getBlock() instanceof ITrackBlock t2) {
      Vec3 rawNormal2 = t2.getUpNormal(level, pos2, state2);
      if (rawNormal2 != null && rawNormal2.lengthSqr() > 1e-12) {
        normal2 = rawNormal2.normalize();
      }
      var nearest2 = t2.getNearestTrackAxis(level, pos2, state2, player.getLookAngle());
      Vec3 baseAxis2 = nearest2.getFirst();
      if (baseAxis2 != null && baseAxis2.lengthSqr() > 1e-12) {
        signedAxis2 =
            baseAxis2.scale(nearest2.getSecond() == Direction.AxisDirection.POSITIVE ? -1.0 : 1.0);
        end2 = t2.getCurveStart(level, pos2, state2, signedAxis2);
      }
    }

    acc.morerailangle$setPos1(pos1);
    acc.morerailangle$setPos2(pos2);
    acc.morerailangle$setEnd1(end1);
    acc.morerailangle$setEnd2(end2);
    acc.morerailangle$setNormal1(normal1);
    acc.morerailangle$setNormal2(normal2);
    acc.morerailangle$setAxis1(safeAxis1);
    acc.morerailangle$setAxis2(signedAxis2);
  }

  private static TrackPlacement.PlacementInfo handleStraight(
      Level level,
      Player player,
      ItemStack stack,
      TrackPlacement.PlacementInfo info,
      PlacementInfoAccessor acc,
      BlockPos pos1,
      Direction face,
      TrackLane lane,
      Vec3i step,
      int count,
      int maxLength,
      TrackMaterial material) {
    if (count > maxLength) {
      return info.withMessage("too_far");
    }
    int required = 0;
    List<BlockPos> run = new ArrayList<>(count + 1);
    for (int i = 0; i <= count; i++) {
      BlockPos cell = pos1.offset(step.getX() * i, step.getY() * i, step.getZ() * i);
      String error = validateCell(level, cell, face, lane, material, i == 0);
      if (error != null) {
        return info.withMessage(error);
      }
      run.add(cell.immutable());
      if (!alreadyHasLane(level, cell, face, lane)) {
        required++;
      }
    }
    Set<PendingLink> pendingLinks = new LinkedHashSet<>();
    collectLinks(level, run, face, lane, pendingLinks);
    TrackStyle style = TrackStyle.of(material);
    if (!validateLinks(level, pendingLinks, style)) {
      return info.withMessage("rational_obstructed");
    }
    if (lane.rational() != null) {
      required += pendingLinks.size() * (lane.rational().cost() - 1);
    }

    acc.morerailangle$setCurve(null);
    acc.morerailangle$setEnd1Extent(count);
    acc.morerailangle$setEnd2Extent(0);
    info.requiredTracks = required;
    info.hasRequiredTracks =
        player.isCreative() || TrackInventory.count(player, stack.getItem()) >= required;
    info.requiredPavement = 0;
    info.hasRequiredPavement = true;
    if (!info.hasRequiredTracks) {
      info.tooJumbly();
      return info.withMessage("not_enough_tracks");
    }
    acc.morerailangle$setValid(true);
    if (level.isClientSide) {
      return info;
    }

    Set<BlockPos> touched = new LinkedHashSet<>();
    for (int i = 0; i <= count; i++) {
      BlockPos cell = run.get(i);
      if (placeOrOverlay(level, cell, face, lane, material, i == 0)) {
        touched.add(cell);
      }
    }
    applyLinks(level, pendingLinks, material, touched);
    for (BlockPos cell : touched) {
      TrackPropagator.onRailAdded(level, cell, level.getBlockState(cell));
    }
    if (!player.isCreative() && required > 0) {
      TrackInventory.consume(player, stack.getItem(), required);
    }
    return info;
  }

  private static CurveCandidate evaluateCandidate(
      Level level,
      BlockPos pos1,
      BlockState state1,
      ITrackBlock t1,
      Vec3 normal1,
      TrackLane lane1,
      Direction face1,
      Vec3 rawAxis1,
      int s1,
      BlockPos pos2,
      BlockState state2,
      ITrackBlock t2,
      Vec3 normal2,
      TrackLane lane2,
      Direction face2,
      Vec3 baseAxis2,
      int s2,
      Vec3 playerLook,
      boolean girder,
      boolean maximiseTurn,
      int maxLength,
      TrackMaterial material) {
    Vec3 candAxis1 = rawAxis1.scale(s1);
    Vec3 candAxis2 = baseAxis2.scale(s2);
    Vec3 candEnd1 = t1.getCurveStart(level, pos1, state1, candAxis1);
    Vec3 candEnd2 = t2.getCurveStart(level, pos2, state2, candAxis2);
    Vec3i step1 = primitiveStep(face1, lane1, candAxis1);
    Vec3i step2 = primitiveStep(face2, lane2, candAxis2);

    Vec3 a1 = candAxis1.normalize();
    Vec3 a2 = candAxis2.normalize();
    TrackStyle style = TrackStyle.of(material);
    SpatialCurveHandles.RayIntersection ray =
        SpatialCurveHandles.intersectRays(candEnd1, candEnd2, a1, a2);
    int extent1 = 0;
    int extent2 = 0;
    double stepLen1 = Vec3.atLowerCornerOf(step1).length();
    double stepLen2 = Vec3.atLowerCornerOf(step2).length();

    if (!ray.parallel() && ray.skew() < 1e-3 && ray.s1() > 0 && ray.s2() > 0) {
      double dot = Math.clamp(a1.dot(a2), -1.0, 1.0);
      double turnAngle = Math.acos(-dot);
      double minTurnT =
          Math.max(1.5, style.minSpatialTurnHandleFactor() * Math.tan(turnAngle / 2.0));
      if (maximiseTurn) {
        if (ray.s1() > ray.s2() + stepLen1) {
          extent1 =
              Math.max(0, (int) Math.floor((ray.s1() - Math.max(ray.s2(), minTurnT)) / stepLen1));
        } else if (ray.s2() > ray.s1() + stepLen2) {
          extent2 =
              Math.max(0, (int) Math.floor((ray.s2() - Math.max(ray.s1(), minTurnT)) / stepLen2));
        }
      } else {
        extent1 = Math.max(0, (int) Math.floor((ray.s1() - minTurnT) / stepLen1));
        extent2 = Math.max(0, (int) Math.floor((ray.s2() - minTurnT) / stepLen2));
      }
      extent1 = Math.min(extent1, maxLength);
      extent2 = Math.min(extent2, maxLength);
    }

    BlockPos curvePos1 =
        pos1.offset(step1.getX() * extent1, step1.getY() * extent1, step1.getZ() * extent1);
    BlockPos curvePos2 =
        pos2.offset(step2.getX() * extent2, step2.getY() * extent2, step2.getZ() * extent2);
    Vec3 curveEnd1 =
        candEnd1.add(step1.getX() * extent1, step1.getY() * extent1, step1.getZ() * extent1);
    Vec3 curveEnd2 =
        candEnd2.add(step2.getX() * extent2, step2.getY() * extent2, step2.getZ() * extent2);

    if (curvePos1.equals(curvePos2)) {
      return new CurveCandidate(
          s1,
          s2,
          candAxis1,
          candAxis2,
          candEnd1,
          candEnd2,
          step1,
          step2,
          extent1,
          extent2,
          curvePos1,
          curvePos2,
          null,
          0.0,
          0.0,
          Double.POSITIVE_INFINITY,
          false,
          false,
          false,
          false,
          Double.NEGATIVE_INFINITY);
    }

    BezierConnection curve =
        new BezierConnection(
            Couple.create(curvePos1, curvePos2),
            Couple.create(curveEnd1, curveEnd2),
            Couple.create(a1, a2),
            Couple.create(normal1, normal2),
            true,
            girder,
            material);
    double length = curve.getLength();
    double handleLen = curve.getHandleLength();
    double minRadius = handleLen < 1.0 ? 0.0 : SpatialCurves.minimumRadius(curve);
    double twist = Math.abs(SpatialCurves.totalTwistRadians(curve));
    boolean validLength =
        length <= maxLength * 1.5 && Math.sqrt(pos1.distSqr(pos2)) <= maxLength * 2.0;
    boolean validRadius = handleLen >= 1.0 && minRadius >= style.minSpatialTurnRadius();
    boolean validTwist = twist <= MAX_TWIST_RADIANS;
    boolean geometricallyValid = validLength && validRadius && validTwist;
    double score =
        Math.min(minRadius, 1000.0) / Math.max(length, 1.0)
            - 0.15 * twist
            + (candAxis2.dot(playerLook) < 0.0 ? 0.05 : 0.0);
    return new CurveCandidate(
        s1,
        s2,
        candAxis1,
        candAxis2,
        candEnd1,
        candEnd2,
        step1,
        step2,
        extent1,
        extent2,
        curvePos1,
        curvePos2,
        curve,
        length,
        minRadius,
        twist,
        validLength,
        validRadius,
        validTwist,
        geometricallyValid,
        score);
  }

  private static CurveCandidate selectCandidate(List<CurveCandidate> candidates, int preferredS1) {
    List<CurveCandidate> valid =
        candidates.stream().filter(CurveCandidate::geometricallyValid).toList();
    if (!valid.isEmpty()) {
      List<CurveCandidate> preferredValid =
          valid.stream().filter(c -> c.s1() == preferredS1).toList();
      List<CurveCandidate> pool = preferredValid.isEmpty() ? valid : preferredValid;
      CurveCandidate best = pool.getFirst();
      for (int i = 1; i < pool.size(); i++) {
        if (pool.get(i).score() > best.score()) {
          best = pool.get(i);
        }
      }
      return best;
    }

    List<CurveCandidate> fallbackPool =
        candidates.stream().filter(c -> c.s1() == preferredS1).toList();
    CurveCandidate best = fallbackPool.getFirst();
    for (int i = 1; i < fallbackPool.size(); i++) {
      CurveCandidate next = fallbackPool.get(i);
      if (isBetterInvalid(next, best)) {
        best = next;
      }
    }
    return best;
  }

  private static boolean isBetterInvalid(CurveCandidate next, CurveCandidate best) {
    if (next.validTwist() != best.validTwist()) {
      return next.validTwist();
    }
    boolean nextHasCurve = next.curve() != null;
    boolean bestHasCurve = best.curve() != null;
    if (nextHasCurve != bestHasCurve) {
      return nextHasCurve;
    }
    return next.score() > best.score();
  }

  private static TrackPlacement.PlacementInfo handleCurve(
      Level level,
      Player player,
      ItemStack stack,
      TrackPlacement.PlacementInfo info,
      PlacementInfoAccessor acc,
      BlockPos pos1,
      Direction face1,
      TrackLane lane1,
      BlockPos pos2,
      Direction face2,
      TrackLane lane2,
      CurveCandidate chosen,
      boolean girder,
      TrackMaterial material) {
    if (chosen.curve() == null) {
      return info.withMessage("too_sharp");
    }
    if (!chosen.validLength()) {
      return info.withMessage("too_far");
    }
    if (!chosen.validRadius()) {
      return info.withMessage("too_sharp");
    }
    if (!chosen.validTwist()) {
      return info.withMessage("spatial_twist_too_steep");
    }

    Vec3i step1 = chosen.step1();
    Vec3i step2 = chosen.step2();
    int extent1 = chosen.extent1();
    int extent2 = chosen.extent2();
    BlockPos curvePos1 = chosen.curvePos1();
    BlockPos curvePos2 = chosen.curvePos2();
    BezierConnection curve = chosen.curve();

    int required = 0;
    List<BlockPos> run1 = new ArrayList<>(extent1 + 1);
    for (int i = 0; i <= extent1; i++) {
      BlockPos cell = pos1.offset(step1.getX() * i, step1.getY() * i, step1.getZ() * i);
      String err = validateCell(level, cell, face1, lane1, material, i == 0);
      if (err != null) {
        return info.withMessage(err);
      }
      run1.add(cell.immutable());
      if (!alreadyHasLane(level, cell, face1, lane1)) {
        required++;
      }
    }
    List<BlockPos> run2 = new ArrayList<>(extent2 + 1);
    for (int j = 0; j <= extent2; j++) {
      BlockPos cell = pos2.offset(step2.getX() * j, step2.getY() * j, step2.getZ() * j);
      String err = validateCell(level, cell, face2, lane2, material, false);
      if (err != null) {
        return info.withMessage(err);
      }
      run2.add(cell.immutable());
      if (!alreadyHasLane(level, cell, face2, lane2)) {
        required++;
      }
    }

    Set<PendingLink> pendingLinks = new LinkedHashSet<>();
    collectLinks(level, run1, face1, lane1, pendingLinks);
    collectLinks(level, run2, face2, lane2, pendingLinks);
    TrackStyle style = TrackStyle.of(material);
    if (!validateLinks(level, pendingLinks, style)) {
      return info.withMessage("rational_obstructed");
    }
    for (PendingLink link : pendingLinks) {
      required += link.axis().cost() - 1;
    }

    if (conflictsWithExistingCurve(level, curvePos1, curvePos2, curve)
        || conflictsWithExistingCurve(level, curvePos2, curvePos1, curve.secondary())) {
      return info.withMessage("rational_connection_conflict");
    }

    required += curve.getTrackItemCost();
    int requiredGirders = girder ? curve.getGirderItemCost() : 0;

    acc.morerailangle$setCurve(curve);
    acc.morerailangle$setEnd1Extent(extent1);
    acc.morerailangle$setEnd2Extent(extent2);
    info.requiredTracks = required;
    info.hasRequiredTracks =
        player.isCreative() || TrackInventory.count(player, stack.getItem()) >= required;
    info.requiredPavement = requiredGirders;
    info.hasRequiredPavement =
        !girder
            || player.isCreative()
            || TrackInventory.countItem(player, AllBlocks.METAL_GIRDER.asItem()) >= requiredGirders;

    if (!info.hasRequiredTracks) {
      info.tooJumbly();
      return info.withMessage("not_enough_tracks");
    }
    if (!info.hasRequiredPavement) {
      info.tooJumbly();
      return info.withMessage("not_enough_pavement");
    }

    acc.morerailangle$setValid(true);
    if (level.isClientSide) {
      return info;
    }

    Set<BlockPos> touched = new LinkedHashSet<>();
    for (int i = 0; i <= extent1; i++) {
      BlockPos cell = run1.get(i);
      if (placeOrOverlay(level, cell, face1, lane1, material, i == 0 || i == extent1)) {
        touched.add(cell);
      }
    }
    for (int j = 0; j <= extent2; j++) {
      BlockPos cell = run2.get(j);
      if (placeOrOverlay(level, cell, face2, lane2, material, j == extent2)) {
        touched.add(cell);
      }
    }
    applyLinks(level, pendingLinks, material, touched);

    ensureTrackBlockEntity(level, curvePos1);
    ensureTrackBlockEntity(level, curvePos2);
    if (level.getBlockEntity(curvePos1) instanceof TrackBlockEntity be1
        && level.getBlockEntity(curvePos2) instanceof TrackBlockEntity be2) {
      be1.addConnection(curve);
      be2.addConnection(curve.secondary());
      be1.tilt.tryApplySmoothing();
      be2.tilt.tryApplySmoothing();
      touched.add(curvePos1.immutable());
      touched.add(curvePos2.immutable());
    }
    for (BlockPos cell : touched) {
      TrackPropagator.onRailAdded(level, cell, level.getBlockState(cell));
    }

    if (!player.isCreative()) {
      if (required > 0) {
        TrackInventory.consume(player, stack.getItem(), required);
      }
      if (requiredGirders > 0) {
        TrackInventory.consumeItem(player, AllBlocks.METAL_GIRDER.asItem(), requiredGirders);
      }
    }
    return info;
  }

  private static void collectLinks(
      Level level,
      Collection<BlockPos> cells,
      Direction face,
      TrackLane lane,
      Set<PendingLink> out) {
    RationalAxis axis = lane.rational();
    if (axis == null) {
      return;
    }
    Set<BlockPos> cellSet = new LinkedHashSet<>(cells);
    for (BlockPos pos : cellSet) {
      boolean posSpatial = face != Direction.UP || isSpatialBlockOnFace(level, pos, face);
      for (int sign : new int[] {-1, 1}) {
        BlockPos peer = SpatialPlane.offset(pos, face, axis, sign);
        boolean peerInSet = cellSet.contains(peer);
        boolean peerSpatial = face != Direction.UP || isSpatialBlockOnFace(level, peer, face);
        boolean matching = peerInSet || alreadyHasLane(level, peer, face, lane);
        if (!matching || posSpatial != peerSpatial) {
          continue;
        }
        BlockPos a = pos.compareTo(peer) < 0 ? pos : peer;
        BlockPos b = pos.compareTo(peer) < 0 ? peer : pos;
        if (!posSpatial) {
          var rbe = RationalTrackBlock.getAnchor(level, a);
          if (rbe != null && rbe.straightLinks().containsKey(b)) {
            continue;
          }
        } else {
          var sbe = SpatialTrackBlock.getAnchor(level, a);
          if (sbe != null && sbe.straightLinks().containsKey(b)) {
            continue;
          }
        }
        out.add(new PendingLink(a.immutable(), b.immutable(), face, axis, posSpatial));
      }
    }
  }

  private static boolean validateLinks(Level level, Set<PendingLink> links, TrackStyle style) {
    for (PendingLink link : links) {
      for (BlockPos pos : List.of(link.first(), link.second())) {
        BlockPos peer = pos.equals(link.first()) ? link.second() : link.first();
        Vec3 localDelta =
            SpatialPlane.toLocalVector(link.face(), Vec3.atLowerCornerOf(peer.subtract(pos)));
        boolean positive = localDelta.dot(link.axis().vector()) > 0;
        var span =
            new RationalTrackGeometry.Span(
                positive ? -RationalTrackGeometry.CORE_HALF_LENGTH : link.axis().length() / 2.0,
                positive ? link.axis().length() / 2.0 : -RationalTrackGeometry.CORE_HALF_LENGTH);
        boolean ok =
            link.spatial()
                ? SpatialPlane.clearance(level, pos, link.face(), link.axis(), span, style)
                : RationalTrackGeometry.clearance(level, pos, link.axis(), span, style);
        if (!ok) {
          return false;
        }
      }
    }
    return true;
  }

  private static void applyLinks(
      Level level, Set<PendingLink> links, TrackMaterial material, Set<BlockPos> touched) {
    Set<BlockPos> rationalChanged = new LinkedHashSet<>();
    Set<BlockPos> spatialChanged = new LinkedHashSet<>();
    for (PendingLink link : links) {
      if (link.spatial()) {
        SpatialStraightLinks.connect(level, link.first(), link.second(), material, spatialChanged);
      } else {
        RationalStraightLinks.connect(
            level, link.first(), link.second(), material, rationalChanged);
      }
    }
    RationalStraightLinks.flush(level, rationalChanged);
    SpatialStraightLinks.flush(level, spatialChanged);
    touched.addAll(rationalChanged);
    touched.addAll(spatialChanged);
  }

  private static boolean conflictsWithExistingCurve(
      Level level, BlockPos from, BlockPos to, BezierConnection candidate) {
    if (!(level.getBlockEntity(from) instanceof TrackBlockEntity be)) {
      return false;
    }
    BezierConnection existing = be.getConnections().get(to);
    return existing != null && !candidate.equalsSansMaterial(existing);
  }

  private static void ensureTrackBlockEntity(Level level, BlockPos pos) {
    BlockState state = level.getBlockState(pos);
    if (state.getBlock() instanceof TrackBlock
        && state.hasProperty(TrackBlock.HAS_BE)
        && !state.getValue(TrackBlock.HAS_BE)) {
      level.setBlock(pos, state.setValue(TrackBlock.HAS_BE, true), 3);
    }
  }

  public static boolean spatialBound(Level level, BlockPos pos, Direction face) {
    if (!(level.getBlockEntity(pos) instanceof SpatialTrackBlockEntity sbe)) {
      return false;
    }
    if (sbe.boundLocation != null) {
      return true;
    }
    for (TrackLane lane : sbe.lanes().keySet()) {
      Vec3 worldAxis = SpatialPlane.toWorldVector(face, lane.vector());
      for (Direction.AxisDirection direction : Direction.AxisDirection.values()) {
        var location = TrackGraphHelper.getGraphLocationAt(level, pos, direction, worldAxis);
        if (location == null) continue;
        var edge = location.graph.getConnection(location.edge.map(location.graph::locateNode));
        if (edge != null
            && edge.getEdgeData().getPoints().stream()
                .anyMatch(p -> Math.abs(p.getLocationOn(edge) - location.position) < 0.75)) {
          return true;
        }
      }
    }
    return false;
  }

  private static String validateCell(
      Level level,
      BlockPos pos,
      Direction face,
      TrackLane lane,
      TrackMaterial material,
      boolean existingStart) {
    BlockState state = level.getBlockState(pos);
    TrackStyle style = TrackStyle.of(material);
    if (state.canBeReplaced()) {
      if (face != Direction.UP && !SpatialPlane.hasSupport(level, pos, face)) {
        return "spatial_unsupported";
      }
      if (lane.rational() != null) {
        boolean ok =
            face == Direction.UP
                ? RationalTrackGeometry.clearance(
                    level, pos, lane.rational(), RationalTrackGeometry.CORE_SPAN, style)
                : SpatialPlane.clearance(
                    level, pos, face, lane.rational(), RationalTrackGeometry.CORE_SPAN, style);
        if (!ok) {
          return "rational_obstructed";
        }
        var shape =
            face == Direction.UP
                ? RationalTrackBlock.placementCollisionShape(
                    level, pos, lane.rational(), material, CollisionContext.empty())
                : SpatialTrackBlock.placementCollisionShape(
                    level,
                    pos,
                    MRAContent.SPATIAL_TRACK_ANCHOR
                        .get()
                        .defaultBlockState()
                        .setValue(SpatialTrackBlock.NORMAL, face)
                        .setValue(SpatialTrackBlock.RATIONAL_LANE, lane.rational().ordinal() + 1),
                    material,
                    CollisionContext.empty());
        if (!level.isUnobstructed(null, shape.move(pos.getX(), pos.getY(), pos.getZ()))) {
          return "rational_obstructed";
        }
        return null;
      }
      var shape =
          face == Direction.UP
              ? material
                  .getBlock()
                  .defaultBlockState()
                  .setValue(TrackBlock.SHAPE, lane.stockShape())
                  .getCollisionShape(level, pos)
              : SpatialTrackBlock.placementCollisionShape(
                  level, pos, face, lane.stockShape(), material, CollisionContext.empty());
      if (!level.isUnobstructed(null, shape.move(pos.getX(), pos.getY(), pos.getZ()))) {
        return "rational_obstructed";
      }
      return null;
    }

    if (level.getBlockEntity(pos) instanceof TrackBlockEntity tbe && tbe.isTilted()) {
      return "turn_start";
    }

    if (face == Direction.UP && !(state.getBlock() instanceof SpatialTrackBlock)) {
      if (!(state.getBlock() instanceof TrackBlock)) {
        return "rational_overlay_unsupported";
      }
      if (existingStart || alreadyHasLane(level, pos, face, lane)) {
        return null;
      }
      if (!TrackOverlay.supported(level, pos)) {
        return "rational_overlay_unsupported";
      }
      if (lane.rational() == null && !(state.getBlock() instanceof RationalTrackBlock)) {
        TrackBlock existingTrack = (TrackBlock) state.getBlock();
        BlockState candidate =
            material.getBlock().defaultBlockState().setValue(TrackBlock.SHAPE, lane.stockShape());
        if (existingTrack.overlay(level, pos, state, candidate) == state) {
          return "rational_overlay_unsupported";
        }
      }
      if (TrackOverlay.bound(level, pos)) {
        return "rational_bound_target";
      }
      if (lane.rational() != null
          && !RationalTrackGeometry.clearance(
              level, pos, lane.rational(), RationalTrackGeometry.CORE_SPAN, style)) {
        return "rational_obstructed";
      }
      return null;
    }

    if (!(state.getBlock() instanceof SpatialTrackBlock)
        || state.getValue(SpatialTrackBlock.NORMAL) != face) {
      return "rational_overlay_unsupported";
    }
    if (existingStart || alreadyHasLane(level, pos, face, lane)) {
      return null;
    }
    if (spatialBound(level, pos, face)) {
      return "rational_bound_target";
    }
    if (lane.rational() != null
        && !SpatialPlane.clearance(
            level, pos, face, lane.rational(), RationalTrackGeometry.CORE_SPAN, style)) {
      return "rational_obstructed";
    }
    return null;
  }

  private static boolean alreadyHasLane(Level level, BlockPos pos, Direction face, TrackLane lane) {
    if (face == Direction.UP && !isSpatialBlockOnFace(level, pos, face)) {
      return TrackOverlay.lanes(level, pos).containsKey(lane);
    }
    BlockState state = level.getBlockState(pos);
    if (!(state.getBlock() instanceof SpatialTrackBlock)
        || state.getValue(SpatialTrackBlock.NORMAL) != face) {
      return false;
    }
    if (level.getBlockEntity(pos) instanceof SpatialTrackBlockEntity sbe) {
      return sbe.lanes().containsKey(lane);
    }
    return SpatialTrackBlock.stateLanes(state).contains(lane);
  }

  private static boolean placeOrOverlay(
      Level level,
      BlockPos pos,
      Direction face,
      TrackLane lane,
      TrackMaterial material,
      boolean forceBe) {
    BlockState existing = level.getBlockState(pos);
    if (face == Direction.UP && !(existing.getBlock() instanceof SpatialTrackBlock)) {
      if (lane.rational() != null) {
        return TrackOverlay.add(level, pos, List.of(lane), material);
      }
      if (existing.canBeReplaced()) {
        BlockState placed =
            material
                .getBlock()
                .defaultBlockState()
                .setValue(TrackBlock.SHAPE, lane.stockShape())
                .setValue(TrackBlock.HAS_BE, forceBe);
        return level.setBlock(pos, ProperWaterloggedBlock.withWater(level, placed, pos), 3);
      }
      if (existing.getBlock() instanceof RationalTrackBlock) {
        return TrackOverlay.add(level, pos, List.of(lane), material);
      }
      if (existing.getBlock() instanceof TrackBlock track) {
        BlockState next =
            track.overlay(
                level,
                pos,
                existing,
                material
                    .getBlock()
                    .defaultBlockState()
                    .setValue(TrackBlock.SHAPE, lane.stockShape()));
        if (forceBe && next.hasProperty(TrackBlock.HAS_BE)) {
          next = next.setValue(TrackBlock.HAS_BE, true);
        }
        if (next != existing) {
          return level.setBlock(pos, next, 3);
        }
      }
      return false;
    }

    if (existing.canBeReplaced()) {
      BlockState placed =
          MRAContent.SPATIAL_TRACK_ANCHOR
              .get()
              .defaultBlockState()
              .setValue(SpatialTrackBlock.NORMAL, face)
              .setValue(
                  TrackBlock.SHAPE, lane.rational() == null ? lane.stockShape() : TrackShape.XO)
              .setValue(
                  SpatialTrackBlock.RATIONAL_LANE,
                  lane.rational() == null ? 0 : lane.rational().ordinal() + 1)
              .setValue(TrackBlock.HAS_BE, true);
      boolean changed =
          level.setBlock(pos, ProperWaterloggedBlock.withWater(level, placed, pos), 3);
      if (changed && level.getBlockEntity(pos) instanceof SpatialTrackBlockEntity sbe) {
        sbe.replaceLanes(Map.of(lane, material));
      }
      return changed;
    }
    if (existing.getBlock() instanceof SpatialTrackBlock
        && existing.getValue(SpatialTrackBlock.NORMAL) == face
        && level.getBlockEntity(pos) instanceof SpatialTrackBlockEntity sbe) {
      return sbe.addLane(lane, material);
    }
    return false;
  }

  private static Vec3i primitiveStep(Direction face, TrackLane lane, Vec3 orientedAxis) {
    Vec3 local = SpatialPlane.toLocalVector(face, orientedAxis);
    int sign = (local.x * lane.dx() + local.z * lane.dz()) < 0 ? -1 : 1;
    return SpatialPlane.toWorldStep(face, lane.dx() * sign, lane.dz() * sign);
  }

  private static Integer stepCount(BlockPos diff, Vec3i step) {
    int k;
    if (step.getX() != 0) {
      if (diff.getX() % step.getX() != 0) return null;
      k = diff.getX() / step.getX();
    } else if (step.getY() != 0) {
      if (diff.getY() % step.getY() != 0) return null;
      k = diff.getY() / step.getY();
    } else if (step.getZ() != 0) {
      if (diff.getZ() % step.getZ() != 0) return null;
      k = diff.getZ() / step.getZ();
    } else {
      return null;
    }
    if (diff.getX() == k * step.getX()
        && diff.getY() == k * step.getY()
        && diff.getZ() == k * step.getZ()) {
      return k;
    }
    return null;
  }
}
