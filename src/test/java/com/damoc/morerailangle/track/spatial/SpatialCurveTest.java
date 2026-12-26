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

import com.simibubi.create.content.trains.track.TrackShape;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class SpatialCurveTest {
  @Test
  void allSixPlanesAreRightHandedOrthonormalAndInvertible() {
    for (Direction face : Direction.values()) {
      Vec3 x = SpatialPlane.axisX(face);
      Vec3 y = SpatialPlane.axisY(face);
      Vec3 z = SpatialPlane.axisZ(face);
      assertTrue(y.distanceTo(Vec3.atLowerCornerOf(face.getNormal())) < 1e-12);
      assertTrue(x.cross(y).distanceTo(z) < 1e-12, "Non-right-handed basis for " + face);
      double det = new Matrix3d(x.x, x.y, x.z, y.x, y.y, y.z, z.x, z.y, z.z).determinant();
      assertEquals(1.0, det, 1e-12);
      Vec3 sample = new Vec3(1.25, -2.5, 0.75);
      Vec3 world = SpatialPlane.toWorldVector(face, sample);
      assertTrue(SpatialPlane.toLocalVector(face, world).distanceTo(sample) < 1e-12);
      for (TrackShape shape : SpatialPlane.IN_PLANE_SHAPES) {
        Vec3 worldAxis = SpatialPlane.toWorldVector(face, shape.getAxes().getFirst());
        assertEquals(shape, SpatialPlane.matchShape(face, worldAxis));
      }
    }
  }

  @Test
  void modelRotationAlignsVerticalSegmentsWithoutGimbalLock() {
    for (Vec3 forward :
        new Vec3[] {new Vec3(0, 1, 0), new Vec3(0, -1, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1)}) {
      Vec3 up = Math.abs(forward.y) > 0.5 ? new Vec3(-1, 0, 0) : new Vec3(0, -1, 0);
      Quaternionf q = SpatialFrame.modelRotation(forward, up);
      Vector3f mappedZ = q.transform(new Vector3f(0, 0, 1));
      Vector3f mappedY = q.transform(new Vector3f(0, 1, 0));
      assertTrue(new Vec3(mappedZ.x, mappedZ.y, mappedZ.z).distanceTo(forward) < 1e-5);
      assertTrue(new Vec3(mappedY.x, mappedY.y, mappedY.z).distanceTo(up) < 1e-5);
    }
  }

  @Test
  void spatialHandlesMatchAnalyticQuarterCircleAndAreSymmetric() {
    SpatialCurveHandles.enterSpatialResolve();
    try {
      Vec3 s = new Vec3(64, 80, 0.5);
      Vec3 e = new Vec3(80, 96, 0.5);
      Vec3 a = new Vec3(1, 0, 0);
      Vec3 b = new Vec3(0, -1, 0);
      var fit1 = SpatialCurveHandles.fit(s, e, a, b);
      var fit2 = SpatialCurveHandles.fit(e, s, b, a);
      assertNotNull(fit1);
      assertNotNull(fit2);
      assertEquals(16.0, fit1.radius(), 1e-9);
      assertEquals(fit1.radius(), fit2.radius(), 1e-12);
      assertEquals(fit1.handleLength(), fit2.handleLength(), 1e-12);
      assertEquals(4.0 / 3.0 * Math.tan(Math.PI / 8.0) * 16.0, fit1.handleLength(), 1e-9);
    } finally {
      SpatialCurveHandles.exitSpatialResolve();
    }
  }

  @Test
  void rmfNormalsAreReversalSymmetricAcrossClimbRollCorkscrewAndLoop() {
    record Case(Vec3 s1, Vec3 s2, Vec3 a1, Vec3 a2, Vec3 n1, Vec3 n2) {}
    Case[] cases = {
      new Case(
          new Vec3(64, 80, 0.5),
          new Vec3(80, 96, 0.5),
          new Vec3(1, 0, 0),
          new Vec3(0, -1, 0),
          new Vec3(0, 1, 0),
          new Vec3(-1, 0, 0)),
      new Case(
          new Vec3(64, 80, 160.5),
          new Vec3(96, 80.5, 161.0),
          new Vec3(1, 0, 0),
          new Vec3(-1, 0, 0),
          new Vec3(0, 1, 0),
          new Vec3(0, 0, -1)),
      new Case(
          new Vec3(0.5, 80, 0.5),
          new Vec3(20.5, 90, 14.5),
          new Vec3(1, 0, 0),
          new Vec3(0, -1, 0),
          new Vec3(0, 1, 0),
          new Vec3(0, 0, 1)),
      new Case(
          new Vec3(0.5, 80, 0.5),
          new Vec3(0.5, 128, 0.5),
          new Vec3(1, 0, 0),
          new Vec3(1, 0, 0),
          new Vec3(0, 1, 0),
          new Vec3(0, -1, 0))
    };

    SpatialCurveHandles.enterSpatialResolve();
    try {
      for (Case c : cases) {
        double h1 = SpatialCurveHandles.fit(c.s1, c.s2, c.a1, c.a2).handleLength();
        double h2 = SpatialCurveHandles.fit(c.s2, c.s1, c.a2, c.a1).handleLength();
        assertEquals(h1, h2, 1e-12);
        for (int i = 0; i <= 128; i++) {
          double t = i / 128.0;
          Vec3 n1 = SpatialCurves.evaluateNormal(c.s1, c.s2, c.a1, c.a2, c.n1, c.n2, h1, 64, t);
          Vec3 n2 =
              SpatialCurves.evaluateNormal(c.s2, c.s1, c.a2, c.a1, c.n2, c.n1, h2, 64, 1.0 - t);
          double deg = Math.toDegrees(2.0 * Math.asin(Math.min(1.0, n1.distanceTo(n2) * 0.5)));
          assertTrue(deg < 1e-10, "Normal asymmetry " + deg + " deg at t=" + t);
          assertEquals(1.0, n1.length(), 1e-12);
        }
      }
    } finally {
      SpatialCurveHandles.exitSpatialResolve();
    }
  }
}
