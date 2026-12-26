/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.client.SpatialCurveRenderer;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackVisual;
import dev.engine_room.flywheel.api.instance.Instance;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.instance.TransformedInstance;
import dev.engine_room.flywheel.lib.visual.AbstractVisual;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Instanced Flywheel rendering for 3D spatial monorail and twist-subdivided curves using quaternion
 * RMF frames before addon mixins.
 */
@Mixin(value = TrackVisual.class, priority = 900, remap = false)
abstract class SpatialTrackVisualMixin extends AbstractVisual {
  @Shadow @Final protected BlockPos visualPos;

  @Unique
  private final List<TransformedInstance> morerailangle$spatialInstances = new ArrayList<>();

  SpatialTrackVisualMixin(VisualizationContext ctx, Level level, float partialTick) {
    super(ctx, level, partialTick);
  }

  @Inject(method = "createInstance", at = @At("HEAD"), cancellable = true, require = 1)
  private void morerailangle$createSpatialCurve(
      BezierConnection bc, CallbackInfoReturnable<Object> cir) {
    if (SpatialCurveRenderer.handles(bc)) {
      SpatialCurveRenderer.createFlywheelInstances(
          this.instancerProvider(), this.visualPos, bc, this.morerailangle$spatialInstances);
      cir.setReturnValue(null);
    }
  }

  @Inject(method = "_delete", at = @At("RETURN"), require = 1)
  private void morerailangle$deleteSpatialCurve(CallbackInfo ci) {
    morerailangle$spatialInstances.forEach(TransformedInstance::delete);
    morerailangle$spatialInstances.clear();
  }

  @Inject(method = "collectCrumblingInstances", at = @At("RETURN"), require = 1)
  private void morerailangle$collectSpatialCrumbling(Consumer<Instance> consumer, CallbackInfo ci) {
    morerailangle$spatialInstances.forEach(consumer);
  }
}
