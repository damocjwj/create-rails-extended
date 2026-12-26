/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.CenteredCurve;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.trains.graph.*;
import com.simibubi.create.content.trains.track.*;
import net.minecraft.core.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TrackGraphHelper.class, remap = false)
abstract class CenteredCurveLocationMixin {
  @com.llamalad7.mixinextras.injector.ModifyExpressionValue(
      method = "getBezierGraphLocationAt",
      at =
          @At(
              value = "NEW",
              target =
                  "(Lnet/minecraft/world/phys/Vec3;)Lcom/simibubi/create/content/trains/graph/TrackNodeLocation;"),
      require = 1)
  private static TrackNodeLocation targetLane(
      TrackNodeLocation original, @Local(name = "bc") BezierConnection curve) {
    return com.damoc.morerailangle.track.LaneLocation.curveEnd(original, curve);
  }

  @Inject(method = "getGraphLocationAt", at = @At("HEAD"), cancellable = true, require = 1)
  private static void centerLocation(
      Level level,
      BlockPos pos,
      Direction.AxisDirection direction,
      Vec3 axis,
      CallbackInfoReturnable<TrackGraphLocation> cir) {
    var state = level.getBlockState(pos);
    if (state.getBlock() instanceof com.damoc.morerailangle.track.spatial.SpatialTrackBlock) {
      cir.setReturnValue(spatialLocation(level, pos, state, direction, axis));
      return;
    }
    if (level.getBlockEntity(pos) instanceof TrackBlockEntity tbe
        && com.damoc.morerailangle.track.spatial.SpatialTrackSmoothing.isCenterSmoothed(tbe)) {
      cir.setReturnValue(
          smoothedLocation(
              level, Vec3.atBottomCenterOf(pos), axis.normalize().scale(-direction.getStep())));
      return;
    }
    if (!(state.getBlock() instanceof com.damoc.morerailangle.track.RationalTrackBlock)) return;
    var location =
        com.damoc.morerailangle.track.LaneLocation.tag(
            new TrackNodeLocation(Vec3.atBottomCenterOf(pos)).in(level),
            com.damoc.morerailangle.track.TrackLane.from(axis));
    var graph = com.simibubi.create.Create.RAILWAYS.sided(level).getGraph(level, location);
    if (graph == null) {
      cir.setReturnValue(null);
      return;
    }
    var node = graph.locateNode(location);
    if (node == null) {
      cir.setReturnValue(null);
      return;
    }
    Vec3 desired = axis.normalize().scale(-direction.getStep());
    for (boolean reverse : new boolean[] {false, true})
      for (var entry : graph.getConnectionsFrom(node).entrySet()) {
        if (entry.getValue().getDirection(true).dot(desired) * (reverse ? -1 : 1) < .99) continue;
        var result = new TrackGraphLocation();
        result.graph = graph;
        result.edge =
            reverse
                ? net.createmod.catnip.data.Couple.create(entry.getKey().getLocation(), location)
                : net.createmod.catnip.data.Couple.create(location, entry.getKey().getLocation());
        result.position = reverse ? entry.getValue().getLength() : 0;
        cir.setReturnValue(result);
        return;
      }
    cir.setReturnValue(null);
  }

