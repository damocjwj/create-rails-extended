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
import com.damoc.morerailangle.track.RationalAxis;
import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.damoc.morerailangle.track.spatial.SpatialPlane;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlockEntity;
import com.damoc.morerailangle.track.spatial.SpatialTrackSmoothing;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.contraptions.StructureTransform;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Preserves exact irrational/spatial physical ports and handles full 3D X/Y/Z structure transforms
 * without native Y-truncation.
 */
@Mixin(value = TrackBlockEntity.class, remap = false)
abstract class ShortCurveTransformMixin implements SpatialTrackSmoothing.NodeState {
  @Shadow Map<BlockPos, BezierConnection> connections;
  @Unique private boolean morerailangle$centerSmoothed;
  @Unique private final Map<BlockPos, Vec3> morerailangle$smoothSigns = new LinkedHashMap<>();

  @Override
  public boolean morerailangle$isCenterSmoothed() {
    return morerailangle$centerSmoothed;
  }

  @Override
  public void morerailangle$setCenterSmoothed(boolean smoothed) {
    morerailangle$centerSmoothed = smoothed;
  }

  @Override
  public Map<BlockPos, Vec3> morerailangle$smoothSigns() {
    return morerailangle$smoothSigns;
  }

  @Inject(method = "write", at = @At("RETURN"), require = 1)
  private void morerailangle$writeSpatialSmoothing(
      CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
    morerailangle$writeSmoothingData(tag, false);
  }

  @Inject(method = "writeSafe", at = @At("RETURN"), require = 1)
  private void morerailangle$writeSafeSpatialSmoothing(
      CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
    morerailangle$writeSmoothingData(tag, true);
  }

