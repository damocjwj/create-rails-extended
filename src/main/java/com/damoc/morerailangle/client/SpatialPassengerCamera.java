/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

import com.damoc.morerailangle.MoreRailAngle;
import com.damoc.morerailangle.track.spatial.SpatialCameraMath;
import com.damoc.morerailangle.track.spatial.SpatialFrame;
import com.damoc.morerailangle.track.spatial.SpatialPose;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import java.lang.ref.WeakReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Keeps mouse look in seat-local coordinates and applies full 3D camera roll while riding a spatial
 * carriage, with smooth world-angle handoff on entry and exit.
 */
@EventBusSubscriber(modid = MoreRailAngle.MOD_ID, value = Dist.CLIENT)
public final class SpatialPassengerCamera {
  private static int activeVehicleId = -1;
  private static @Nullable SpatialFrame lastFrame;
  private static WeakReference<LocalPlayer> activePlayer = new WeakReference<>(null);

  private SpatialPassengerCamera() {}

  public static boolean isControlling(@Nullable Entity entity) {
    return activeVehicleId != -1
        && entity instanceof LocalPlayer player
        && activePlayer.get() == player
        && player.getVehicle() instanceof CarriageContraptionEntity cce
        && cce.getId() == activeVehicleId
        && SpatialPose.active(cce) != null;
  }

  public static @Nullable Vec3 seatEyePosition(
      Entity entity,
      CarriageContraptionEntity cce,
      SpatialPose.Sample sample,
      float partialTick,
      double eyeHeight) {
    if (cce.getContraption() == null) {
      return null;
    }
    BlockPos seatPos = cce.getContraption().getSeatOf(entity.getUUID());
    if (seatPos == null) {
      return null;
    }
    Vec3 entityOrigin =
        cce.isPrevPosInvalid()
            ? cce.position()
            : new Vec3(
                Mth.lerp(partialTick, cce.xo, cce.getX()),
                Mth.lerp(partialTick, cce.yo, cce.getY()),
                Mth.lerp(partialTick, cce.zo, cce.getZ()));
    double attachY = entity.getVehicleAttachmentPoint(cce).y;
    Vec3 localFromCenter = Vec3.atLowerCornerOf(seatPos).add(0.0, -attachY + eyeHeight, 0.0);
    SpatialFrame body = sample.body();
    return entityOrigin.add(body.rotate(new Vec3(0.0, 0.5, 0.0))).add(body.rotate(localFromCenter));
  }

  public static @Nullable Vec3 worldViewVector(Entity entity, float xRot, float yRot) {
    float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
    return worldViewVector(entity, xRot, yRot, partial);
  }

  public static @Nullable Vec3 worldViewVector(
      Entity entity, float xRot, float yRot, float partialTicks) {
    if (!(entity.getVehicle() instanceof CarriageContraptionEntity cce)) {
      return null;
    }
    SpatialPose pose = SpatialPose.active(cce);
    SpatialPose.Sample sample = pose != null ? pose.sample(partialTicks) : null;
    SpatialFrame frame = sample != null ? sample.body() : lastFrame;
    return frame != null ? SpatialCameraMath.worldLookFromLocalAngles(frame, yRot, xRot) : null;
  }

  public static @Nullable Vec3 worldEyePosition(Entity entity, float partialTicks) {
    if (!(entity.getVehicle() instanceof CarriageContraptionEntity cce)) {
      return null;
    }
    SpatialPose pose = SpatialPose.active(cce);
    SpatialPose.Sample sample = pose != null ? pose.sample(partialTicks) : null;
    return sample != null
        ? seatEyePosition(entity, cce, sample, partialTicks, entity.getEyeHeight())
        : null;
  }

