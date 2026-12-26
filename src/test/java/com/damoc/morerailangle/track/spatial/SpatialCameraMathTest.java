/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track.spatial;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.junit.jupiter.api.Test;

class SpatialCameraMathTest {
  @Test
  void cameraEulerYXZReconstructsWorldOrientationAcrossSO3() {
    List<SpatialFrame> frames =
        List.of(
            SpatialFrame.of(Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(0, 1, 0)),
            SpatialFrame.of(Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(0, -1, 0)),
            SpatialFrame.of(Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(0, 0, -1)),
            SpatialFrame.of(Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(0, 0, 1)),
            SpatialFrame.of(Vec3.ZERO, new Vec3(0, 1, 0), new Vec3(-1, 0, 0)),
            SpatialFrame.of(Vec3.ZERO, new Vec3(0, -1, 0), new Vec3(1, 0, 0)),
            SpatialFrame.of(Vec3.ZERO, new Vec3(1, 1, 1), new Vec3(-1, 2, -1)),
            SpatialFrame.of(Vec3.ZERO, new Vec3(-2, 0.5, 1), new Vec3(0.3, -1, 0.7)));
    float[] yaws = {-180f, -135f, -90f, -45f, 0f, 30f, 90f, 135f};
    float[] pitches = {-89f, -60f, -30f, 0f, 30f, 60f, 89f};

    for (SpatialFrame frame : frames) {
      for (float localYaw : yaws) {
        for (float localPitch : pitches) {
          Quaterniond qLocal =
              new Quaterniond()
                  .rotationYXZ(
                      Math.PI - Math.toRadians(localYaw), -Math.toRadians(localPitch), 0.0);
          Quaterniond expected = frame.rotation().mul(qLocal, new Quaterniond()).normalize();
          SpatialCameraMath.CameraAngles angles =
              SpatialCameraMath.cameraEulerYXZ(frame, localYaw, localPitch);
          Quaterniond actual =
              new Quaterniond()
                  .rotationYXZ(
                      Math.PI - Math.toRadians(angles.yaw()),
                      -Math.toRadians(angles.pitch()),
                      -Math.toRadians(angles.roll()));
          double dot = expected.dot(actual);
          double dx = expected.x - (dot < 0 ? -actual.x : actual.x);
          double dy = expected.y - (dot < 0 ? -actual.y : actual.y);
          double dz = expected.z - (dot < 0 ? -actual.z : actual.z);
          double dw = expected.w - (dot < 0 ? -actual.w : actual.w);
          double angleError =
              2.0
                  * Math.asin(
                      Math.min(1.0, Math.hypot(Math.hypot(dx, dy), Math.hypot(dz, dw)) * 0.5));
          assertTrue(
              angleError < 1e-3,
              "Euler roundtrip error="
                  + Math.toDegrees(angleError)
                  + " deg for yaw="
                  + localYaw
                  + " pitch="
                  + localPitch);
        }
      }
    }
  }

  @Test
  void lookHandoffPreservesWorldDirectionOnEntryAndExit() {
    List<SpatialFrame> frames =
        List.of(
            SpatialFrame.of(Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(0, -1, 0)),
            SpatialFrame.of(Vec3.ZERO, new Vec3(0, 1, 0), new Vec3(-1, 0, 0)),
            SpatialFrame.of(Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(0, 0, -1)),
            SpatialFrame.of(Vec3.ZERO, new Vec3(2, 1, -1), new Vec3(-1, 3, 1)));
    List<Vec3> looks =
        List.of(
            new Vec3(1, 0, 0),
            new Vec3(-1, 0, 0),
            new Vec3(0, 0, 1),
            new Vec3(0, 0, -1),
            new Vec3(0.4, 0.7, -0.5).normalize(),
            new Vec3(-0.6, -0.3, 0.7).normalize());
    for (SpatialFrame frame : frames) {
      for (Vec3 worldLook : looks) {
        var local = SpatialCameraMath.localAnglesFromWorldLook(frame, worldLook);
        Vec3 recovered =
            SpatialCameraMath.worldLookFromLocalAngles(frame, local.yaw(), local.pitch());
        assertTrue(
            recovered.distanceTo(worldLook) < 1e-5,
            "Look roundtrip mismatch: expected=" + worldLook + " actual=" + recovered);
        var world = SpatialCameraMath.worldAnglesFromLook(recovered);
        Vec3 worldRecovered =
            SpatialCameraMath.worldLookFromLocalAngles(
                SpatialFrame.of(Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(0, 1, 0)),
                world.yaw(),
                world.pitch());
        assertTrue(worldRecovered.distanceTo(worldLook) < 1e-5);
      }
    }
  }