  @Unique
  private void morerailangle$writeSmoothingData(CompoundTag tag, boolean safe) {
    var owner = (TrackBlockEntity) (Object) this;
    if (morerailangle$centerSmoothed) {
      tag.putBoolean("SpatialSmoothed", true);
      if (safe && owner.isTilted() && !tag.contains("Smoothing")) {
        tag.putDouble("Smoothing", owner.tilt.smoothingAngle.orElse(0.0));
      }
    }
    if (!morerailangle$smoothSigns.isEmpty()) {
      ListTag list = new ListTag();
      BlockPos origin = owner.getBlockPos();
      morerailangle$smoothSigns.forEach(
          (peer, axis) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong("Offset", peer.subtract(origin).asLong());
            entry.putDouble("X", axis.x);
            entry.putDouble("Y", axis.y);
            entry.putDouble("Z", axis.z);
            list.add(entry);
          });
      tag.put("SmoothSigns", list);
    }
  }

  @Inject(method = "read", at = @At("RETURN"), require = 1)
  private void morerailangle$readSpatialSmoothing(
      CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
    var owner = (TrackBlockEntity) (Object) this;
    boolean wasSmoothed = morerailangle$centerSmoothed;
    morerailangle$centerSmoothed = tag.getBoolean("SpatialSmoothed");
    morerailangle$smoothSigns.clear();
    if (tag.contains("SmoothSigns", 9)) {
      ListTag list = tag.getList("SmoothSigns", 10);
      BlockPos origin = owner.getBlockPos();
      for (int i = 0; i < list.size(); i++) {
        CompoundTag entry = list.getCompound(i);
        BlockPos peer = origin.offset(BlockPos.of(entry.getLong("Offset")));
        morerailangle$smoothSigns.put(
            peer, new Vec3(entry.getDouble("X"), entry.getDouble("Y"), entry.getDouble("Z")));
      }
    }
    if (clientPacket && wasSmoothed != morerailangle$centerSmoothed && owner.getLevel() != null) {
      owner.requestModelDataUpdate();
      BlockState state = owner.getBlockState();
      owner.getLevel().sendBlockUpdated(owner.getBlockPos(), state, state, 16);
    }
  }

  @Inject(method = "getModelData", at = @At("RETURN"), cancellable = true, require = 1)
  private void morerailangle$centerSmoothedModelData(CallbackInfoReturnable<ModelData> cir) {
    if (morerailangle$centerSmoothed) {
      ModelData base = cir.getReturnValue();
      cir.setReturnValue(
          (base == null ? ModelData.EMPTY : base)
              .derive()
              .with(SpatialTrackSmoothing.CENTER_SMOOTHED_PROPERTY, true)
              .build());
    }
  }

  /**
   * The stock end of a mixed/spatial curve must mirror too; native transforms skip non-Y markers.
   */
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
        owner instanceof SpatialTrackBlockEntity
            || owner.getConnections().values().stream()
                .anyMatch(curve -> SpatialCurves.isSpatial(curve) || CenteredCurve.active(curve));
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
    return shortPort(curve, true, exact) || SpatialCurves.isSpatial(curve)
        ? SpatialPlane.snapNearGrid(exact)
        : rounded;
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
    return shortPort(curve, false, exact) || SpatialCurves.isSpatial(curve)
        ? SpatialPlane.snapNearGrid(exact)
        : rounded;
  }

  @Inject(method = "transform", at = @At("RETURN"), require = 1)
  private void morerailangle$transformSpatial3D(
      BlockEntity be, StructureTransform transform, CallbackInfo ci) {
    var owner = (TrackBlockEntity) (Object) this;
    if (!morerailangle$smoothSigns.isEmpty()) {
      BlockPos origin = owner.getBlockPos();
      Map<BlockPos, Vec3> rotatedSigns = new LinkedHashMap<>();
      morerailangle$smoothSigns.forEach(
          (peer, axis) -> {
            Vec3 offset = Vec3.atLowerCornerOf(peer.subtract(origin));
            BlockPos newPeer =
                BlockPos.containing(
                    Vec3.atCenterOf(origin)
                        .add(SpatialPlane.applyExactUncentered(transform, offset)));
            rotatedSigns.put(newPeer, SpatialPlane.applyExactUncentered(transform, axis));
          });
      morerailangle$smoothSigns.clear();
      morerailangle$smoothSigns.putAll(rotatedSigns);
    }
    if (transform.mirror != null && transform.mirror != Mirror.NONE && !connections.isEmpty()) {
      for (BezierConnection bc : connections.values()) {
        double r1 = SpatialCurves.twistRateFirst(bc);
        double r2 = SpatialCurves.twistRateSecond(bc);
        if (Math.abs(r1) > 1e-9 || Math.abs(r2) > 1e-9) {
          SpatialCurves.setTwistRates(bc, -r1, -r2);
        }
      }
    }
    if ((transform.rotationAxis != Direction.Axis.X && transform.rotationAxis != Direction.Axis.Z)
        || transform.rotation == Rotation.NONE) {
      morerailangle$restoreSmoothingAngle(owner);
      return;
    }
    if (connections.isEmpty()) {
      return;
    }
    Map<BlockPos, BezierConnection> updated = new HashMap<>();
    Vec3 bcOrigin = Vec3.atCenterOf(owner.getBlockPos());
    for (BezierConnection bc : connections.values()) {
      bc.normals.replace(v -> SpatialPlane.applyExactUncentered(transform, v));
      bc.axes.replace(v -> SpatialPlane.applyExactUncentered(transform, v));
      BlockPos firstPos = bc.bePositions.getFirst();
      BlockPos secondPos = bc.bePositions.getSecond();
      BlockPos offset = secondPos.subtract(firstPos);
      bc.bePositions.setSecond(
          BlockPos.containing(
              Vec3.atCenterOf(firstPos)
                  .add(
                      SpatialPlane.applyExactUncentered(transform, Vec3.atLowerCornerOf(offset)))));
      Vec3 oldStart1 = bc.starts.getFirst();
      Vec3 oldStart2 = bc.starts.getSecond();
      Vec3 newStart1 =
          SpatialPlane.snapNearGrid(
              bcOrigin.add(
                  SpatialPlane.applyExactUncentered(transform, oldStart1.subtract(bcOrigin))));
      Vec3 newStart2 =
          SpatialPlane.snapNearGrid(
              newStart1.add(
                  SpatialPlane.applyExactUncentered(transform, oldStart2.subtract(oldStart1))));
      bc.starts.setFirst(newStart1);
      bc.starts.setSecond(newStart2);
      updated.put(bc.getKey(), bc);
    }
    connections = updated;
    morerailangle$restoreSmoothingAngle(owner);
  }

  @Unique
  private void morerailangle$restoreSmoothingAngle(TrackBlockEntity owner) {
    if (morerailangle$centerSmoothed && !connections.isEmpty()) {
      BezierConnection firstConn = connections.values().iterator().next();
      double pitchDeg =
          Math.toDegrees(Math.asin(Math.clamp(firstConn.axes.getFirst().normalize().y, -1.0, 1.0)));
      owner.tilt.smoothingAngle = Optional.of(pitchDeg);
    }
  }

  private static boolean shortPort(BezierConnection curve, boolean first, Vec3 point) {
    Direction face = SpatialPlane.normalFromVector(curve.normals.get(first));
    if (face == null) return false;
    Vec3 localAxis = SpatialPlane.toLocalVector(face, curve.axes.get(first));
    return RationalAxis.fromDirection(localAxis) != null
        && point.distanceToSqr(
                SpatialPlane.corePort(curve.bePositions.get(first), face, curve.axes.get(first)))
            < 1e-10;
  }
}
