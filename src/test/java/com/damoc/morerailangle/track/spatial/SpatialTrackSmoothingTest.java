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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class SpatialTrackSmoothingTest {
  private static Vec3 curvatureAt(Vec3 p0, Vec3 p1, Vec3 a0, Vec3 a1, double h, double u) {
    Vec3 c0 = p0.add(a0.scale(h));
    Vec3 c1 = p1.add(a1.scale(h));
    Vec3 v1 = SpatialCurves.bezierDerivative(p0, p1, c0, c1, u);
    Vec3 v2 = SpatialCurves.bezierSecondDerivative(p0, p1, c0, c1, u);
    double speedSq = v1.lengthSqr();
    Vec3 t = v1.normalize();
    Vec3 perp = v2.subtract(t.scale(v2.dot(t)));
    return perp.scale(1.0 / speedSq);
  }

  private static double maxCurvatureJump(List<Vec3> pts, List<Vec3> tangents, boolean closedLoop) {
    int count = pts.size();
    int spanCount = closedLoop ? count : count - 1;
    double[] handles = new double[spanCount];
    for (int e = 0; e < spanCount; e++) {
      int next = closedLoop ? (e + 1) % count : e + 1;
      handles[e] =
          SpatialCurveHandles.fitSpatial(
                  pts.get(e), pts.get(next), tangents.get(e), tangents.get(next).scale(-1.0))
              .handleLength();
    }
    double maxJump = 0.0;
    int start = closedLoop ? 0 : 1;
    int end = closedLoop ? count : count - 1;
    for (int i = start; i < end; i++) {
      int prev = (i - 1 + count) % count;
      int next = (i + 1) % count;
      int eIn = closedLoop ? prev : i - 1;
      int eOut = i;
      Vec3 kIn =
          curvatureAt(
              pts.get(prev),
              pts.get(i),
              tangents.get(prev),
              tangents.get(i).scale(-1.0),
              handles[eIn],
              1.0);
      Vec3 kOut =
          curvatureAt(
              pts.get(i),
              pts.get(next),
              tangents.get(i),
              tangents.get(next).scale(-1.0),
              handles[eOut],
              0.0);
      maxJump = Math.max(maxJump, kIn.distanceTo(kOut));
    }
    return maxJump;
  }

  private static double minSpanRadius(List<Vec3> pts, List<Vec3> tangents, boolean closedLoop) {
    int count = pts.size();
    int spanCount = closedLoop ? count : count - 1;
    double minR = Double.POSITIVE_INFINITY;
    for (int e = 0; e < spanCount; e++) {
      int next = closedLoop ? (e + 1) % count : e + 1;
      Vec3 a0 = tangents.get(e);
      Vec3 a1 = tangents.get(next).scale(-1.0);
      double h = SpatialCurveHandles.fitSpatial(pts.get(e), pts.get(next), a0, a1).handleLength();
      minR = Math.min(minR, SpatialCurves.minimumRadius(pts.get(e), pts.get(next), a0, a1, h, 64));
    }
    return minR;
  }

  @Test
  void innerAndOuterHelicesAchieveSmoothCurvatureAndWideRadii() {
    List<Vec3> innerPts =
        List.of(
            new Vec3(0.5, 80.0, 0.5).add(new Vec3(2, 0, 1).normalize().scale(0.5)),
            new Vec3(14.5, 92.5, 13.0),
            new Vec3(28.5, 105.0, 0.5),
            new Vec3(42.5, 92.5, -12.0),
            new Vec3(56.5, 80.0, 0.5).subtract(new Vec3(2, 0, 1).normalize().scale(0.5)));
    Vec3 tInner = new Vec3(2, 0, 1).normalize();
    List<Vec3> innerT = SpatialTrackSmoothing.relaxChainTangents(innerPts, tInner, tInner, false);
    assertTrue(
        maxCurvatureJump(innerPts, innerT, false) < 1e-3,
        "Inner helix curvature jump too large: " + maxCurvatureJump(innerPts, innerT, false));
    assertTrue(
        minSpanRadius(innerPts, innerT, false) > 13.8,
        "Inner helix min radius too tight: " + minSpanRadius(innerPts, innerT, false));

    List<Vec3> outerPts =
        List.of(
            new Vec3(0.5, 110.0, 0.5).add(new Vec3(4, 0, 3).normalize().scale(0.5)),
            new Vec3(14.5, 100.5, 10.0),
            new Vec3(28.5, 91.0, 0.5),
            new Vec3(42.5, 100.5, -9.0),
            new Vec3(56.5, 110.0, 0.5).subtract(new Vec3(4, 0, 3).normalize().scale(0.5)));
    Vec3 tOuter = new Vec3(4, 0, 3).normalize();
    List<Vec3> outerT = SpatialTrackSmoothing.relaxChainTangents(outerPts, tOuter, tOuter, false);
    assertTrue(
        maxCurvatureJump(outerPts, outerT, false) < 1e-3,
        "Outer helix curvature jump too large: " + maxCurvatureJump(outerPts, outerT, false));
    assertTrue(
        minSpanRadius(outerPts, outerT, false) > 15.5,
        "Outer helix min radius too tight: " + minSpanRadius(outerPts, outerT, false));
  }

  @Test
  void twoTurnZeroDegreeHelixIsG2SmoothWithWideRadius() {
    int pitch = 14;
    int radius = 10;
    List<Vec3> pts = new ArrayList<>();
    pts.add(new Vec3(0.5, 0.0, 0.0));
    for (int i = 1; i <= 7; i++) {
      double angle = i * Math.PI / 2.0;
      pts.add(
          new Vec3(i * pitch + 0.5, radius * (1.0 - Math.cos(angle)), radius * Math.sin(angle)));
    }
    pts.add(new Vec3(8 * pitch + 0.5, 0.0, 0.0));
    Vec3 xo = new Vec3(1, 0, 0);
    List<Vec3> tangents = SpatialTrackSmoothing.relaxChainTangents(pts, xo, xo, false);
    double jump = maxCurvatureJump(pts, tangents, false);
    double minR = minSpanRadius(pts, tangents, false);
    double interiorMinR = minSpanRadius(pts.subList(2, 7), tangents.subList(2, 7), false);
    assertTrue(jump < 1e-3, "2-turn 0-deg helix curvature jump too large: " + jump);
    assertTrue(minR > 7.5, "2-turn 0-deg helix transition radius too tight: " + minR);
    assertTrue(
        interiorMinR > 16.0, "2-turn 0-deg helix interior radius too tight: " + interiorMinR);
  }

  @Test
  void closedVerticalCircleConvergesToExactCircularTangents() {
    List<Vec3> circle =
        List.of(new Vec3(0, -10, 0), new Vec3(0, 0, 10), new Vec3(0, 10, 0), new Vec3(0, 0, -10));
    List<Vec3> tangents = SpatialTrackSmoothing.relaxChainTangents(circle, null, null, true);
    List<Vec3> expected =
        List.of(new Vec3(0, 0, 1), new Vec3(0, 1, 0), new Vec3(0, 0, -1), new Vec3(0, -1, 0));
    for (int i = 0; i < 4; i++) {
      assertEquals(expected.get(i).x, tangents.get(i).x, 1e-6);
      assertEquals(expected.get(i).y, tangents.get(i).y, 1e-6);
      assertEquals(expected.get(i).z, tangents.get(i).z, 1e-6);
    }
  }

  @Test
  void relaxationIsBitSymmetricUnderReversalAndCyclicShift() {
    List<Vec3> pts =
        List.of(
            new Vec3(0.5, 80.0, 0.5),
            new Vec3(14.5, 92.0, 12.0),
            new Vec3(28.5, 104.0, 0.5),
            new Vec3(42.5, 92.0, -11.0),
            new Vec3(56.5, 80.0, 0.5));
    Vec3 tStart = new Vec3(2, 0, 1).normalize();
    Vec3 tEnd = new Vec3(1, 0, 0);
    List<Vec3> fwd = SpatialTrackSmoothing.relaxChainTangents(pts, tStart, tEnd, false);

    List<Vec3> revPts = new ArrayList<>(pts);
    Collections.reverse(revPts);
    List<Vec3> rev =
        SpatialTrackSmoothing.relaxChainTangents(
            revPts, tEnd.scale(-1.0), tStart.scale(-1.0), false);
    for (int i = 0; i < pts.size(); i++) {
      Vec3 expected = fwd.get(pts.size() - 1 - i).scale(-1.0);
      assertTrue(
          rev.get(i).distanceTo(expected) < 1e-10,
          "Open chain reversal mismatch at " + i + ": " + rev.get(i) + " vs " + expected);
    }

    List<Vec3> loop =
        List.of(new Vec3(0, -10, 0), new Vec3(2, 0, 10), new Vec3(0, 11, 1), new Vec3(-1, 1, -10));
    List<Vec3> loopA = SpatialTrackSmoothing.relaxChainTangents(loop, null, null, true);
    List<Vec3> shifted = List.of(loop.get(2), loop.get(3), loop.get(0), loop.get(1));
    List<Vec3> loopB = SpatialTrackSmoothing.relaxChainTangents(shifted, null, null, true);
    for (int i = 0; i < 4; i++) {
      assertTrue(loopA.get((i + 2) % 4).distanceTo(loopB.get(i)) < 1e-10);
    }
  }
}
