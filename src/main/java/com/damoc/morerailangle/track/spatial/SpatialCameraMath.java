/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track.spatial;

import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/**
 * Gimbal-lock-free SO(3) camera and look-angle conversions between a spatial carriage's local frame
 * and Minecraft's YXZ Euler camera angles.
 */
public final class SpatialCameraMath {
  public record CameraAngles(float yaw, float pitch, float roll) {}

  public record LookAngles(float yaw, float pitch) {}

  private SpatialCameraMath() {}

  /** Converts a world unit look vector into seat-local Minecraft (yRot, xRot) degrees. */
  public static LookAngles localAnglesFromWorldLook(SpatialFrame frame, Vec3 worldLook) {
    Vec3 local =
        worldLook.lengthSqr() > 1e-12
            ? frame.inverseRotate(worldLook.normalize())
            : new Vec3(0, 0, 1);
    float pitch = (float) Math.toDegrees(Math.asin(Math.clamp(-local.y, -1.0, 1.0)));
    float yaw = (float) Math.toDegrees(Math.atan2(-local.x, local.z));
    return new LookAngles(yaw, pitch);
  }

  /** Converts world unit look vector into vanilla world Minecraft (yRot, xRot) degrees. */
  public static LookAngles worldAnglesFromLook(Vec3 worldLook) {
    Vec3 unit = worldLook.lengthSqr() > 1e-12 ? worldLook.normalize() : new Vec3(0, 0, 1);
    float pitch = (float) Math.toDegrees(Math.asin(Math.clamp(-unit.y, -1.0, 1.0)));
    float yaw = (float) Math.toDegrees(Math.atan2(-unit.x, unit.z));
    return new LookAngles(yaw, pitch);
  }

  /** Converts seat-local Minecraft (yRot, xRot) degrees back into a world unit look vector. */
  public static Vec3 worldLookFromLocalAngles(
      SpatialFrame frame, float localYaw, float localPitch) {
    double yr = Math.toRadians(localYaw);
    double xr = Math.toRadians(localPitch);
    double cosX = Math.cos(xr);
    Vec3 local = new Vec3(-Math.sin(yr) * cosX, -Math.sin(xr), Math.cos(yr) * cosX);
    return frame.rotate(local).normalize();
  }

  /**
   * Composes the carriage orientation with the passenger's seat-local look quaternion and extracts
   * the exact (yaw, pitch, roll) tuple expected by NeoForge's {@code Camera.setRotation(fff)}.
   */
  public static CameraAngles cameraEulerYXZ(SpatialFrame frame, float localYaw, float localPitch) {
    Quaterniond qLocal =
        new Quaterniond()
            .rotationYXZ(Math.PI - Math.toRadians(localYaw), -Math.toRadians(localPitch), 0.0);
    Quaterniond qWorld = frame.rotation().mul(qLocal, new Quaterniond()).normalize();
    double sinX = 2.0 * (qWorld.w * qWorld.x - qWorld.y * qWorld.z);
    double yxzX;
    double yxzY;
    double yxzZ;
    if (Math.abs(sinX) >= 1.0 - 1e-6) {
      yxzX = Math.copySign(Math.PI * 0.5, sinX);
      yxzZ = 0.0;
      Vector3d right = qWorld.transform(new Vector3d(1.0, 0.0, 0.0));
      yxzY = Math.atan2(-right.z, right.x);
    } else {
      Vector3d yxz = qWorld.getEulerAnglesYXZ(new Vector3d());
      yxzX = yxz.x;
      yxzY = yxz.y;
      yxzZ = yxz.z;
    }
    float yaw = (float) Math.toDegrees(Math.PI - yxzY);
    float pitch = (float) -Math.toDegrees(yxzX);
    float roll = (float) -Math.toDegrees(yxzZ);
    return new CameraAngles(yaw, pitch, roll);
  }
}
