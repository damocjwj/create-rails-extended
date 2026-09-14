/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import com.damoc.morerailangle.mixin.PlacementInfoAccessor;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.trains.track.*;
import java.util.*;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/** Transient rational portions of Create's placement. Straight nodes have no Bezier connections. */
public final class RationalPlacementPlan {
  private final Map<BlockPos, Set<TrackLane>> overlays = new LinkedHashMap<>();

  private record RunKey(BlockPos origin, RationalAxis axis) {}

  private record NodeKey(BlockPos pos, RationalAxis axis) {}

  private final Map<RunKey, List<BlockPos>> runs = new LinkedHashMap<>();
  private final Map<NodeKey, Integer> addedDirections = new HashMap<>();
  private final Map<RunKey, List<BlockPos>> pavingRuns = new HashMap<>();
  private final BezierConnection curve;
  private TrackMaterial placementMaterial = TrackMaterial.ANDESITE;
  private int extraCost;
  private String failure = "rational_obstructed";

  public String failure() {
    return failure;
  }

  private record Link(BlockPos first, BlockPos second, RationalAxis axis) {}

  private final Set<Link> links = new LinkedHashSet<>();

  public static RationalPlacementPlan standalone(Level level, BlockPos pos, RationalAxis axis) {
    return standalone(level, pos, axis, TrackMaterial.ANDESITE);
  }

  public static RationalPlacementPlan standalone(
      Level level, BlockPos pos, RationalAxis axis, TrackMaterial material) {
    var plan = new RationalPlacementPlan(null);
    plan.placementMaterial = material;
    plan.overlays.put(pos, new LinkedHashSet<>(List.of(TrackLane.of(axis))));
    plan.captureCosts(level);
    return plan;
  }

  public TrackMaterial materialAt(Level level, BlockPos pos, TrackLane lane) {
    return TrackOverlay.lanes(level, pos).getOrDefault(lane, placementMaterial);
  }

  public void captureCosts(Level level) {
    extraCost = 0;
    links.clear();
    addedDirections.clear();
    pavingRuns.clear();
    overlays.forEach(
        (pos, axes) -> {
          if (!level.getBlockState(pos).canBeReplaced()) {
            // Read the existing lanes once per owner, not once per overlaid axis. This snapshot
            // belongs only to this capture; actual placement must read the world again.
            var present = TrackOverlay.lanes(level, pos);
            extraCost += (int) axes.stream().filter(a -> !present.containsKey(a)).count();
          } else extraCost += Math.max(0, axes.size() - 1);
        });
    for (var entry : overlays.entrySet())
      for (var lane : entry.getValue())
        for (int sign : new int[] {-1, 1}) {
          var pos = entry.getKey();
          var axis = lane.rational();
          if (axis == null) continue;
          var peer = axis.offset(pos, sign, pos.getY());
          boolean matching =
              overlays.getOrDefault(peer, Set.of()).contains(TrackLane.of(axis))
                  || TrackOverlay.lanes(level, peer).containsKey(TrackLane.of(axis));
          if (!matching) continue;
          BlockPos a = pos.compareTo(peer) < 0 ? pos : peer,
              b = pos.compareTo(peer) < 0 ? peer : pos;
          var link = new Link(a, b, axis);
          var be = RationalTrackBlock.getAnchor(level, a);
          if (be != null && be.straightLinks().containsKey(b)) continue;
          if (links.add(link)) {
            extraCost += axis.cost() - 1;
            int direction = Vec3.atLowerCornerOf(b.subtract(a)).dot(axis.vector()) < 0 ? 1 : 2;
            addedDirections.merge(new NodeKey(a, axis), direction, (x, y) -> x | y);
            // The peer grows in the opposite direction (negative = 1, positive = 2).
            addedDirections.merge(new NodeKey(b, axis), direction ^ 3, (x, y) -> x | y);
          }
        }
  }

