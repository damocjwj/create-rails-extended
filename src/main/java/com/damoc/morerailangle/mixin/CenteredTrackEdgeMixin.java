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
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.track.BezierConnection;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Only rational-ended native curves gain collars; native curves and straight edges bypass. */
@Mixin(value = TrackEdge.class, remap = false)
abstract class CenteredTrackEdgeMixin {
  @Shadow BezierConnection turn;

  @Inject(method = "getIntersection", at = @At("HEAD"), cancellable = true, require = 1)
  private void intersection(
      com.simibubi.create.content.trains.graph.TrackNode a,
      com.simibubi.create.content.trains.graph.TrackNode b,
      TrackEdge other,
      com.simibubi.create.content.trains.graph.TrackNode c,
      com.simibubi.create.content.trains.graph.TrackNode d,
      CallbackInfoReturnable<java.util.Collection<double[]>> cir) {
    TrackEdge self = (TrackEdge) (Object) this;
    if (com.damoc.morerailangle.track.spatial.SpatialCurves.isSpatialEdge(self)
        || com.damoc.morerailangle.track.spatial.SpatialCurves.isSpatialEdge(other)) {
      cir.setReturnValue(
          com.damoc.morerailangle.track.spatial.SpatialIntersections.find(self, other));
      return;
    }
    if (CenteredCurve.active(turn)
        || CenteredCurve.active(other.getTurn())
        || com.damoc.morerailangle.track.LaneLocation.id(a.getLocation()) != 0
        || com.damoc.morerailangle.track.LaneLocation.id(b.getLocation()) != 0
        || com.damoc.morerailangle.track.LaneLocation.id(c.getLocation()) != 0
        || com.damoc.morerailangle.track.LaneLocation.id(d.getLocation()) != 0)
      cir.setReturnValue(com.damoc.morerailangle.track.CenteredIntersections.find(self, other));
  }

  @Inject(method = "getLength", at = @At("HEAD"), cancellable = true, require = 1)
  private void length(CallbackInfoReturnable<Double> cir) {
    if (CenteredCurve.active(turn)) cir.setReturnValue(CenteredCurve.length(turn));
  }

  @Inject(method = "getPosition", at = @At("HEAD"), cancellable = true, require = 1)
  private void position(TrackGraph graph, double t, CallbackInfoReturnable<Vec3> cir) {
    if (CenteredCurve.active(turn)) cir.setReturnValue(CenteredCurve.position(turn, t));
  }

  @Inject(method = "getNormal", at = @At("HEAD"), cancellable = true, require = 1)
  private void normal(TrackGraph graph, double t, CallbackInfoReturnable<Vec3> cir) {
    if (CenteredCurve.active(turn)) cir.setReturnValue(CenteredCurve.normal(turn, t));
  }

  @Inject(method = "incrementT", at = @At("HEAD"), cancellable = true, require = 1)
  private void advance(double t, double distance, CallbackInfoReturnable<Double> cir) {
    if (CenteredCurve.active(turn)) cir.setReturnValue(t + distance / CenteredCurve.length(turn));
  }

  @Inject(method = "getDirection", at = @At("HEAD"), cancellable = true, require = 1)
  private void tangent(boolean first, CallbackInfoReturnable<Vec3> cir) {
    if (CenteredCurve.active(turn))
      cir.setReturnValue(turn.axes.get(first).normalize().scale(first ? 1 : -1));
  }
}
