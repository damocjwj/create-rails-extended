/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.damoc.morerailangle.track.spatial.SpatialFrame;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.BezierTrackPointLocation;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackShape;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour.RenderedTrackOverlayType;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import dev.engine_room.flywheel.lib.transform.Affine;
import dev.engine_room.flywheel.lib.transform.TransformStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Client-only overlay transform for signals/stations attached to spatial Bezier connections. */
public final class SpatialTrackOverlayClient {
  private SpatialTrackOverlayClient() {}

  public static <Self extends Affine<Self>> @Nullable PartialModel prepareBezierOverlay(
      Affine<Self> affine,
      BlockGetter world,
      BlockPos pos,
      Direction.AxisDirection direction,
      BezierTrackPointLocation point,
      RenderedTrackOverlayType type) {
    if (type == null || !(world.getBlockEntity(pos) instanceof TrackBlockEntity be)) {
      return null;
    }
    BezierConnection bc = be.getConnections().get(point.curveTarget());
    if (bc == null) {
      return null;
    }
    PoseStack probe = new PoseStack();
    TrackBlock matBlock = bc.getMaterial().getBlock();
    PartialModel model =
        matBlock.prepareTrackOverlay(
            TransformStack.of(probe),
            EmptyBlockGetter.INSTANCE,
            BlockPos.ZERO,
            matBlock.defaultBlockState().setValue(TrackBlock.SHAPE, TrackShape.ZO),
            null,
            Direction.AxisDirection.POSITIVE,
            type);
    if (model == null) {
      return null;
    }
    double max = Math.max(1, Mth.floor(bc.getLength() * 2.0));
    int index = point.segment() + 1;
    double t = Mth.clamp(index / max, 0.0, 1.0);
    Vec3 worldPos = bc.getPosition(t);
    Vec3 normal = bc.getNormal(t);
    Vec3 tangent =
        SpatialCurves.isSpatial(bc)
            ? SpatialCurves.tangent(bc, t)
            : bc.getPosition(Math.min(1.0, (index + 1) / max))
                .subtract(bc.getPosition(Math.max(0.0, (index - 1) / max)))
                .normalize();
    if (direction == Direction.AxisDirection.NEGATIVE) {
      tangent = tangent.scale(-1.0);
    }
    Vec3 local = worldPos.subtract(Vec3.atLowerCornerOf(pos));
    affine.translate(local.x - 0.5, local.y, local.z - 0.5);
    affine.translate(0.5f, 0.0f, 0.5f);
    affine.rotate(SpatialFrame.modelRotation(tangent, normal));
    affine.translate(-0.5f, 0.0f, -0.5f);
    float materialOffsetY = probe.last().pose().m31();
    if (Math.abs(materialOffsetY) > 1e-6f) {
      affine.translate(0.0f, materialOffsetY, 0.0f);
    }
    return model;
  }
}