  private List<BlockPos> pavingNodes(RunKey key) {
    // Resolve at most two runs, and only when paving is actually requested. Keep the original
    // ordered expansion, including old end neighbors, so TrackPaver visits exactly the same cells.
    return pavingRuns.computeIfAbsent(
        key,
        run -> {
          var nodes = new LinkedHashSet<>(runs.getOrDefault(run, List.of()));
          for (var link : links)
            if (link.axis == run.axis
                && (nodes.contains(link.first) || nodes.contains(link.second))) {
              nodes.add(link.first);
              nodes.add(link.second);
            }
          return List.copyOf(nodes);
        });
  }

  public RationalTrackGeometry.Span spanAt(Level level, BlockPos pos, RationalAxis axis) {
    int mask = RationalStraightLinks.mask(level, pos, axis);
    mask |= addedDirections.getOrDefault(new NodeKey(pos, axis), 0);
    return RationalTrackGeometry.span(axis, mask);
  }

  public void applyLinks(Level level, TrackMaterial material) {
    Set<BlockPos> changed = new LinkedHashSet<>();
    for (var link : links)
      RationalStraightLinks.connect(level, link.first, link.second, material, changed);
    RationalStraightLinks.flush(level, changed);
  }

  public int extraCost() {
    return extraCost;
  }

  private RationalPlacementPlan(BezierConnection curve) {
    this.curve = curve;
  }

  public static RationalPlacementPlan create(Level level, TrackPlacement.PlacementInfo info) {
    var a = (PlacementInfoAccessor) (Object) info;
    var plan = new RationalPlacementPlan(a.morerailangle$getCurve());
    plan.placementMaterial = info.trackMaterial;
    if (RationalAxis.fromDirection(a.morerailangle$getAxis1()) != null)
      plan.add(
          a.morerailangle$getPos1(),
          a.morerailangle$getAxis1(),
          RationalAxis.fromDirection(a.morerailangle$getAxis1()),
          a.morerailangle$getEnd1Extent() + (plan.curve != null ? 1 : 0));
    if (RationalAxis.fromDirection(a.morerailangle$getAxis2()) != null)
      plan.add(
          a.morerailangle$getPos2(),
          a.morerailangle$getAxis2(),
          RationalAxis.fromDirection(a.morerailangle$getAxis2()),
          a.morerailangle$getEnd2Extent() + (plan.curve != null ? 1 : 0));
    plan.stockOverlays(
        level,
        a.morerailangle$getPos1(),
        a.morerailangle$getAxis1(),
        a.morerailangle$getEnd1Extent() + (plan.curve != null ? 1 : 0));
    plan.stockOverlays(
        level,
        a.morerailangle$getPos2(),
        a.morerailangle$getAxis2(),
        a.morerailangle$getEnd2Extent() + (plan.curve != null ? 1 : 0));
    return plan;
  }

  private void stockOverlays(Level level, BlockPos start, Vec3 step, int count) {
    var lane = TrackLane.from(step);
    if (lane == null || lane.rational() != null) return;
    for (int i = 0; i < count; i++) {
      var pos = start.offset(BlockPos.containing(step.scale(i)));
      if (level.getBlockEntity(pos) instanceof RationalTrackBlockEntity
          || overlays.containsKey(pos))
        overlays.computeIfAbsent(pos, p -> new LinkedHashSet<>()).add(lane);
    }
  }

  private void add(BlockPos origin, Vec3 step, RationalAxis axis, int count) {
    var run = new ArrayList<BlockPos>();
    for (int i = 0; i < count; i++) {
      BlockPos pos = origin.offset(BlockPos.containing(step.scale(i)));
      overlays.computeIfAbsent(pos, p -> new LinkedHashSet<>()).add(TrackLane.of(axis));
      run.add(pos);
    }
    runs.put(new RunKey(origin, axis), run);
  }

  public boolean active() {
    return !overlays.isEmpty();
  }

  public boolean contains(BlockPos pos) {
    return overlays.containsKey(pos);
  }

  public boolean placeAt(Level level, BlockPos pos, TrackMaterial material) {
    return TrackOverlay.add(level, pos, overlays.get(pos), material);
  }

