/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track.spatial;

import com.damoc.morerailangle.track.CarrierTrackNode;
import com.damoc.morerailangle.track.RationalTrackBlockEntity;
import com.damoc.morerailangle.track.TrackOverlay;
import com.damoc.morerailangle.track.TrackStyle;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.graph.TrackNodeLocation.DiscoveredLocation;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackPropagator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.createmod.catnip.data.Couple;
import net.createmod.catnip.levelWrappers.SchematicLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

/**
 * Generalizes Create's {@code TrackBlockEntityTilt} smoothing to 3D helices and multi-segment
 * rational/spatial slopes. Intermediate anchors that continue into out-of-plane curves collapse to
 * their face center {@code M_B} with shared G2-relaxed 3D tangents and orthogonal face normals,
 * while anchors whose continuation stays flat/in-plane remain unsmoothed.
 */
public final class SpatialTrackSmoothing {
  public static final ModelProperty<Boolean> CENTER_SMOOTHED_PROPERTY = new ModelProperty<>();

  private static final int MAX_INTERIOR_PER_SIDE = 32;
  private static final int RELAX_SWEEPS = 16;
  private static final double MIN_HANDLE_LENGTH = 0.5;
  private static final double MIN_SMOOTHED_RADIUS = 2.0;
  private static final double AXIS_ALIGN_DOT_MIN = 0.984375;
  private static final double CHORD_DOT_GUARD = 0.1;
  private static final double CHANGE_EPSILON_SQ = 1e-12;

  private static final ThreadLocal<Boolean> RUNNING = ThreadLocal.withInitial(() -> Boolean.FALSE);

  private SpatialTrackSmoothing() {}

  /** Mixin duck interface implemented on {@link TrackBlockEntity}. */
  public interface NodeState {
    boolean morerailangle$isCenterSmoothed();

    void morerailangle$setCenterSmoothed(boolean smoothed);

    Map<BlockPos, Vec3> morerailangle$smoothSigns();
  }

  /** Mixin duck interface implemented on {@link BezierConnection}. */
  public interface CurveCostHolder {
    int morerailangle$paidTrackCost();

    void morerailangle$setPaidTrackCost(int cost);
  }

  public static Vec3 anchorCenter(BlockPos pos, BlockState state) {
    if (state.getBlock() instanceof SpatialTrackBlock) {
      return SpatialPlane.faceCenter(pos, state.getValue(SpatialTrackBlock.NORMAL));
    }
    return Vec3.atBottomCenterOf(pos);
  }

  public static Vec3 carrierNormal(BlockPos pos, BlockState state) {
    if (state.getBlock() instanceof SpatialTrackBlock) {
      return Vec3.atLowerCornerOf(state.getValue(SpatialTrackBlock.NORMAL).getNormal());
    }
    if (state.getBlock() instanceof ITrackBlock track) {
      return track.getUpNormal(null, pos, state).normalize();
    }
    return new Vec3(0, 1, 0);
  }

  public static boolean isCenterSmoothed(@Nullable TrackBlockEntity be) {
    if (be == null) {
      return false;
    }
    if (be instanceof NodeState state && state.morerailangle$isCenterSmoothed()) {
      return true;
    }
    Map<BlockPos, BezierConnection> conns = be.getConnections();
    if (conns.size() != 2) {
      return false;
    }
    BlockState blockState = be.getBlockState();
    if (!(blockState.getBlock() instanceof ITrackBlock)) {
      return false;
    }
    Vec3 center = anchorCenter(be.getBlockPos(), blockState);
    for (BezierConnection bc : conns.values()) {
      if (bc.starts.getFirst().distanceToSqr(center) >= 1e-4) {
        return false;
      }
    }
    return true;
  }

  /**
   * Returns true if {@code SpatialTrackSmoothing} owns smoothing for {@code be}. Pure vanilla 2D
   * ground stock slopes return {@code false} so Create's {@code TrackBlockEntityTilt} runs
   * untouched.
   */
  public static boolean handles(@Nullable TrackBlockEntity be) {
    if (be == null) {
      return false;
    }
    if (be instanceof SpatialTrackBlockEntity
        || be instanceof RationalTrackBlockEntity
        || isCenterSmoothed(be)) {
      return true;
    }
    Level level = be.getLevel();
    for (BezierConnection bc : be.getConnections().values()) {
      if (SpatialCurves.isSpatial(bc) || TrackStyle.of(bc.getMaterial()).monorail()) {
        return true;
      }
      if (level != null) {
        BlockEntity peer = level.getBlockEntity(bc.getKey());
        if (peer instanceof SpatialTrackBlockEntity || peer instanceof RationalTrackBlockEntity) {
          return true;
        }
        if (peer instanceof TrackBlockEntity peerTrack
            && (isCenterSmoothed(peerTrack) || needs3dGroundSmoothing(level, peerTrack))) {
          return true;
        }
      }
    }
    return level != null && needs3dGroundSmoothing(level, be);
  }