  public static @Nullable SpatialCameraMath.LookAngles currentWorldLookAngles(LocalPlayer player) {
    if (!(player.getVehicle() instanceof CarriageContraptionEntity cce)) {
      return null;
    }
    SpatialPose pose = SpatialPose.active(cce);
    SpatialPose.Sample sample = pose != null ? pose.sample(1.0f) : null;
    SpatialFrame frame = sample != null ? sample.body() : lastFrame;
    if (frame == null) {
      return null;
    }
    Vec3 worldLook =
        SpatialCameraMath.worldLookFromLocalAngles(frame, player.getYRot(), player.getXRot());
    return SpatialCameraMath.worldAnglesFromLook(worldLook);
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Pre event) {
    LocalPlayer player = Minecraft.getInstance().player;
    if (player != null && activePlayer.get() != player) {
      reset(player);
    }
    if (player != null && player.getVehicle() instanceof CarriageContraptionEntity cce) {
      SpatialPose pose = SpatialPose.active(cce);
      SpatialPose.Sample sample = pose != null ? pose.sample(1.0f) : null;
      if (sample != null) {
        enterIfNeeded(player, cce.getId(), sample.body());
        lastFrame = sample.body();
        return;
      }
    }
    exitIfNeeded(player);
  }

  @SubscribeEvent
  public static void computeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
    if (!(event.getCamera().getEntity() instanceof LocalPlayer player)) {
      return;
    }
    if (activePlayer.get() != player) {
      reset(player);
    }
    if (!(player.getVehicle() instanceof CarriageContraptionEntity cce)) {
      exitIfNeeded(player);
      return;
    }
    SpatialPose pose = SpatialPose.active(cce);
    float partial = (float) event.getPartialTick();
    SpatialPose.Sample sample = pose != null ? pose.sample(partial) : null;
    if (sample == null) {
      exitIfNeeded(player);
      return;
    }
    enterIfNeeded(player, cce.getId(), sample.body());
    lastFrame = sample.body();
    SpatialCameraMath.CameraAngles angles =
        SpatialCameraMath.cameraEulerYXZ(
            sample.body(), player.getViewYRot(partial), player.getViewXRot(partial));
    event.setYaw(angles.yaw());
    event.setPitch(angles.pitch());
    event.setRoll(angles.roll());
  }

  @SubscribeEvent
  public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
    reset(null);
  }

  private static void reset(@Nullable LocalPlayer player) {
    activeVehicleId = -1;
    lastFrame = null;
    activePlayer = new WeakReference<>(player);
  }

  private static void enterIfNeeded(LocalPlayer player, int vehicleId, SpatialFrame frame) {
    if (activePlayer.get() != player) {
      reset(player);
    }
    if (activeVehicleId == vehicleId) {
      return;
    }
    Vec3 worldLook =
        activeVehicleId != -1 && lastFrame != null
            ? SpatialCameraMath.worldLookFromLocalAngles(
                lastFrame, player.getYRot(), player.getXRot())
            : player.getLookAngle();
    SpatialCameraMath.LookAngles local =
        SpatialCameraMath.localAnglesFromWorldLook(frame, worldLook);
    applyAngles(player, local.yaw(), local.pitch());
    activeVehicleId = vehicleId;
    activePlayer = new WeakReference<>(player);
  }

  private static void exitIfNeeded(@Nullable LocalPlayer player) {
    if (activeVehicleId == -1) {
      return;
    }
    if (player != null && activePlayer.get() == player && lastFrame != null) {
      Vec3 worldLook =
          SpatialCameraMath.worldLookFromLocalAngles(lastFrame, player.getYRot(), player.getXRot());
      SpatialCameraMath.LookAngles world = SpatialCameraMath.worldAnglesFromLook(worldLook);
      applyAngles(player, world.yaw(), world.pitch());
    }
    activeVehicleId = -1;
    lastFrame = null;
  }

  private static void applyAngles(LocalPlayer player, float yaw, float pitch) {
    player.setYRot(yaw);
    player.yRotO = yaw;
    player.yHeadRot = yaw;
    player.yHeadRotO = yaw;
    player.yBodyRot = yaw;
    player.yBodyRotO = yaw;
    player.setXRot(pitch);
    player.xRotO = pitch;
  }
}