  public boolean validate(Level level) {
    for (var entry : overlays.entrySet()) {
      if (!TrackOverlay.supported(level, entry.getKey())) {
        failure =
            level.getBlockState(entry.getKey()).getBlock() instanceof ITrackBlock
                ? "rational_overlay_unsupported"
                : "rational_obstructed";
        return false;
      }
      var existing = TrackOverlay.lanes(level, entry.getKey());
      if (!existing.isEmpty()
          && entry.getValue().stream().anyMatch(a -> !existing.containsKey(a))
          && TrackOverlay.bound(level, entry.getKey())) {
        failure = "rational_bound_target";
        return false;
      }
    }
    for (var entry : overlays.entrySet())
      for (var lane : entry.getValue()) {
        var axis = lane.rational();
        if (axis != null
            && !RationalTrackGeometry.clearance(
                level,
                entry.getKey(),
                axis,
                RationalTrackGeometry.CORE_SPAN,
                TrackStyle.of(materialAt(level, entry.getKey(), lane)))) return false;
      }
    for (var link : links) {
      for (var pos : List.of(link.first, link.second)) {
        var peer = pos.equals(link.first) ? link.second : link.first;
        boolean positive = Vec3.atLowerCornerOf(peer.subtract(pos)).dot(link.axis.vector()) > 0;
        var span =
            new RationalTrackGeometry.Span(
                positive ? -RationalTrackGeometry.CORE_HALF_LENGTH : link.axis.length() / 2,
                positive ? link.axis.length() / 2 : -RationalTrackGeometry.CORE_HALF_LENGTH);
        if (!RationalTrackGeometry.clearance(
            level, pos, link.axis, span, TrackStyle.of(placementMaterial))) return false;
      }
    }
    if (curve != null) {
      for (boolean first : new boolean[] {true, false}) {
        BlockPos curvePos = curve.bePositions.get(first);
        // A straight edge and a turn may share their initial direction, as in Create.
        // The turn's short port does not move when the independent straight model grows.
        if (level.getBlockEntity(curvePos) instanceof TrackBlockEntity be) {
          var existing = be.getConnections().get(curve.bePositions.get(!first));
          if (existing != null
              && !(first ? curve : curve.secondary()).equalsSansMaterial(existing)) {
            failure = "rational_connection_conflict";
            return false;
          }
        }
      }
    }
    return true;
  }

  public static boolean isRationalDirection(Vec3 v) {
    return v.y == 0 && RationalAxis.fromDirection(v) != null;
  }

  public int paveNodes(
      Level level,
      BlockPos origin,
      RationalAxis axis,
      Block block,
      boolean simulate,
      Set<BlockPos> visited,
      TrackMaterial material) {
    int cost = 0;
    var key = new RunKey(origin, axis);
    var nodes = pavingNodes(key);
    // A placed run can join a pre-existing node just beyond its requested end.
    // Pave that node's newly grown half as well; the native visited set prevents duplicate charges.
    for (BlockPos pos : nodes) {
      // Sampling only: never registered, rendered, saved or charged as bridges.
      Vec3 up = new Vec3(0, 1, 0);
      var span = spanAt(level, pos, axis);
      if (!overlays.getOrDefault(pos, Set.of()).contains(TrackLane.of(axis))) {
        int grown = addedDirections.getOrDefault(new NodeKey(pos, axis), 0);
        span = RationalTrackGeometry.span(axis, grown);
      }
      var sample =
          new BezierConnection(
              Couple.create(pos, pos),
              Couple.create(
                  RationalTrackGeometry.modelEnd(pos, axis, span, -1),
                  RationalTrackGeometry.modelEnd(pos, axis, span, 1)),
              Couple.create(axis.unit(1), axis.unit(-1)),
              Couple.create(up, up),
              true,
              false,
              material);
      if (AllBlocks.METAL_GIRDER.has(block.defaultBlockState())) {
        Vec3 begin = axis.unit(1).scale(-span.negative());
        int segments = (int) Math.ceil(span.length() / .6);
        for (int i = 0; i <= segments; i++) {
          BlockPos cell =
              BlockPos.containing(
                  Vec3.atBottomCenterOf(pos)
                      .add(begin)
                      .add(axis.unit(1).scale(span.length() * i / segments)));
          cost +=
              TrackPaver.paveStraight(
                  level, cell.below(), axis.unit(1), 1, block, simulate, visited);
        }
      } else cost += TrackPaver.paveCurve(level, sample, block, simulate, visited);
    }
    return cost;
  }
}