  private static boolean needs3dGroundSmoothing(Level level, TrackBlockEntity be) {
    Map<BlockPos, BezierConnection> conns = be.getConnections();
    if (conns.size() != 2) {
      return false;
    }
    BlockState state = be.getBlockState();
    if (!(state.getBlock() instanceof ITrackBlock track)) {
      return false;
    }
    List<Vec3> axes = track.getTrackAxes(level, be.getBlockPos(), state);
    if (axes.size() != 1) {
      return false;
    }
    Vec3 rawAxis = axes.getFirst();
    if (rawAxis.lengthSqr() < 1e-12 || Math.abs(rawAxis.y) > 1e-6) {
      return false;
    }
    List<Map.Entry<BlockPos, BezierConnection>> entries = new ArrayList<>(conns.entrySet());
    BlockPos peerPos1 = entries.get(0).getKey();
    BlockPos peerPos2 = entries.get(1).getKey();
    BezierConnection bc1 = entries.get(0).getValue();
    BezierConnection bc2 = entries.get(1).getValue();
    if (!(level.getBlockEntity(peerPos1) instanceof TrackBlockEntity peer1)
        || !(level.getBlockEntity(peerPos2) instanceof TrackBlockEntity peer2)) {
      return false;
    }
    Vec3 center = anchorCenter(be.getBlockPos(), state);
    Vec3 up = carrierNormal(be.getBlockPos(), state).normalize();
    if (!isOutOfPlane(center, up, peer1) || !isOutOfPlane(center, up, peer2)) {
      return false;
    }
    Vec3 c1 = anchorCenter(peerPos1, peer1.getBlockState());
    Vec3 c2 = anchorCenter(peerPos2, peer2.getBlockState());
    if ((c1.y - center.y) * (c2.y - center.y) > -1e-6) {
      return true;
    }
    Vec3 uLane = new Vec3(rawAxis.x, 0.0, rawAxis.z).normalize();
    Vec3[] peerCenters = {c1, c2};
    BezierConnection[] curves = {bc1, bc2};
    for (int i = 0; i < 2; i++) {
      Vec3 horizChord = new Vec3(peerCenters[i].x - center.x, 0.0, peerCenters[i].z - center.z);
      if (horizChord.subtract(uLane.scale(horizChord.dot(uLane))).lengthSqr() > 1e-3) {
        return true;
      }
      Vec3 farAxis = curves[i].axes.getSecond();
      Vec3 horizFar = new Vec3(farAxis.x, 0.0, farAxis.z);
      if (horizFar.lengthSqr() > 1e-12 && Math.abs(horizFar.normalize().dot(uLane)) < 0.999) {
        return true;
      }
    }
    return false;
  }

  public static boolean canSmoothNode(Level level, TrackBlockEntity be) {
    if (level == null || level.isClientSide || level instanceof SchematicLevel) {
      return false;
    }
    if (be.boundLocation != null) {
      return false;
    }
    BlockPos pos = be.getBlockPos();
    BlockState state = be.getBlockState();
    if (!(state.getBlock() instanceof ITrackBlock track)) {
      return false;
    }
    List<Vec3> axes = track.getTrackAxes(level, pos, state);
    if (axes.size() != 1) {
      return false;
    }
    Vec3 rawAxis = axes.getFirst();
    if (rawAxis.lengthSqr() < 1e-12) {
      return false;
    }
    // Reject native 2D ascending track blockstates (only flat in-plane carriers participate).
    if (!(state.getBlock() instanceof SpatialTrackBlock) && Math.abs(rawAxis.y) > 1e-6) {
      return false;
    }
    if (be instanceof CarrierTrackNode carrier && !carrier.straightLinks().isEmpty()) {
      return false;
    }

    Map<BlockPos, BezierConnection> conns = be.getConnections();
    if (conns.size() != 2) {
      return false;
    }
    List<Map.Entry<BlockPos, BezierConnection>> entries = new ArrayList<>(conns.entrySet());
    BlockPos peerPos1 = entries.get(0).getKey();
    BlockPos peerPos2 = entries.get(1).getKey();
    BezierConnection bc1 = entries.get(0).getValue();
    BezierConnection bc2 = entries.get(1).getValue();
    if (peerPos1.equals(pos) || peerPos2.equals(pos) || peerPos1.equals(peerPos2)) {
      return false;
    }
    if (!(level.getBlockEntity(peerPos1) instanceof TrackBlockEntity peer1)
        || !(level.getBlockEntity(peerPos2) instanceof TrackBlockEntity peer2)) {
      return false;
    }
    if (!peer1.getConnections().containsKey(pos) || !peer2.getConnections().containsKey(pos)) {
      return false;
    }

    // Check unbound status only after verifying topology so non-candidate nodes stay cheap.
    if (be instanceof SpatialTrackBlockEntity sbe) {
      if (SpatialTrackPlacement.spatialBound(level, pos, sbe.carrierFace())) {
        return false;
      }
    } else if (TrackOverlay.bound(level, pos)) {
      return false;
    }

    // Stock-lane anchors must not have adjacent straight track neighbors on either port.
    boolean isRational =
        (be instanceof SpatialTrackBlockEntity sbe && sbe.hasRationalLane())
            || (be instanceof RationalTrackBlockEntity rbe
                && rbe.lanes().keySet().iterator().next().rational() != null);
    Vec3 center = anchorCenter(pos, state);
    Vec3 up = carrierNormal(pos, state).normalize();
    if (!isRational) {
      int maxSelf = isCenterSmoothed(be) ? 0 : 1;
      for (int sign : new int[] {-1, 1}) {
        Vec3 port = SpatialPlane.snapNearGrid(center.add(rawAxis.scale(sign * 0.5)));
        TrackNodeLocation portLoc = SpatialPlane.nodeLocation(port).in(level);
        if (ITrackBlock.walkConnectedTracks(level, portLoc, true).size() > maxSelf) {
          return false;
        }
      }
    }

    // Verify opposite original exit directions along the node's single lane axis.
    Vec3 unitLane = rawAxis.normalize();
    Vec3 orig1 = originalExitAxis(be, peerPos1, bc1);
    Vec3 orig2 = originalExitAxis(be, peerPos2, bc2);
    double d1 = orig1.dot(unitLane);
    double d2 = orig2.dot(unitLane);
    if (Math.abs(d1) < AXIS_ALIGN_DOT_MIN || Math.abs(d2) < AXIS_ALIGN_DOT_MIN) {
      return false;
    }
    if ((d1 > 0.0) == (d2 > 0.0)) {
      return false;
    }

    // Out-of-plane continuation rule: if either peer lies in B's plane with the same normal,
    // B remains flat so flat continuations never bend an incoming slope.
    return isOutOfPlane(center, up, peer1) && isOutOfPlane(center, up, peer2);
  }