  private static TrackGraphLocation spatialLocation(
      Level level,
      BlockPos pos,
      net.minecraft.world.level.block.state.BlockState state,
      Direction.AxisDirection direction,
      Vec3 axis) {
    var normal = state.getValue(com.damoc.morerailangle.track.spatial.SpatialTrackBlock.NORMAL);
    Vec3 center = com.damoc.morerailangle.track.spatial.SpatialPlane.faceCenter(pos, normal);
    ITrackBlock track = (ITrackBlock) state.getBlock();
    Vec3 matched =
        com.damoc.morerailangle.track.spatial.SpatialPlane.nearestAxis(
            track.getTrackAxes(level, pos, state), axis);
    if (matched.lengthSqr() < 1e-12) {
      matched = axis;
    } else if (axis.lengthSqr() > 1e-12 && matched.dot(axis) < 0) {
      matched = matched.scale(-1.0);
    }
    Vec3 directionVec = matched.scale(direction.getStep());
    double length = directionVec.length();
    if (length < 1e-12) {
      return null;
    }
    Vec3 desiredUnit = directionVec.normalize().scale(-1.0);
    var railways = com.simibubi.create.Create.RAILWAYS.sided(level);

    if (level.getBlockEntity(pos) instanceof TrackBlockEntity tbe
        && com.damoc.morerailangle.track.spatial.SpatialTrackSmoothing.isCenterSmoothed(tbe)) {
      return smoothedLocation(level, center, desiredUnit);
    }

    if (level.getBlockEntity(pos)
            instanceof com.damoc.morerailangle.track.spatial.SpatialTrackBlockEntity sbe
        && sbe.usesCenteredGraph()) {
      var lane = com.damoc.morerailangle.track.spatial.SpatialPlane.matchLane(normal, matched);
      TrackNodeLocation location =
          com.damoc.morerailangle.track.LaneLocation.tag(
              com.damoc.morerailangle.track.spatial.SpatialPlane.nodeLocation(center).in(level),
              lane);
      TrackGraph graph = railways.getGraph(level, location);
      if (graph == null) return null;
      TrackNode node = graph.locateNode(location);
      if (node == null) return null;
      for (boolean reverse : new boolean[] {false, true}) {
        for (var entry : graph.getConnectionsFrom(node).entrySet()) {
          if (entry.getValue().getDirection(true).dot(desiredUnit) * (reverse ? -1 : 1) < 0.99) {
            continue;
          }
          var result = new TrackGraphLocation();
          result.graph = graph;
          result.edge =
              reverse
                  ? net.createmod.catnip.data.Couple.create(entry.getKey().getLocation(), location)
                  : net.createmod.catnip.data.Couple.create(location, entry.getKey().getLocation());
          result.position = reverse ? entry.getValue().getLength() : 0.0;
          return result;
        }
      }
      return null;
    }

    // Check center node first (junctions/crossings).
    TrackNodeLocation centerLoc =
        com.damoc.morerailangle.track.spatial.SpatialPlane.nodeLocation(center).in(level);
    TrackGraph centerGraph = railways.getGraph(level, centerLoc);
    if (centerGraph != null) {
      TrackNode centerNode = centerGraph.locateNode(centerLoc);
      if (centerNode != null) {
        for (var entry : centerGraph.getConnectionsFrom(centerNode).entrySet()) {
          if (entry.getValue().getDirection(true).dot(desiredUnit) > 0.99) {
            var result = new TrackGraphLocation();
            result.graph = centerGraph;
            result.edge =
                net.createmod.catnip.data.Couple.create(
                    centerNode.getLocation(), entry.getKey().getLocation());
            result.position = 0.0;
            return result;
          }
        }
      }
    }

    // 3D generalization of TrackGraphHelper.getGraphLocationAt for merged straight runs.
    TrackGraph graph = null;
    TrackNode nodeForwards = null;
    TrackNode nodeBackwards = null;
    double position = 0.0;
    boolean singleTrackPiece = true;
    for (TrackNodeLocation.DiscoveredLocation initial :
        track.getConnected(level, pos, state, true, null)) {
      Vec3 portOffset = initial.getLocation().subtract(center);
      if (portOffset.lengthSqr() < 1e-8) continue;
      double align = portOffset.normalize().dot(desiredUnit);
      boolean forwards = align > 0.99;
      boolean backwards = align < -0.99;
      if (!forwards && !backwards) continue;
      TrackNodeLocation.DiscoveredLocation current = initial;
      TrackNodeLocation.DiscoveredLocation previous = null;
      double dist = 0.0;
      Vec3 walkDir = forwards ? desiredUnit : desiredUnit.scale(-1.0);
      for (int step = 0; step < 128 && dist < 128.0; step++) {
        if (graph == null) {
          graph = railways.getGraph(level, current);
        }
        if (graph != null) {
          TrackNode found = graph.locateNode(current);
          if (found != null) {
            if (forwards) {
              nodeForwards = found;
            }
            if (backwards) {
              nodeBackwards = found;
              position = dist + length / 2.0;
            }
            break;
          }
        }
        singleTrackPiece = false;
        TrackNodeLocation.DiscoveredLocation next = null;
        double nextDist = 0.0;
        for (TrackNodeLocation.DiscoveredLocation candidate :
            ITrackBlock.walkConnectedTracks(level, current, true)) {
          if (candidate == previous) continue;
          Vec3 delta = candidate.getLocation().subtract(current.getLocation());
          double deltaLen = delta.length();
          if (deltaLen < 1e-8) continue;
          if (delta.scale(1.0 / deltaLen).dot(walkDir) > 0.99) {
            next = candidate;
            nextDist = deltaLen;
            break;
          }
        }
        if (next == null) break;
        previous = current;
        dist += nextDist;
        current = next;
      }
    }
    if (graph == null
        || nodeForwards == null
        || nodeBackwards == null
        || !graph.getConnectionsFrom(nodeBackwards).containsKey(nodeForwards)) {
      return null;
    }
    if (singleTrackPiece) {
      position =
          nodeForwards
                  .getLocation()
                  .getLocation()
                  .distanceTo(nodeBackwards.getLocation().getLocation())
              / 2.0;
    }
    var result = new TrackGraphLocation();
    result.graph = graph;
    result.edge =
        net.createmod.catnip.data.Couple.create(
            nodeBackwards.getLocation(), nodeForwards.getLocation());
    result.position = position;
    return result;
  }

