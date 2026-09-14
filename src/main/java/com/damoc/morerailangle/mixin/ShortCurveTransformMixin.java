/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.RationalAxis;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.contraptions.StructureTransform;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Native structure rotation must not half-grid round a short node's irrational physical port. */
@Mixin(value = TrackBlockEntity.class, remap = false)
abstract class ShortCurveTransformMixin {
  /** The stock end of a mixed curve must mirror too; native transforms skip non-Y markers. */
  @ModifyVariable(
      method =
          "transform(Lnet/minecraft/world/level/block/entity/BlockEntity;Lcom/simibubi/create/content/contraptions/StructureTransform;)V",
      at = @At("HEAD"),
      argsOnly = true,
      require = 1)
  private StructureTransform mirrorMixedCurve(StructureTransform transform) {
    if (transform.rotationAxis == Direction.Axis.Y
        || transform.rotationAxis != null && transform.rotation != Rotation.NONE) return transform;
    var owner = (TrackBlockEntity) (Object) this;
    boolean mixed =
        owner.getConnections().values().stream()
            .anyMatch(
                curve ->
                    RationalAxis.fromDirection(curve.axes.getFirst()) != null
                        || RationalAxis.fromDirection(curve.axes.getSecond()) != null);
    return mixed
        ? new StructureTransform(
            transform.offset, Direction.Axis.Y, Rotation.NONE, transform.mirror)
        : transform;
  }

  @ModifyExpressionValue(
      method = "transform",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/simibubi/create/content/trains/graph/TrackNodeLocation;getLocation()Lnet/minecraft/world/phys/Vec3;",
              ordinal = 0),
      require = 1,
      allow = 1)
  private Vec3 first(
      Vec3 rounded,
      @Local(name = "startToBE") Vec3 exact,
      @Local(name = "newConnection") BezierConnection curve) {
    return shortPort(curve, true, exact) ? exact : rounded;
  }

  @ModifyExpressionValue(
      method = "transform",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/simibubi/create/content/trains/graph/TrackNodeLocation;getLocation()Lnet/minecraft/world/phys/Vec3;",
              ordinal = 1),
      require = 1,
      allow = 1)
  private Vec3 second(
      Vec3 rounded,
      @Local(name = "endToStart") Vec3 exact,
      @Local(name = "newConnection") BezierConnection curve) {
    return shortPort(curve, false, exact) ? exact : rounded;
  }

  private static boolean shortPort(BezierConnection curve, boolean first, Vec3 point) {
    return RationalAxis.fromDirection(curve.axes.get(first)) != null
        && point.distanceToSqr(
                com.damoc.morerailangle.track.RationalTrackGeometry.corePort(
                    curve.bePositions.get(first), curve.axes.get(first)))
            < 1e-10;
  }
}