  private static boolean isOutOfPlane(Vec3 centerB, Vec3 normalB, TrackBlockEntity peer) {
    BlockState peerState = peer.getBlockState();
    Vec3 centerP = anchorCenter(peer.getBlockPos(), peerState);
    Vec3 normalP = carrierNormal(peer.getBlockPos(), peerState).normalize();
    return normalP.distanceToSqr(normalB) > 1e-6
        || Math.abs(centerP.subtract(centerB).dot(normalB)) > 1e-4;
  }

  private static Vec3 originalExitAxis(TrackBlockEntity be, BlockPos peerPos, BezierConnection bc) {
    if (be instanceof NodeState ns) {
      Vec3 stored = ns.morerailangle$smoothSigns().get(peerPos);
      if (stored != null && stored.lengthSqr() > 1e-12) {
        return stored.normalize();
      }
    }
    if (!isCenterSmoothed(be)
        && be.isTilted()
        && SpatialCurves.isWorldUp(carrierNormal(be.getBlockPos(), be.getBlockState()))) {
      Vec3 raw = bc.axes.getFirst();
      Vec3 horiz = new Vec3(raw.x, 0.0, raw.z);
      if (horiz.lengthSqr() > 1e-12) {
        return horiz.normalize();
      }
    }
    return bc.axes.getFirst().normalize();
  }

  /**
   * Computes Fritsch-Carlson monotone weighted harmonic mean twist rates (rad/block) at each node
   * so consecutive twisted spans share continuous C1 roll angular velocity with zero overshoot.
   */
  public static double[] computeNodeTwistRates(
      double[] arcLengths, double[] totalTwists, boolean closedLoop) {
    int spanCount = arcLengths.length;
    int nodeCount = closedLoop ? spanCount : spanCount + 1;
    double[] omega = new double[nodeCount];
    if (spanCount == 0) {
      return omega;
    }
    double[] slopes = new double[spanCount];
    for (int e = 0; e < spanCount; e++) {
      slopes[e] = totalTwists[e] / Math.max(arcLengths[e], 1e-12);
    }
    int start = closedLoop ? 0 : 1;
    int end = closedLoop ? spanCount : spanCount;
    for (int i = start; i < end; i++) {
      int prev = (i - 1 + spanCount) % spanCount;
      double d0 = slopes[prev];
      double d1 = slopes[i];
      if (d0 * d1 <= 1e-18) {
        omega[i] = 0.0;
        continue;
      }
      double l0 = Math.max(arcLengths[prev], 1e-12);
      double l1 = Math.max(arcLengths[i], 1e-12);
      double w1 = 2.0 * l1 + l0;
      double w2 = l1 + 2.0 * l0;
      omega[i] = (w1 + w2) / (w1 / d0 + w2 / d1);
    }
    for (int e = 0; e < spanCount; e++) {
      int next = closedLoop ? (e + 1) % spanCount : e + 1;
      double d = slopes[e];
      if (Math.abs(d) < 1e-12) {
        omega[e] = 0.0;
        omega[next] = 0.0;
        continue;
      }
      double alpha = omega[e] / d;
      double beta = omega[next] / d;
      double sq = alpha * alpha + beta * beta;
      if (sq > 9.0) {
        double tau = 3.0 / Math.sqrt(sq);
        omega[e] *= tau;
        omega[next] *= tau;
      }
    }
    return omega;
  }

  /**
   * Pure-math canonical G2 cubic Bezier tangent relaxation along a chain or closed loop of points.
   * For open chains, {@code fixedStartTangent} points forward from {@code points.getFirst()} toward
   * {@code points.get(1)}, and {@code fixedEndTangent} points forward at {@code points.getLast()}
   * (so the curve's inward axis at the end is {@code -fixedEndTangent}).
   */
  public static List<Vec3> relaxChainTangents(
      List<Vec3> points,
      @Nullable Vec3 fixedStartTangent,
      @Nullable Vec3 fixedEndTangent,
      boolean closedLoop) {
    int count = points.size();
    if (count < 2) {
      return List.of();
    }
    if (closedLoop) {
      if (count < 3) {
        return new ArrayList<>(points);
      }
      return relaxClosedLoop(points);
    }
    if (count == 2) {
      Vec3 chord = points.get(1).subtract(points.get(0)).normalize();
      return List.of(
          fixedStartTangent != null ? fixedStartTangent.normalize() : chord,
          fixedEndTangent != null ? fixedEndTangent.normalize() : chord);
    }

    Vec3 startDir =
        fixedStartTangent != null
            ? fixedStartTangent.normalize()
            : points.get(1).subtract(points.get(0)).normalize();
    Vec3 endDir =
        fixedEndTangent != null
            ? fixedEndTangent.normalize()
            : points.get(count - 1).subtract(points.get(count - 2)).normalize();

    boolean reverse =
        SpatialCurves.compareEndpoints(points.getFirst(), startDir, points.getLast(), endDir) > 0;
    Vec3[] p = new Vec3[count];
    for (int i = 0; i < count; i++) {
      p[i] = reverse ? points.get(count - 1 - i) : points.get(i);
    }
    Vec3 t0 = reverse ? endDir.scale(-1.0) : startDir;
    Vec3 tN = reverse ? startDir.scale(-1.0) : endDir;

    Vec3[] t = new Vec3[count];
    t[0] = t0;
    t[count - 1] = tN;
    for (int i = 1; i < count - 1; i++) {
      Vec3 uIn = safeNormalize(p[i].subtract(p[i - 1]), t0);
      Vec3 uOut = safeNormalize(p[i + 1].subtract(p[i]), uIn);
      t[i] = safeNormalize(uIn.add(uOut), uOut);
    }

    double[] h = new double[count - 1];
    Vec3[] nextT = new Vec3[count];
    nextT[0] = t0;
    nextT[count - 1] = tN;
    for (int sweep = 0; sweep < RELAX_SWEEPS; sweep++) {
      for (int e = 0; e < count - 1; e++) {
        h[e] =
            Math.max(
                MIN_HANDLE_LENGTH,
                SpatialCurveHandles.fitSpatial(p[e], p[e + 1], t[e], t[e + 1].scale(-1.0))
                    .handleLength());
      }
      for (int i = 1; i < count - 1; i++) {
        nextT[i] =
            relaxedNodeTangent(p[i - 1], p[i], p[i + 1], t[i - 1], t[i], t[i + 1], h[i - 1], h[i]);
      }
      System.arraycopy(nextT, 1, t, 1, count - 2);
    }

    List<Vec3> out = new ArrayList<>(count);
    if (reverse) {
      for (int i = count - 1; i >= 0; i--) {
        out.add(t[i].scale(-1.0));
      }
    } else {
      Collections.addAll(out, t);
    }
    return out;
  }

