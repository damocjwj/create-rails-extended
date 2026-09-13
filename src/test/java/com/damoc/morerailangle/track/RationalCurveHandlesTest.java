/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class RationalCurveHandlesTest {
  @Test
  void reportedPortsGiveTheSameCubicInBothDirections() {
    Vec3 a = RationalAxis.X1_Z6.unit(1), b = RationalAxis.X2_Z1.unit(-1);
    // Geometry regression, not an assertion that Create accepts this short placement.
    Vec3 p = a.scale(.5), q = new Vec3(6, 0, 6).add(b.scale(.5));
    assertReversible(p, q, a, b);
  }

  @Test
  void allRationalAxesAndSignedPairsAreReversible() {
    Vec3 origin = new Vec3(-83.5, 4, -47.5);
    for (var first : RationalAxis.values())
      for (var second : RationalAxis.values())
        for (int sign : new int[] {-1, 1}) {
          Vec3 a = first.unit(1), b = second.unit(sign);
          if (Math.abs(a.dot(b)) > 1 - 1e-8) continue;
          Vec3 end = origin.add(a.scale(7)).subtract(b.scale(4));
          assertReversible(origin, end, a, b);
        }
  }

  @Test
  void circleFitMatchesNativeCircleAndBoundsUnequalTangents() {
    Vec3 a = RationalAxis.X1_Z6.unit(1), b = RationalAxis.X2_Z1.unit(-1);
    Vec3 p = Vec3.ZERO, q = a.scale(7).subtract(b.scale(7));
    var fit = RationalCurveHandles.fit(p, q, a, b);
    assertNotNull(fit);
    double theta = Math.acos(-a.dot(b));
    assertEquals(7 / Math.tan(theta / 2), fit.radius(), 1e-10);
    assertEquals(fit.radius() * 4 / 3 * Math.tan(theta / 4), fit.handleLength(), 1e-10);
    var unequal = RationalCurveHandles.fit(p, a.scale(1).subtract(b.scale(20)), a, b);
    assertNotNull(unequal);
    assertTrue(unequal.handleLength() <= 1 + 1e-10);
  }

  @Test
  void stockSlopesParallelAndInvalidGeometryBypass() {
    assertNull(
        RationalCurveHandles.fit(
            Vec3.ZERO, new Vec3(7, 0, 7), new Vec3(1, 0, 0), new Vec3(0, 0, -1)));
    Vec3 a = RationalAxis.X1_Z6.unit(1), b = RationalAxis.X2_Z1.unit(-1);
    assertNull(RationalCurveHandles.fit(Vec3.ZERO, new Vec3(6, 1, 7), a, b));
    assertNull(RationalCurveHandles.fit(Vec3.ZERO, new Vec3(6, 0, 7), a.add(0, .1, 0), b));
    assertNull(RationalCurveHandles.fit(Vec3.ZERO, a.scale(9), a, a.scale(-1)));
    assertNull(RationalCurveHandles.fit(Vec3.ZERO, a.scale(-7).subtract(b.scale(4)), a, b));
  }

  private static void assertReversible(Vec3 p, Vec3 q, Vec3 a, Vec3 b) {
    var forward = RationalCurveHandles.fit(p, q, a, b);
    var reverse = RationalCurveHandles.fit(q, p, b, a);
    assertNotNull(forward);
    assertNotNull(reverse);
    assertEquals(forward.handleLength(), reverse.handleLength(), 1e-10);
    assertEquals(forward.radius(), reverse.radius(), 1e-10);
    for (int i = 0; i <= 32; i++) {
      double t = i / 32.0;
      assertEquals(
          0,
          point(p, q, a, b, forward.handleLength(), t)
              .distanceTo(point(q, p, b, a, reverse.handleLength(), 1 - t)),
          1e-10);
    }
  }

  private static Vec3 point(Vec3 p, Vec3 q, Vec3 a, Vec3 b, double h, double t) {
    double s = 1 - t;
    return p.scale(s * s * s)
        .add(p.add(a.scale(h)).scale(3 * s * s * t))
        .add(q.add(b.scale(h)).scale(3 * s * t * t))
        .add(q.scale(t * t * t));
  }
}