  @Test
  void cameraEulerYXZRemainsContinuousAtVerticalPitchSingularities() {
    SpatialFrame verticalUp = SpatialFrame.of(Vec3.ZERO, new Vec3(0, 1, 0), new Vec3(0, 0, -1));
    SpatialFrame verticalDown = SpatialFrame.of(Vec3.ZERO, new Vec3(0, -1, 0), new Vec3(0, 0, -1));
    float[] singularities = {-90.0f, 90.0f};
    float[] perturbations = {-1e-4f, -1e-6f, -1e-7f, 0.0f, 1e-7f, 1e-6f, 1e-4f};

    for (SpatialFrame frame : List.of(verticalUp, verticalDown)) {
      for (float localYaw : singularities) {
        for (float eps : perturbations) {
          SpatialCameraMath.CameraAngles angles =
              SpatialCameraMath.cameraEulerYXZ(frame, localYaw, eps);
          assertTrue(Float.isFinite(angles.yaw()));
          assertTrue(Float.isFinite(angles.pitch()));
          assertTrue(Float.isFinite(angles.roll()));
          assertEquals(90.0, Math.abs(angles.pitch()), 1e-2);
          assertEquals(0.0, angles.roll(), 1e-2);

          Quaterniond qLocal =
              new Quaterniond()
                  .rotationYXZ(Math.PI - Math.toRadians(localYaw), -Math.toRadians(eps), 0.0);
          Quaterniond expected = frame.rotation().mul(qLocal, new Quaterniond()).normalize();
          Quaterniond actual =
              new Quaterniond()
                  .rotationYXZ(
                      Math.PI - Math.toRadians(angles.yaw()),
                      -Math.toRadians(angles.pitch()),
                      -Math.toRadians(angles.roll()));
          var expFwd = expected.transform(new org.joml.Vector3d(0, 0, 1));
          var actFwd = actual.transform(new org.joml.Vector3d(0, 0, 1));
          var expRight = expected.transform(new org.joml.Vector3d(1, 0, 0));
          var actRight = actual.transform(new org.joml.Vector3d(1, 0, 0));
          assertTrue(
              expFwd.distance(actFwd) < 1e-4, "Forward mismatch: " + expFwd + " vs " + actFwd);
          assertTrue(
              expRight.distance(actRight) < 1e-4,
              "Right mismatch: " + expRight + " vs " + actRight);
        }
      }
    }
  }