  private static List<Vec3> relaxClosedLoop(List<Vec3> points) {
    int m = points.size();
    int startIdx = 0;
    for (int i = 1; i < m; i++) {
      if (SpatialCurves.compareEndpoints(points.get(i), Vec3.ZERO, points.get(startIdx), Vec3.ZERO)
          < 0) {
        startIdx = i;
      }
    }
    Vec3 nextP = points.get((startIdx + 1) % m);
    Vec3 prevP = points.get((startIdx - 1 + m) % m);
    boolean reverse = SpatialCurves.compareEndpoints(prevP, Vec3.ZERO, nextP, Vec3.ZERO) < 0;

    Vec3[] p = new Vec3[m];
    for (int i = 0; i < m; i++) {
      int src = reverse ? (startIdx - i + m) % m : (startIdx + i) % m;
      p[i] = points.get(src);
    }
    Vec3[] t = new Vec3[m];
    for (int i = 0; i < m; i++) {
      Vec3 prev = p[(i - 1 + m) % m];
      Vec3 next = p[(i + 1) % m];
      Vec3 uIn = safeNormalize(p[i].subtract(prev), new Vec3(1, 0, 0));
      Vec3 uOut = safeNormalize(next.subtract(p[i]), uIn);
      t[i] = safeNormalize(uIn.add(uOut), uOut);
    }

    double[] h = new double[m];
    Vec3[] nextT = new Vec3[m];
    for (int sweep = 0; sweep < RELAX_SWEEPS; sweep++) {
      for (int e = 0; e < m; e++) {
        int en = (e + 1) % m;
        h[e] =
            Math.max(
                MIN_HANDLE_LENGTH,
                SpatialCurveHandles.fitSpatial(p[e], p[en], t[e], t[en].scale(-1.0))
                    .handleLength());
      }
      for (int i = 0; i < m; i++) {
        int ip = (i - 1 + m) % m;
        int in = (i + 1) % m;
        nextT[i] = relaxedNodeTangent(p[ip], p[i], p[in], t[ip], t[i], t[in], h[ip], h[i]);
      }
      System.arraycopy(nextT, 0, t, 0, m);
    }

    Vec3[] restored = new Vec3[m];
    for (int i = 0; i < m; i++) {
      int dst = reverse ? (startIdx - i + m) % m : (startIdx + i) % m;
      restored[dst] = reverse ? t[i].scale(-1.0) : t[i];
    }
    return List.of(restored);
  }

  /**
   * Computes the G2 curvature-matching unit tangent at {@code b} between spans {@code a->b} (handle
   * {@code hIn}) and {@code b->c} (handle {@code hOut}) with current tangents held fixed.
   */
  private static Vec3 relaxedNodeTangent(
      Vec3 a, Vec3 b, Vec3 c, Vec3 tA, Vec3 tB, Vec3 tC, double hIn, double hOut) {
    Vec3 c0In = a.add(tA.scale(hIn));
    Vec3 c1Out = c.subtract(tC.scale(hOut));
    double wIn = 1.0 / (hIn * hIn);
    double wOut = 1.0 / (hOut * hOut);
    Vec3 rhs = c1Out.subtract(b).scale(wOut).subtract(c0In.subtract(b).scale(wIn));
    if (rhs.lengthSqr() < 1e-14) {
      return tB;
    }
    Vec3 cand = rhs.normalize();
    Vec3 uIn = safeNormalize(b.subtract(a), tB);
    Vec3 uOut = safeNormalize(c.subtract(b), tB);
    if (cand.dot(uIn) <= CHORD_DOT_GUARD || cand.dot(uOut) <= CHORD_DOT_GUARD) {
      return tB;
    }
    return cand;
  }

