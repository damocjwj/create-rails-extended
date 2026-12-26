/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.spatial.SpatialCurveHandles;
import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.damoc.morerailangle.track.spatial.SpatialPlane;
import com.damoc.morerailangle.track.spatial.SpatialTrackSmoothing;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.trains.track.BezierConnection;
import java.util.Iterator;
import net.createmod.catnip.math.VecHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Routes spatial curves through symmetric RMF frames, 3D handles, and local-normal steps, and
 * preserves survival paid item cost across endpoint smoothing.
 */
@Mixin(value = BezierConnection.class, remap = false)
abstract class SpatialBezierMixin
    implements SpatialTrackSmoothing.CurveCostHolder, SpatialCurves.TwistRateHolder {
  @Unique private int morerailangle$paidTrackCost = -1;
  @Unique private double morerailangle$twistRateFirst;
  @Unique private double morerailangle$twistRateSecond;

  @Override
  public int morerailangle$paidTrackCost() {
    return morerailangle$paidTrackCost;
  }

  @Override
  public void morerailangle$setPaidTrackCost(int cost) {
    morerailangle$paidTrackCost = cost;
  }

  @Override
  public double morerailangle$twistRateFirst() {
    return morerailangle$twistRateFirst;
  }

  @Override
  public double morerailangle$twistRateSecond() {
    return morerailangle$twistRateSecond;
  }

  @Override
  public void morerailangle$setTwistRates(double firstRate, double secondRate) {
    morerailangle$twistRateFirst = firstRate;
    morerailangle$twistRateSecond = secondRate;
  }

  @Inject(
      method = "<init>(Lnet/minecraft/nbt/CompoundTag;Lnet/minecraft/core/BlockPos;)V",
      at = @At("RETURN"),
      require = 1)
  private void morerailangle$readPaidCost(CompoundTag compound, BlockPos localTo, CallbackInfo ci) {
    if (compound.contains("PaidCost")) {
      morerailangle$paidTrackCost = compound.getInt("PaidCost");
    }
    if (compound.contains("TwistRate1")) {
      morerailangle$twistRateFirst = compound.getDouble("TwistRate1");
    }
    if (compound.contains("TwistRate2")) {
      morerailangle$twistRateSecond = compound.getDouble("TwistRate2");
    }
  }

  @Inject(
      method = "write(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/nbt/CompoundTag;",
      at = @At("RETURN"),
      require = 1)
  private void morerailangle$writePaidCost(
      BlockPos localTo, CallbackInfoReturnable<CompoundTag> cir) {
    if (morerailangle$paidTrackCost >= 0) {
      cir.getReturnValue().putInt("PaidCost", morerailangle$paidTrackCost);
    }
    if (Math.abs(morerailangle$twistRateFirst) > 1e-9) {
      cir.getReturnValue().putDouble("TwistRate1", morerailangle$twistRateFirst);
    }
    if (Math.abs(morerailangle$twistRateSecond) > 1e-9) {
      cir.getReturnValue().putDouble("TwistRate2", morerailangle$twistRateSecond);
    }
  }

  @Inject(method = "secondary", at = @At("RETURN"), require = 1)
  private void morerailangle$copyPaidCostSecondary(CallbackInfoReturnable<BezierConnection> cir) {
    if (morerailangle$paidTrackCost >= 0
        && cir.getReturnValue() instanceof SpatialTrackSmoothing.CurveCostHolder holder) {
      holder.morerailangle$setPaidTrackCost(morerailangle$paidTrackCost);
    }
    if ((Math.abs(morerailangle$twistRateFirst) > 1e-9
            || Math.abs(morerailangle$twistRateSecond) > 1e-9)
        && cir.getReturnValue() instanceof SpatialCurves.TwistRateHolder twistHolder) {
      twistHolder.morerailangle$setTwistRates(
          morerailangle$twistRateSecond, morerailangle$twistRateFirst);
    }
  }

  @Inject(
      method = "clone()Lcom/simibubi/create/content/trains/track/BezierConnection;",
      at = @At("RETURN"),
      require = 1)
  private void morerailangle$copyPaidCostClone(CallbackInfoReturnable<BezierConnection> cir) {
    if (morerailangle$paidTrackCost >= 0
        && cir.getReturnValue() instanceof SpatialTrackSmoothing.CurveCostHolder holder) {
      holder.morerailangle$setPaidTrackCost(morerailangle$paidTrackCost);
    }
    if ((Math.abs(morerailangle$twistRateFirst) > 1e-9
            || Math.abs(morerailangle$twistRateSecond) > 1e-9)
        && cir.getReturnValue() instanceof SpatialCurves.TwistRateHolder twistHolder) {
      twistHolder.morerailangle$setTwistRates(
          morerailangle$twistRateFirst, morerailangle$twistRateSecond);
    }
  }

  @Inject(method = "getTrackItemCost", at = @At("HEAD"), cancellable = true, require = 1)
  private void morerailangle$paidTrackItemCost(CallbackInfoReturnable<Integer> cir) {
    if (morerailangle$paidTrackCost >= 0) {
      cir.setReturnValue(morerailangle$paidTrackCost);
    }
  }

  @Inject(method = "spawnItems", at = @At("HEAD"), cancellable = true, require = 1)
  private void morerailangle$spawnPaidItems(Level level, CallbackInfo ci) {
    BezierConnection self = (BezierConnection) (Object) this;
    int nativeCost = (self.getSegmentCount() + 1) / 2;
    if (morerailangle$paidTrackCost < 0 || morerailangle$paidTrackCost == nativeCost) {
      return;
    }
    ci.cancel();
    if (!level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) {
      return;
    }
    int tracks = morerailangle$paidTrackCost;
    for (int i = 0; i < tracks; i++) {
      double t = tracks == 1 ? 0.5 : (i + 0.5) / tracks;
      Vec3 dropPos = VecHelper.offsetRandomly(self.getPosition(t), level.random, 0.125f);
      ItemEntity trackDrop =
          new ItemEntity(level, dropPos.x, dropPos.y, dropPos.z, self.getMaterial().asStack());
      trackDrop.setDefaultPickUpDelay();
      level.addFreshEntity(trackDrop);
      if (self.hasGirder) {
        for (int g = 0; g < 2; g++) {
          ItemEntity girderDrop =
              new ItemEntity(
                  level, dropPos.x, dropPos.y, dropPos.z, AllBlocks.METAL_GIRDER.asStack());
          girderDrop.setDefaultPickUpDelay();
          level.addFreshEntity(girderDrop);
        }
      }
    }
  }

  @Inject(method = "resolve", at = @At("HEAD"), require = 1)
  private void morerailangle$enterSpatialResolve(CallbackInfoReturnable<?> cir) {
    if (SpatialCurves.isSpatial((BezierConnection) (Object) this)) {
      SpatialCurveHandles.enterSpatialResolve();
    }
  }

  @Inject(method = "resolve", at = @At("RETURN"), require = 1)
  private void morerailangle$exitSpatialResolve(CallbackInfoReturnable<?> cir) {
    if (SpatialCurves.isSpatial((BezierConnection) (Object) this)) {
      SpatialCurveHandles.exitSpatialResolve();
    }
  }

  @Inject(method = "getNormal", at = @At("HEAD"), cancellable = true, require = 1)
  private void morerailangle$symmetricNormal(double t, CallbackInfoReturnable<Vec3> cir) {
    BezierConnection self = (BezierConnection) (Object) this;
    if (SpatialCurves.isSpatial(self)) {
      cir.setReturnValue(SpatialCurves.normal(self, t));
    }
  }

  @Inject(method = "iterator", at = @At("HEAD"), cancellable = true, require = 1)
  private void morerailangle$localNormalIterator(
      CallbackInfoReturnable<Iterator<BezierConnection.Segment>> cir) {
    BezierConnection self = (BezierConnection) (Object) this;
    if (SpatialCurves.isSpatial(self)) {
      cir.setReturnValue(SpatialCurves.iterator(self));
    }
  }

  @Inject(method = "yOffsetAt", at = @At("RETURN"), cancellable = true, require = 1)
  private void morerailangle$spatialYOffset(Vec3 end, CallbackInfoReturnable<Integer> cir) {
    if (cir.getReturnValueI() == 0 && SpatialCurves.isSpatial((BezierConnection) (Object) this)) {
      cir.setReturnValue(SpatialPlane.yOffsetPixels(end));
    }
  }
}
