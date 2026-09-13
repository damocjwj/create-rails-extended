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
    if (!(level.getBlockState(pos).getBlock()
        instanceof com.damoc.morerailangle.track.RationalTrackBlock)) return;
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