  public static void tryApplySmoothing(TrackBlockEntity seed) {
    if (Boolean.TRUE.equals(RUNNING.get()) || seed == null) {
      return;
    }
    Level level = seed.getLevel();
    if (level == null || level.isClientSide || level instanceof SchematicLevel) {
      return;
    }
    RUNNING.set(Boolean.TRUE);
    try {
      applySmoothingInternal(level, seed);
    } finally {
      RUNNING.set(Boolean.FALSE);
    }
  }

  private static void applySmoothingInternal(Level level, TrackBlockEntity seed) {
    TrackBlockEntity startInterior = null;
    if (canSmoothNode(level, seed)) {
      startInterior = seed;
    } else {
      for (BlockPos peerPos : seed.getConnections().keySet()) {
        if (level.getBlockEntity(peerPos) instanceof TrackBlockEntity peer
            && canSmoothNode(level, peer)) {
          startInterior = peer;
          break;
        }
      }
    }
    if (startInterior == null) {
      return;
    }

    List<BlockPos> peerKeys = new ArrayList<>(startInterior.getConnections().keySet());
    List<TrackBlockEntity> backward = new ArrayList<>();
    List<TrackBlockEntity> forward = new ArrayList<>();
    Set<BlockPos> visited = new LinkedHashSet<>();
    visited.add(startInterior.getBlockPos());

    boolean closedLoop = walkDirection(level, startInterior, peerKeys.get(0), backward, visited);
    if (!closedLoop) {
      closedLoop = walkDirection(level, startInterior, peerKeys.get(1), forward, visited);
    }

    List<TrackBlockEntity> chain = new ArrayList<>();
    if (closedLoop) {
      chain.add(startInterior);
      chain.addAll(backward);
    } else {
      for (int i = backward.size() - 1; i >= 0; i--) {
        chain.add(backward.get(i));
      }
      chain.add(startInterior);
      chain.addAll(forward);
    }

    int count = chain.size();
    int spanCount = closedLoop ? count : count - 1;
    if (spanCount < 2) {
      return;
    }

    List<Vec3> points = new ArrayList<>(count);
    boolean[] isInterior = new boolean[count];
    for (int i = 0; i < count; i++) {
      TrackBlockEntity be = chain.get(i);
      isInterior[i] = closedLoop || (i > 0 && i < count - 1);
      if (isInterior[i]) {
        points.add(anchorCenter(be.getBlockPos(), be.getBlockState()));
      } else {
        int adjIdx = i == 0 ? 1 : count - 2;
        BezierConnection bc = be.getConnections().get(chain.get(adjIdx).getBlockPos());
        if (bc == null) {
          return;
        }
        points.add(bc.starts.getFirst());
      }
    }

    Vec3 fixedStartT = null;
    Vec3 fixedStartN = null;
    Vec3 fixedEndT = null;
    Vec3 fixedEndN = null;
    if (!closedLoop) {
      TrackBlockEntity first = chain.getFirst();
      BezierConnection firstBc = first.getConnections().get(chain.get(1).getBlockPos());
      if (firstBc == null) {
        return;
      }
      fixedStartT = firstBc.axes.getFirst().normalize();
      fixedStartN = firstBc.normals.getFirst().normalize();

      TrackBlockEntity last = chain.getLast();
      BezierConnection lastBc = last.getConnections().get(chain.get(count - 2).getBlockPos());
      if (lastBc == null) {
        return;
      }
      // Inward axis at last points back toward chain[count-2]; forward tangent is its negation.
      fixedEndT = lastBc.axes.getFirst().normalize().scale(-1.0);
      fixedEndN = lastBc.normals.getFirst().normalize();
    }

    List<Vec3> tangents = relaxChainTangents(points, fixedStartT, fixedEndT, closedLoop);
    if (tangents.size() != count) {
      return;
    }

    // Skip single-interior flat-valley/crest UP case when relaxed tangent matches the flat lane.
    if (!closedLoop && count == 3) {
      TrackBlockEntity mid = chain.get(1);
      Vec3 midUp = carrierNormal(mid.getBlockPos(), mid.getBlockState()).normalize();
      Vec3 tMid = tangents.get(1);
      if (SpatialCurves.isWorldUp(midUp) && Math.abs(tMid.y) < 1e-5) {
        ITrackBlock midTrack = (ITrackBlock) mid.getBlockState().getBlock();
        Vec3 uLane =
            midTrack.getTrackAxes(level, mid.getBlockPos(), mid.getBlockState()).getFirst();
        if (Math.abs(tMid.dot(uLane.normalize())) > 1.0 - 1e-4) {
          return;
        }
      }
    }

    Vec3[] normals = new Vec3[count];
    Vec3 prevNormal = fixedStartN;
    for (int i = 0; i < count; i++) {
      if (!isInterior[i]) {
        normals[i] = i == 0 ? fixedStartN : fixedEndN;
        prevNormal = normals[i];
      } else {
        TrackBlockEntity be = chain.get(i);
        Vec3 carrierUp = carrierNormal(be.getBlockPos(), be.getBlockState()).normalize();
        normals[i] = projectOrthogonal(carrierUp, tangents.get(i), prevNormal);
        prevNormal = normals[i];
      }
    }

    // Validate minimum curvature radius on every span before mutating world state.
    BezierConnection[] oldCurves = new BezierConnection[spanCount];
    double[] arcLengths = new double[spanCount];
    double[] totalTwists = new double[spanCount];
    Vec3[] spanA0 = new Vec3[spanCount];
    Vec3[] spanA1 = new Vec3[spanCount];
    boolean changed = false;
    for (int e = 0; e < spanCount; e++) {
      int next = closedLoop ? (e + 1) % count : e + 1;
      TrackBlockEntity a = chain.get(e);
      TrackBlockEntity b = chain.get(next);
      BezierConnection oldBc = a.getConnections().get(b.getBlockPos());
      if (oldBc == null) {
        return;
      }
      oldCurves[e] = oldBc;
      Vec3 p0 = points.get(e);
      Vec3 p1 = points.get(next);
      Vec3 a0 = tangents.get(e);
      Vec3 a1 = tangents.get(next).scale(-1.0);
      spanA0[e] = a0;
      spanA1[e] = a1;
      double h = SpatialCurveHandles.fitSpatial(p0, p1, a0, a1).handleLength();
      if (SpatialCurves.minimumRadius(p0, p1, a0, a1, h, 32) < MIN_SMOOTHED_RADIUS) {
        return;
      }
      int estSeg = SpatialCurves.estimateSegmentCount(p0, p1, a0, a1, h);
      SpatialCurves.CurveMetrics metrics =
          SpatialCurves.metrics(p0, p1, a0, a1, normals[e], normals[next], h, estSeg);
      arcLengths[e] = metrics.totalArc();
      totalTwists[e] = metrics.totalTwist();
      if (oldBc.starts.getFirst().distanceToSqr(p0) > CHANGE_EPSILON_SQ
          || oldBc.starts.getSecond().distanceToSqr(p1) > CHANGE_EPSILON_SQ
          || oldBc.axes.getFirst().distanceToSqr(a0) > CHANGE_EPSILON_SQ
          || oldBc.axes.getSecond().distanceToSqr(a1) > CHANGE_EPSILON_SQ
          || oldBc.normals.getFirst().distanceToSqr(normals[e]) > CHANGE_EPSILON_SQ
          || oldBc.normals.getSecond().distanceToSqr(normals[next]) > CHANGE_EPSILON_SQ) {
        changed = true;
      }
    }
    double[] nodeTwistRates = computeNodeTwistRates(arcLengths, totalTwists, closedLoop);
    for (int e = 0; e < spanCount; e++) {
      int next = closedLoop ? (e + 1) % count : e + 1;
      BezierConnection oldBc = oldCurves[e];
      if (Math.abs(SpatialCurves.twistRateFirst(oldBc) - nodeTwistRates[e]) > 1e-6
          || Math.abs(SpatialCurves.twistRateSecond(oldBc) - nodeTwistRates[next]) > 1e-6) {
        changed = true;
      }
    }
    for (int i = 0; i < count; i++) {
      if (isInterior[i]
          && !(chain.get(i) instanceof NodeState ns && ns.morerailangle$isCenterSmoothed())) {
        changed = true;
      }
    }
    if (!changed) {
      return;
    }

    // Record original exit axes before mutating any interior node that isn't already smoothed.
    for (int i = 0; i < count; i++) {
      if (!isInterior[i]) {
        continue;
      }
      TrackBlockEntity be = chain.get(i);
      if (be instanceof NodeState ns && !ns.morerailangle$isCenterSmoothed()) {
        Map<BlockPos, Vec3> signs = ns.morerailangle$smoothSigns();
        if (signs.isEmpty()) {
          be.getConnections()
              .forEach((peer, bc) -> signs.put(peer.immutable(), originalExitAxis(be, peer, bc)));
        }
      }
    }

    // Remove existing graph edges and fake tracks before moving curve endpoints to centers.
    for (TrackBlockEntity be : chain) {
      TrackPropagator.onRailRemoved(level, be.getBlockPos(), be.getBlockState());
    }
    for (int e = 0; e < spanCount; e++) {
      int next = closedLoop ? (e + 1) % count : e + 1;
      BezierConnection oldBc = oldCurves[e];
      if (oldBc.isPrimary()) {
        chain.get(e).manageFakeTracksAlong(oldBc, true);
      } else {
        BezierConnection primary = chain.get(next).getConnections().get(chain.get(e).getBlockPos());
        if (primary != null) {
          chain.get(next).manageFakeTracksAlong(primary, true);
        }
      }
    }

    // Write rebuilt curves preserving primary end, girder flag, material, and paid item cost.
    for (int e = 0; e < spanCount; e++) {
      int next = closedLoop ? (e + 1) % count : e + 1;
      TrackBlockEntity a = chain.get(e);
      TrackBlockEntity b = chain.get(next);
      BezierConnection oldBc = oldCurves[e];
      int paid = paidCost(oldBc);
      if (paid < 0) {
        paid = oldBc.getTrackItemCost();
      }
      Vec3 p0 = points.get(e);
      Vec3 p1 = points.get(next);
      Vec3 a0 = spanA0[e];
      Vec3 a1 = spanA1[e];
      Vec3 n0 = normals[e];
      Vec3 n1 = normals[next];
      if (oldBc.isPrimary()) {
        BezierConnection bcAB =
            new BezierConnection(
                Couple.create(a.getBlockPos(), b.getBlockPos()),
                Couple.create(p0, p1),
                Couple.create(a0, a1),
                Couple.create(n0, n1),
                true,
                oldBc.hasGirder,
                oldBc.getMaterial());
        setPaidCost(bcAB, paid);
        SpatialCurves.setTwistRates(bcAB, nodeTwistRates[e], nodeTwistRates[next]);
        a.getConnections().put(b.getBlockPos(), bcAB);
        b.getConnections().put(a.getBlockPos(), bcAB.secondary());
      } else {
        BezierConnection bcBA =
            new BezierConnection(
                Couple.create(b.getBlockPos(), a.getBlockPos()),
                Couple.create(p1, p0),
                Couple.create(a1, a0),
                Couple.create(n1, n0),
                true,
                oldBc.hasGirder,
                oldBc.getMaterial());
        setPaidCost(bcBA, paid);
        SpatialCurves.setTwistRates(bcBA, nodeTwistRates[next], nodeTwistRates[e]);
        b.getConnections().put(a.getBlockPos(), bcBA);
        a.getConnections().put(b.getBlockPos(), bcBA.secondary());
      }
    }

    for (int i = 0; i < count; i++) {
      TrackBlockEntity be = chain.get(i);
      if (isInterior[i]) {
        if (be instanceof NodeState ns) {
          ns.morerailangle$setCenterSmoothed(true);
        }
        double pitchDeg = Math.toDegrees(Math.asin(Math.clamp(tangents.get(i).y, -1.0, 1.0)));
        be.tilt.smoothingAngle = Optional.of(pitchDeg);
      }
      be.setChanged();
      be.notifyUpdate();
    }

    for (TrackBlockEntity be : chain) {
      TrackPropagator.onRailAdded(level, be.getBlockPos(), be.getBlockState());
    }
    for (int e = 0; e < spanCount; e++) {
      int next = closedLoop ? (e + 1) % count : e + 1;
      BezierConnection bc = chain.get(e).getConnections().get(chain.get(next).getBlockPos());
      if (bc != null && bc.isPrimary()) {
        chain.get(e).manageFakeTracksAlong(bc, false);
      } else {
        BezierConnection rev = chain.get(next).getConnections().get(chain.get(e).getBlockPos());
        if (rev != null && rev.isPrimary()) {
          chain.get(next).manageFakeTracksAlong(rev, false);
        }
      }
    }
  }

