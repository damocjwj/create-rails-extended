/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track.spatial;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.damoc.morerailangle.client.SpatialCurveRenderer;
import com.damoc.morerailangle.track.TrackStyle;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class SpatialCurveRendererTest {
  @Test
  void parallelTransportRollStepZeroOnPurePitchAndExactOnAxialTwist() {
    Vec3 tPitch0 = new Vec3(0, 0, 1);
    Vec3 nPitch0 = new Vec3(0, 1, 0);
    double pitch = Math.toRadians(20.0);
    Vec3 tPitch1 = new Vec3(0, Math.sin(pitch), Math.cos(pitch));
    Vec3 nPitch1 = new Vec3(0, Math.cos(pitch), -Math.sin(pitch));
    assertEquals(
        0.0, SpatialCurveRenderer.rollStepRadians(tPitch0, nPitch0, tPitch1, nPitch1), 1e-9);

    double yaw = Math.toRadians(25.0);
    Vec3 tYaw1 = new Vec3(Math.sin(yaw), 0, Math.cos(yaw));
    assertEquals(0.0, SpatialCurveRenderer.rollStepRadians(tPitch0, nPitch0, tYaw1, nPitch0), 1e-9);

    double twist = Math.toRadians(12.0);
    Vec3 nTwist = new Vec3(Math.sin(twist), Math.cos(twist), 0);
    assertEquals(
        twist, SpatialCurveRenderer.rollStepRadians(tPitch0, nPitch0, tPitch0, nTwist), 1e-9);

    // Combined 3D pitch + axial roll: rollStepRadians isolates pure axial twist.
    Vec3 sidePitch = tPitch1.cross(nPitch1).normalize();
    Vec3 nCombined = nPitch1.scale(Math.cos(twist)).add(sidePitch.scale(Math.sin(twist)));
    assertEquals(
        twist, SpatialCurveRenderer.rollStepRadians(tPitch0, nPitch0, tPitch1, nCombined), 1e-9);
  }

  @Test
  void adaptiveSubdivisionsScaleWithTwistGaugeAndPhantomCap() {
    TrackStyle standard = TrackStyle.STANDARD;
    TrackStyle monorail = new TrackStyle(0.0, 0.5, 1.0, true, false);
    TrackStyle wide = new TrackStyle(1.465, 1.875, 0.25, false, false);
    TrackStyle phantom = new TrackStyle(TrackStyle.STANDARD_RAIL_OFFSET, 1.375, 0.25, false, true);

    assertEquals(
        1,
        SpatialCurveRenderer.computeSubdivisions(
            Math.toRadians(0.0), Math.toRadians(2.0), standard));

    // Peak smoothstep roll step on an 8-block 90-degree twist (16 segments): ~1.5 * 90 / 16 =
    // 8.4375 deg.
    double peak90 = Math.toRadians(8.4375);
    int stdSubs = SpatialCurveRenderer.computeSubdivisions(peak90, 0.0, standard);
    int monoSubs = SpatialCurveRenderer.computeSubdivisions(peak90, 0.0, monorail);
    int wideSubs = SpatialCurveRenderer.computeSubdivisions(peak90, 0.0, wide);
    int phantomSubs = SpatialCurveRenderer.computeSubdivisions(peak90, 0.0, phantom);
    assertEquals(6, stdSubs);
    assertEquals(7, monoSubs);
    assertEquals(9, wideSubs);
    assertEquals(4, phantomSubs);
    assertTrue(Math.toDegrees(peak90 / stdSubs) < 1.6);
    assertTrue(Math.toDegrees(peak90 / monoSubs) < 1.6);
    assertTrue(Math.toDegrees(peak90 / wideSubs) < 1.6);
    assertTrue(Math.toDegrees(peak90 / phantomSubs) < 2.2);

    // 120-degree twist hits upper cap of 10 on wide gauge and 4 on phantom.
    double peak120 = Math.toRadians(12.0);
    assertEquals(10, SpatialCurveRenderer.computeSubdivisions(peak120, 0.0, wide));
    assertEquals(4, SpatialCurveRenderer.computeSubdivisions(peak120, 0.0, phantom));
  }

  @Test
  void helicalMonorailAndDualRailStrandsEliminateSteppedDiscontinuity() {
    Vec3 p0 = Vec3.ZERO;
    Vec3 p1 = new Vec3(0, 0, 8);
    Vec3 a1 = new Vec3(0, 0, 1);
    Vec3 a2 = new Vec3(0, 0, -1);
    Vec3 n1 = new Vec3(0, 1, 0);
    Vec3 n2 = new Vec3(1, 0, 0);
    int segments = 16;
    double handleLen = 8.0 / 3.0;

    double maxRoll = 0.0;
    Vec3 prevN = null;
    for (int i = 0; i <= segments; i++) {
      Vec3 n =
          SpatialCurves.evaluateNormal(
              p0, p1, a1, a2, n1, n2, handleLen, segments, i / (double) segments);
      if (prevN != null) {
        maxRoll = Math.max(maxRoll, SpatialCurveRenderer.rollStepRadians(a1, prevN, a1, n));
      }
      prevN = n;
    }

    TrackStyle standard = TrackStyle.STANDARD;
    TrackStyle monorail = new TrackStyle(0.0, 0.5, 1.0, true, false);
    int kMono = SpatialCurveRenderer.computeSubdivisions(maxRoll, 0.0, monorail);
    int kStd = SpatialCurveRenderer.computeSubdivisions(maxRoll, 0.0, standard);

    int mMono = segments * kMono;
    Vec3[] monoTopPoints = new Vec3[mMono + 1];
    Vec3[] monoNormals = new Vec3[mMono + 1];
    double helicalLength = 0.0;
    for (int i = 0; i <= mMono; i++) {
      double u = i / (double) mMono;
      Vec3 n = SpatialCurves.evaluateNormal(p0, p1, a1, a2, n1, n2, handleLen, segments, u);
      monoNormals[i] = n;
      monoTopPoints[i] = new Vec3(0, 0, 8.0 * u).add(n.scale(0.8125));
      if (i > 0) {
        helicalLength += monoTopPoints[i].distanceTo(monoTopPoints[i - 1]);
      }
    }
    assertTrue(
        helicalLength > 8.08,
        "Expected true helical top flange length > 8.08, got " + helicalLength);

    PoseStack.Pose[] monoPoses =
        SpatialCurveRenderer.bakeStrandPoses(
            monoTopPoints, monoNormals, 0.0f, false, 0.27, 0.01875, false);
    assertMaxStepAndClosure(monoPoses, 0.0, 8.0, 0.25, 0.0f, 0.01875);

    int mStd = segments * kStd;
    Vec3[] railPoints = new Vec3[mStd + 1];
    Vec3[] railNormals = new Vec3[mStd + 1];
    for (int i = 0; i <= mStd; i++) {
      double u = i / (double) mStd;
      Vec3 n = SpatialCurves.evaluateNormal(p0, p1, a1, a2, n1, n2, handleLen, segments, u);
      Vec3 side = n.cross(a1).normalize();
      railNormals[i] = n;
      railPoints[i] =
          new Vec3(0, 0, 8.0 * u)
              .add(n.scale(SpatialCurveRenderer.RAIL_OFFSET_Y))
              .add(side.scale(TrackStyle.STANDARD_RAIL_OFFSET));
    }
    PoseStack.Pose[] railPoses =
        SpatialCurveRenderer.bakeStrandPoses(
            railPoints, railNormals, -0.12890625f, false, 0.22, 0.01875, false);
    assertMaxStepAndClosure(railPoses, 0.0, 8.0, 0.25, -0.12890625f, 0.01875);
  }

  private static void assertMaxStepAndClosure(
      PoseStack.Pose[] poses,
      double startZ,
      double endZ,
      double cornerRadius,
      float baseLocalY,
      double endTuck) {
    Vector3f startCorner =
        poses[0].pose().transformPosition(0.0f, -baseLocalY, 0.0f, new Vector3f());
    Vector3f endCorner =
        poses[poses.length - 1].pose().transformPosition(0.0f, -baseLocalY, 0.5f, new Vector3f());
    assertEquals(startZ - 0.03125, startCorner.z, 1e-4);
    assertEquals(endZ + endTuck, endCorner.z, 1e-4);

    double maxQuatAngle = 0.0;
    double minOverlap = Double.POSITIVE_INFINITY;
    double maxOverlap = Double.NEGATIVE_INFINITY;
    double maxTransverseStep = 0.0;
    Quaternionf qPrev = new Quaternionf();
    Quaternionf qCurr = new Quaternionf();
    Vector3f forward = new Vector3f();
    for (int i = 1; i < poses.length; i++) {
      poses[i - 1].normal().getUnnormalizedRotation(qPrev).normalize();
      poses[i].normal().getUnnormalizedRotation(qCurr).normalize();
      double angle = 2.0 * Math.acos(Math.clamp(Math.abs(qPrev.dot(qCurr)), 0.0, 1.0));
      maxQuatAngle = Math.max(maxQuatAngle, angle);

      Vector3f prevEnd =
          poses[i - 1].pose().transformPosition((float) cornerRadius, 0.0f, 0.5f, new Vector3f());
      Vector3f currStart =
          poses[i].pose().transformPosition((float) cornerRadius, 0.0f, 0.0f, new Vector3f());
      Vector3f delta = prevEnd.sub(currStart, new Vector3f());
      poses[i].normal().transform(forward.set(0.0f, 0.0f, 1.0f)).normalize();
      double overlap = delta.dot(forward);
      minOverlap = Math.min(minOverlap, overlap);
      maxOverlap = Math.max(maxOverlap, overlap);
      Vector3f transverse = new Vector3f(delta).fma((float) -overlap, forward);
      maxTransverseStep = Math.max(maxTransverseStep, transverse.length());
    }
    assertTrue(
        maxQuatAngle < Math.toRadians(1.6),
        "Max quaternion step too large: " + Math.toDegrees(maxQuatAngle) + " deg");
    assertTrue(
        minOverlap > 0.0, "Expected strictly positive longitudinal overlap, got " + minOverlap);
    assertTrue(maxOverlap < 0.016, "Longitudinal overlap too large: " + maxOverlap + " blocks");
    assertTrue(
        maxTransverseStep < 0.007,
        "Interior transverse cross-section step too large: " + maxTransverseStep + " blocks");
  }

  @Test
  void hermiteTwistSplineMatchesContinuousRollVelocityAndReversalSymmetry() {
    double expectedRate = (Math.PI * 0.5) / 10.0;
    double[] openRates =
        SpatialTrackSmoothing.computeNodeTwistRates(
            new double[] {10, 10, 10, 10},
            new double[] {Math.PI * 0.5, Math.PI * 0.5, Math.PI * 0.5, Math.PI * 0.5},
            false);
    assertEquals(5, openRates.length);
    assertEquals(0.0, openRates[0], 1e-12);
    assertEquals(0.0, openRates[4], 1e-12);
    for (int i = 1; i <= 3; i++) {
      assertEquals(expectedRate, openRates[i], 1e-12);
    }

    double[] loopRates =
        SpatialTrackSmoothing.computeNodeTwistRates(
            new double[] {10, 10, 10, 10},
            new double[] {Math.PI * 0.5, Math.PI * 0.5, Math.PI * 0.5, Math.PI * 0.5},
            true);
    assertEquals(4, loopRates.length);
    for (int i = 0; i < 4; i++) {
      assertEquals(expectedRate, loopRates[i], 1e-12);
    }

    double[] reversedSign =
        SpatialTrackSmoothing.computeNodeTwistRates(
            new double[] {10, 10}, new double[] {Math.PI * 0.5, -Math.PI * 0.5}, false);
    assertEquals(0.0, reversedSign[1], 1e-12);

    double[] zeroToTwist =
        SpatialTrackSmoothing.computeNodeTwistRates(
            new double[] {10, 10}, new double[] {0.0, Math.PI * 0.5}, false);
    assertEquals(0.0, zeroToTwist[1], 1e-12);

    // 2-span straight barrel roll: P0(0,0,0 UP) -> P1(0,0,10 WEST) -> P2(0,0,20 DOWN).
    Vec3 p0 = new Vec3(0, 0, 0);
    Vec3 p1 = new Vec3(0, 0, 10);
    Vec3 p2 = new Vec3(0, 0, 20);
    Vec3 fwd = new Vec3(0, 0, 1);
    Vec3 bwd = new Vec3(0, 0, -1);
    Vec3 n0 = new Vec3(0, 1, 0);
    Vec3 n1 = new Vec3(-1, 0, 0);
    Vec3 n2 = new Vec3(0, -1, 0);
    double h = 10.0 / 3.0;
    int segs = 20;
    double dt = 0.001;
    double ds = 10.0 * dt;

    // Unsmoothed (0, 0) rates brake roll velocity to ~0 at P1.
    Vec3 uLeft0 =
        SpatialCurves.evaluateNormal(p0, p1, fwd, bwd, n0, n1, h, segs, 0.0, 0.0, 1.0 - dt);
    Vec3 uLeft1 = SpatialCurves.evaluateNormal(p0, p1, fwd, bwd, n0, n1, h, segs, 0.0, 0.0, 1.0);
    double unsmoothedLeftVel = Math.acos(Math.clamp(uLeft0.dot(uLeft1), -1.0, 1.0)) / ds;
    assertTrue(
        unsmoothedLeftVel < 0.01, "Expected smoothstep brake < 0.01, got " + unsmoothedLeftVel);

    // Smoothed rates match continuous roll velocity across P1 and preserve reversal symmetry.
    double[] twoSpanRates =
        SpatialTrackSmoothing.computeNodeTwistRates(
            new double[] {10, 10}, new double[] {Math.PI * 0.5, Math.PI * 0.5}, false);
    Vec3 sLeft0 =
        SpatialCurves.evaluateNormal(
            p0, p1, fwd, bwd, n0, n1, h, segs, twoSpanRates[0], twoSpanRates[1], 1.0 - dt);
    Vec3 sLeft1 =
        SpatialCurves.evaluateNormal(
            p0, p1, fwd, bwd, n0, n1, h, segs, twoSpanRates[0], twoSpanRates[1], 1.0);
    Vec3 sRight0 =
        SpatialCurves.evaluateNormal(
            p1, p2, fwd, bwd, n1, n2, h, segs, twoSpanRates[1], twoSpanRates[2], 0.0);
    Vec3 sRight1 =
        SpatialCurves.evaluateNormal(
            p1, p2, fwd, bwd, n1, n2, h, segs, twoSpanRates[1], twoSpanRates[2], dt);
    double leftVel = Math.acos(Math.clamp(sLeft0.dot(sLeft1), -1.0, 1.0)) / ds;
    double rightVel = Math.acos(Math.clamp(sRight0.dot(sRight1), -1.0, 1.0)) / ds;
    assertEquals(expectedRate, leftVel, 1e-3);
    assertEquals(expectedRate, rightVel, 1e-3);
    assertEquals(leftVel, rightVel, 1e-3);

    for (double t : new double[] {0.0, 0.17, 0.43, 0.71, 1.0}) {
      Vec3 forwardEval =
          SpatialCurves.evaluateNormal(
              p0, p1, fwd, bwd, n0, n1, h, segs, twoSpanRates[0], twoSpanRates[1], t);
      Vec3 reverseEval =
          SpatialCurves.evaluateNormal(
              p1, p0, bwd, fwd, n1, n0, h, segs, twoSpanRates[1], twoSpanRates[0], 1.0 - t);
      assertTrue(
          forwardEval.distanceTo(reverseEval) < 1e-9,
          "Reversal symmetry violated at t=" + t + ": " + forwardEval + " vs " + reverseEval);
    }
  }
}