  private static TrackGraphLocation smoothedLocation(Level level, Vec3 center, Vec3 desiredUnit) {
    TrackNodeLocation centerLoc =
        com.damoc.morerailangle.track.spatial.SpatialPlane.nodeLocation(center).in(level);
    TrackGraph graph = com.simibubi.create.Create.RAILWAYS.sided(level).getGraph(level, centerLoc);
    if (graph == null) {
      return null;
    }
    TrackNode centerNode = graph.locateNode(centerLoc);
    if (centerNode == null) {
      return null;
    }
    double bestDot = 0.1;
    TrackNode bestPeer = null;
    TrackEdge bestEdge = null;
    boolean bestReverse = false;
    for (boolean reverse : new boolean[] {false, true}) {
      for (var entry : graph.getConnectionsFrom(centerNode).entrySet()) {
        double dot = entry.getValue().getDirection(true).dot(desiredUnit) * (reverse ? -1.0 : 1.0);
        if (dot > bestDot) {
          bestDot = dot;
          bestPeer = entry.getKey();
          bestEdge = entry.getValue();
          bestReverse = reverse;
        }
      }
    }
    if (bestPeer == null || bestEdge == null) {
      return null;
    }
    var result = new TrackGraphLocation();
    result.graph = graph;
    result.edge =
        bestReverse
            ? net.createmod.catnip.data.Couple.create(bestPeer.getLocation(), centerLoc)
            : net.createmod.catnip.data.Couple.create(centerLoc, bestPeer.getLocation());
    result.position = bestReverse ? bestEdge.getLength() : 0.0;
    return result;
  }

  @ModifyArg(
      method = "getBezierGraphLocationAt",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/simibubi/create/content/trains/graph/TrackNodeLocation;<init>(Lnet/minecraft/world/phys/Vec3;)V"),
      index = 0,
      require = 1)
  private static Vec3 targetCenter(Vec3 original, @Local(name = "bc") BezierConnection curve) {
    return CenteredCurve.active(curve) ? CenteredCurve.graphEnd(curve, false) : original;
  }

  @Inject(method = "getBezierGraphLocationAt", at = @At("RETURN"), require = 1)
  private static void collarDistance(
      Level level,
      BlockPos pos,
      Direction.AxisDirection direction,
      BezierTrackPointLocation target,
      CallbackInfoReturnable<TrackGraphLocation> cir) {
    if (cir.getReturnValue() == null || !(level.getBlockEntity(pos) instanceof TrackBlockEntity be))
      return;
    var curve = be.getConnections().get(target.curveTarget());
    if (CenteredCurve.active(curve))
      cir.getReturnValue().position +=
          CenteredCurve.collar(curve, true)
              * (direction == Direction.AxisDirection.POSITIVE ? -1 : 1);
  }
}