  @Test
  void seatedLocalAimRayRecoversControlsTargetInContraptionSpace() {
    List<SpatialFrame> frames =
        List.of(
            SpatialFrame.of(new Vec3(10, 64, -5), new Vec3(1, 0, 0), new Vec3(0, -1, 0)),
            SpatialFrame.of(new Vec3(-4, 72, 12), new Vec3(0, 1, 0), new Vec3(-1, 0, 0)),
            SpatialFrame.of(new Vec3(22, 80, 30), new Vec3(1, 0, 0), new Vec3(0, 0, -1)),
            SpatialFrame.of(new Vec3(5, 90, 8), new Vec3(2, 1.5, -1), new Vec3(-1, 3, 2)));
    Vec3 localSeatEye = new Vec3(0.5, 2.0, 0.5);
    List<Vec3> localTargets =
        List.of(new Vec3(3.5, 1.5, 0.5), new Vec3(-2.5, 1.5, 0.5), new Vec3(3.5, 2.2, 1.2));
    double reach = 4.5;

    for (SpatialFrame frame : frames) {
      Vec3 worldEye = frame.toWorld(localSeatEye);
      for (Vec3 localTarget : localTargets) {
        Vec3 worldTarget = frame.toWorld(localTarget);
        Vec3 expectedDir = worldTarget.subtract(worldEye).normalize();
        SpatialCameraMath.LookAngles localAngles =
            SpatialCameraMath.localAnglesFromWorldLook(frame, expectedDir);
        Vec3 worldLook =
            SpatialCameraMath.worldLookFromLocalAngles(
                frame, localAngles.yaw(), localAngles.pitch());
        Vec3 worldRayEnd = worldEye.add(worldLook.scale(reach));
        Vec3 recoveredLocalOrigin = frame.toLocal(worldEye);
        Vec3 recoveredLocalEnd = frame.toLocal(worldRayEnd);
        Vec3 expectedLocalEnd =
            localSeatEye.add(localTarget.subtract(localSeatEye).normalize().scale(reach));
        assertTrue(
            recoveredLocalOrigin.distanceTo(localSeatEye) < 1e-5,
            "Origin mismatch: " + recoveredLocalOrigin + " vs " + localSeatEye);
        assertTrue(
            recoveredLocalEnd.distanceTo(expectedLocalEnd) < 1e-5,
            "Ray end mismatch: " + recoveredLocalEnd + " vs " + expectedLocalEnd);
      }
    }
  }

  @Test
  void upsideDownAndMixedBogeyChordStaysLevelOn3dPlanes() {
    List<Vec3> normals = List.of(new Vec3(0, 1, 0), new Vec3(1, 0, 0), new Vec3(0, -1, 0));
    Vec3 forward = new Vec3(0, 0, 1);
    for (Vec3 normal : normals) {
      Vec3 pFront = new Vec3(10, 64, 15);
      Vec3 pBack = pFront.add(forward.scale(-6.0));
      Vec3 uprightFront = SpatialPose.wheelAnchor(pFront, normal, false, false);
      Vec3 hangingFront = SpatialPose.wheelAnchor(pFront, normal, true, false);
      assertTrue(uprightFront.distanceTo(pFront.add(normal)) < 1e-9);
      assertTrue(hangingFront.distanceTo(pFront.subtract(normal)) < 1e-9);

      // Mixed carriage: leading upright, trailing hanging (flipSecond = true).
      boolean flipSecond = true;
      Vec3 backChordUprightLead = SpatialPose.wheelAnchor(pBack, normal, true, flipSecond);
      Vec3 backPhysicalHanging = SpatialPose.wheelAnchor(pBack, normal, true, false);
      assertTrue(backPhysicalHanging.distanceTo(pBack.subtract(normal)) < 1e-9);
      Vec3 chord1 = uprightFront.subtract(backChordUprightLead);
      assertEquals(0.0, chord1.dot(normal), 1e-9);
      assertTrue(chord1.normalize().distanceTo(forward) < 1e-9);

      // Mixed carriage: leading hanging, trailing upright (flipSecond = true).
      Vec3 backChordHangingLead = SpatialPose.wheelAnchor(pBack, normal, false, flipSecond);
      Vec3 backPhysicalUpright = SpatialPose.wheelAnchor(pBack, normal, false, false);
      assertTrue(backPhysicalUpright.distanceTo(pBack.add(normal)) < 1e-9);
      Vec3 chord2 = hangingFront.subtract(backChordHangingLead);
      assertEquals(0.0, chord2.dot(normal), 1e-9);
      assertTrue(chord2.normalize().distanceTo(forward) < 1e-9);
    }
  }
}