  private static boolean walkDirection(
      Level level,
      TrackBlockEntity start,
      BlockPos firstStep,
      List<TrackBlockEntity> out,
      Set<BlockPos> visited) {
    TrackBlockEntity prev = start;
    BlockPos currPos = firstStep;
    for (int step = 0; step < MAX_INTERIOR_PER_SIDE; step++) {
      if (currPos.equals(start.getBlockPos()) && out.size() >= 2) {
        return true;
      }
      if (!visited.add(currPos)) {
        return false;
      }
      if (!(level.getBlockEntity(currPos) instanceof TrackBlockEntity curr)) {
        return false;
      }
      out.add(curr);
      if (!canSmoothNode(level, curr)) {
        return false;
      }
      BlockPos nextPos = null;
      for (BlockPos candidate : curr.getConnections().keySet()) {
        if (!candidate.equals(prev.getBlockPos())) {
          nextPos = candidate;
          break;
        }
      }
      if (nextPos == null) {
        return false;
      }
      prev = curr;
      currPos = nextPos;
    }
    return false;
  }

  public static void undoSmoothing(TrackBlockEntity be) {
    if (Boolean.TRUE.equals(RUNNING.get()) || be == null) {
      return;
    }
    Level level = be.getLevel();
    if (level == null || level.isClientSide || level instanceof SchematicLevel) {
      return;
    }
    if (be.getConnections().size() == 2 && canSmoothNode(level, be)) {
      return;
    }
    RUNNING.set(Boolean.TRUE);
    List<TrackBlockEntity> survivingSmoothedPeers = new ArrayList<>();
    try {
      Set<TrackBlockEntity> affected = new LinkedHashSet<>();
      affected.add(be);
      List<Map.Entry<BlockPos, BezierConnection>> remaining =
          new ArrayList<>(be.getConnections().entrySet());
      for (var entry : remaining) {
        if (level.getBlockEntity(entry.getKey()) instanceof TrackBlockEntity peer) {
          affected.add(peer);
        }
      }

      for (TrackBlockEntity node : affected) {
        TrackPropagator.onRailRemoved(level, node.getBlockPos(), node.getBlockState());
      }
      for (var entry : remaining) {
        BezierConnection oldBc = entry.getValue();
        if (oldBc.isPrimary()) {
          be.manageFakeTracksAlong(oldBc, true);
        } else if (level.getBlockEntity(entry.getKey()) instanceof TrackBlockEntity peer) {
          BezierConnection primary = peer.getConnections().get(be.getBlockPos());
          if (primary != null) {
            peer.manageFakeTracksAlong(primary, true);
          }
        }
      }

      Map<BlockPos, Vec3> storedSigns =
          be instanceof NodeState ns
              ? new LinkedHashMap<>(ns.morerailangle$smoothSigns())
              : Map.of();
      if (be instanceof NodeState ns) {
        ns.morerailangle$setCenterSmoothed(false);
        ns.morerailangle$smoothSigns().clear();
      }
      be.tilt.smoothingAngle = Optional.empty();

      BlockPos pos = be.getBlockPos();
      BlockState state = be.getBlockState();
      ITrackBlock track = state.getBlock() instanceof ITrackBlock t ? t : null;
      Vec3 flatNormal = carrierNormal(pos, state).normalize();

      for (var entry : remaining) {
        BlockPos peerPos = entry.getKey();
        BezierConnection oldBc = entry.getValue();
        if (!(level.getBlockEntity(peerPos) instanceof TrackBlockEntity peer)) {
          continue;
        }
        boolean peerSmoothed = isCenterSmoothed(peer);
        Vec3 origExit = storedSigns.get(peerPos);
        if (origExit == null || origExit.lengthSqr() < 1e-12) {
          if (track != null) {
            List<Vec3> axes = track.getTrackAxes(level, pos, state);
            if (!axes.isEmpty()) {
              Vec3 unit = axes.getFirst().normalize();
              origExit = oldBc.axes.getFirst().dot(unit) >= 0 ? unit : unit.scale(-1.0);
            }
          }
          if (origExit == null) {
            origExit = oldBc.axes.getFirst().normalize();
          }
        } else {
          origExit = origExit.normalize();
        }
        Vec3 flatPort =
            track != null
                ? track.getCurveStart(level, pos, state, origExit)
                : anchorCenter(pos, state).add(origExit.scale(0.5));
        int newPaid = peerSmoothed ? paidCost(oldBc) : -1;

        Vec3 peerStart = oldBc.starts.getSecond();
        Vec3 peerAxis = oldBc.axes.getSecond();
        Vec3 peerNormal = oldBc.normals.getSecond();
        if (oldBc.isPrimary()) {
          BezierConnection restored =
              new BezierConnection(
                  Couple.create(pos, peerPos),
                  Couple.create(flatPort, peerStart),
                  Couple.create(origExit, peerAxis),
                  Couple.create(flatNormal, peerNormal),
                  true,
                  oldBc.hasGirder,
                  oldBc.getMaterial());
          setPaidCost(restored, newPaid);
          be.getConnections().put(peerPos, restored);
          peer.getConnections().put(pos, restored.secondary());
        } else {
          BezierConnection restored =
              new BezierConnection(
                  Couple.create(peerPos, pos),
                  Couple.create(peerStart, flatPort),
                  Couple.create(peerAxis, origExit),
                  Couple.create(peerNormal, flatNormal),
                  true,
                  oldBc.hasGirder,
                  oldBc.getMaterial());
          setPaidCost(restored, newPaid);
          peer.getConnections().put(pos, restored);
          be.getConnections().put(peerPos, restored.secondary());
        }
        if (peerSmoothed) {
          survivingSmoothedPeers.add(peer);
        }
      }

      for (TrackBlockEntity node : affected) {
        node.setChanged();
        node.notifyUpdate();
      }
      for (TrackBlockEntity node : affected) {
        TrackPropagator.onRailAdded(level, node.getBlockPos(), node.getBlockState());
      }
      for (var entry : be.getConnections().entrySet()) {
        BezierConnection bc = entry.getValue();
        if (bc.isPrimary()) {
          be.manageFakeTracksAlong(bc, false);
        } else if (level.getBlockEntity(entry.getKey()) instanceof TrackBlockEntity peer) {
          BezierConnection primary = peer.getConnections().get(pos);
          if (primary != null && primary.isPrimary()) {
            peer.manageFakeTracksAlong(primary, false);
          }
        }
      }
    } finally {
      RUNNING.set(Boolean.FALSE);
    }

    for (TrackBlockEntity peer : survivingSmoothedPeers) {
      tryApplySmoothing(peer);
    }
  }

  /** Returns untagged center-node discovery for a center-smoothed anchor. */
  public static Collection<DiscoveredLocation> getSmoothedConnected(
      TrackBlockEntity be,
      Vec3 center,
      Vec3 up,
      ResourceKey<Level> dimension,
      boolean linear,
      @Nullable TrackNodeLocation connectedTo) {
    Collection<DiscoveredLocation> result = new ArrayList<>();
    Vec3 snapped = SpatialPlane.snapNearGrid(center);
    int yOff = SpatialPlane.yOffsetPixels(snapped);
    TrackMaterial mat = TrackMaterial.ANDESITE;
    if (be instanceof SpatialTrackBlockEntity sbe) {
      mat = sbe.getBaseMaterial();
    } else if (be instanceof RationalTrackBlockEntity rbe) {
      mat = rbe.getBaseMaterial();
    } else if (be.getBlockState().getBlock() instanceof TrackBlock tb) {
      mat = tb.getMaterial();
    }
    Vec3 nodeNormal =
        be.getConnections().isEmpty()
            ? up
            : be.getConnections().values().iterator().next().normals.getFirst();
    if (connectedTo == null) {
      result.add(
          new DiscoveredLocation(dimension, snapped)
              .forceNode()
              .withNormal(nodeNormal)
              .withYOffset(yOff)
              .materials(mat, mat));
      if (linear) {
        return result;
      }
    } else if (linear) {
      return result;
    }
    for (BezierConnection bc : be.getConnections().values()) {
      ITrackBlock.addToListIfConnected(
          connectedTo,
          result,
          (d, first) ->
              d == 1 ? Vec3.atLowerCornerOf(bc.bePositions.get(first)) : bc.starts.get(first),
          bc.normals::get,
          b -> dimension,
          bc::yOffsetAt,
          null,
          bc,
          (b, v) -> bc.getMaterial());
    }
    return result;
  }

  private static int paidCost(BezierConnection bc) {
    return bc instanceof CurveCostHolder holder ? holder.morerailangle$paidTrackCost() : -1;
  }

  private static void setPaidCost(BezierConnection bc, int cost) {
    if (bc instanceof CurveCostHolder holder) {
      holder.morerailangle$setPaidTrackCost(cost);
    }
  }

  private static Vec3 safeNormalize(Vec3 v, Vec3 fallback) {
    return v.lengthSqr() < 1e-14 ? fallback : v.normalize();
  }

  private static Vec3 projectOrthogonal(Vec3 candidate, Vec3 unitTangent, @Nullable Vec3 prev) {
    Vec3 ortho = candidate.subtract(unitTangent.scale(candidate.dot(unitTangent)));
    if (ortho.lengthSqr() < 1e-6 && prev != null) {
      ortho = prev.subtract(unitTangent.scale(prev.dot(unitTangent)));
    }
    if (ortho.lengthSqr() < 1e-6) {
      Vec3 fallback = Math.abs(unitTangent.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
      ortho = fallback.subtract(unitTangent.scale(fallback.dot(unitTangent)));
    }
    return ortho.normalize();
  }
}
