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

import com.damoc.morerailangle.track.RationalAxis;
import com.damoc.morerailangle.track.RationalCurveHandles;
import com.simibubi.create.content.trains.track.BezierConnection;
import java.util.List;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

final class SpatialHelixAndHandlesTest {
  private static final double MIN_RADIUS = 5.5;
  private static final double MAX_TWIST_RADIANS = Math.toRadians(125.0);

  @Test
  void spatialHandleFitIsBitIdenticalUnderEndpointSwap() {
    List<Vec3[]> cases =
        List.of(
            // Skew 3D ramp: ground XO to 2:1 wall
            new Vec3[] {
              new Vec3(0, 0, 0),
              new Vec3(14, 1, 6),
              new Vec3(1, 0, 0),
              SpatialPlane.toWorldVector(Direction.NORTH, RationalAxis.X2_Z1.vector())
                  .normalize()
                  .scale(-1)
            },
            // Parallel-tangent 0-degree helix quarter turn
            new Vec3[] {
              new Vec3(0, 0, 0), new Vec3(14, 12, 12), new Vec3(1, 0, 0), new Vec3(-1, 0, 0)
            },
            // Outer helix quarter turn (4:3)
            new Vec3[] {
              new Vec3(0, 10, 0),
              new Vec3(14, 0, 10),
              SpatialPlane.toWorldVector(Direction.UP, RationalAxis.X4_Z3.vector()).normalize(),
              SpatialPlane.toWorldVector(Direction.SOUTH, RationalAxis.X4_Z3.vector())
                  .normalize()
                  .scale(-1)
            },
            // Outer overhang >90 deg U-wrap
            new Vec3[] {
              new Vec3(0, 0, 0), new Vec3(0, -14, 0), new Vec3(0, 0, 1), new Vec3(0, 0, 1)
            });
    for (Vec3[] c : cases) {
      RationalCurveHandles.Fit f1 = SpatialCurveHandles.fitSpatial(c[0], c[1], c[2], c[3]);
      RationalCurveHandles.Fit f2 = SpatialCurveHandles.fitSpatial(c[1], c[0], c[3], c[2]);
      assertEquals(
          Double.doubleToLongBits(f1.handleLength()),
          Double.doubleToLongBits(f2.handleLength()),
          "handleLength must be bit-identical under swap");
      assertEquals(
          Double.doubleToLongBits(f1.radius()),
          Double.doubleToLongBits(f2.radius()),
          "radius must be bit-identical under swap");
    }
    for (RationalAxis axis : RationalAxis.values()) {
      Vec3 a0 = SpatialPlane.toWorldVector(Direction.UP, axis.vector()).normalize();
      Vec3 a1 = SpatialPlane.toWorldVector(Direction.NORTH, axis.vector()).normalize().scale(-1.0);
      Vec3 p0 = new Vec3(0, 0, 0);
      Vec3 p1 = new Vec3(14, 12, 12);
      RationalCurveHandles.Fit f1 = SpatialCurveHandles.fitSpatial(p0, p1, a0, a1);
      RationalCurveHandles.Fit f2 = SpatialCurveHandles.fitSpatial(p1, p0, a1, a0);
      assertEquals(
          Double.doubleToLongBits(f1.handleLength()), Double.doubleToLongBits(f2.handleLength()));
    }
  }

  @Test
  void preservesCoplanarArcAndPerpendicularULoop() {
    RationalCurveHandles.Fit arc =
        SpatialCurveHandles.fitSpatial(
            new Vec3(0, 0, 0), new Vec3(10, 0, 10), new Vec3(1, 0, 0), new Vec3(0, 0, -1));
    assertEquals(10.0, arc.radius(), 1e-6);
    assertEquals((4.0 / 3.0) * 10.0 * Math.tan(Math.PI / 8.0), arc.handleLength(), 1e-6);

    RationalCurveHandles.Fit uLoop =
        SpatialCurveHandles.fitSpatial(
            new Vec3(0, 0, 0), new Vec3(0, 16, 0), new Vec3(1, 0, 0), new Vec3(1, 0, 0));
    assertEquals(8.0, uLoop.radius(), 1e-6);
    assertEquals((4.0 / 3.0) * 8.0, uLoop.handleLength(), 1e-6);
  }

  @Test
  void skewRampDoesNotCollapseAndParallelAxisSBendIsContinuous() {
    Vec3 p0 = new Vec3(0, 0, 0);
    Vec3 p1 = new Vec3(14, 1, 6);
    Vec3 a0 = new Vec3(1, 0, 0);
    Vec3 a1 =
        SpatialPlane.toWorldVector(Direction.NORTH, RationalAxis.X2_Z1.vector())
            .normalize()
            .scale(-1.0);
    RationalCurveHandles.Fit skew = SpatialCurveHandles.fitSpatial(p0, p1, a0, a1);
    assertTrue(skew.handleLength() >= 2.0, "Skew handle collapsed: " + skew.handleLength());
    double skewMinR = SpatialCurves.minimumRadius(p0, p1, a0, a1, skew.handleLength(), 64);
    assertTrue(skewMinR >= MIN_RADIUS, "Skew minRadius too low: " + skewMinR);

    double lateral = 10.0;
    double h29 =
        SpatialCurveHandles.fitSpatial(
                new Vec3(0, 0, 0),
                new Vec3(29.0, 0, lateral),
                new Vec3(1, 0, 0),
                new Vec3(-1, 0, 0))
            .handleLength();
    double h30 =
        SpatialCurveHandles.fitSpatial(
                new Vec3(0, 0, 0),
                new Vec3(30.0, 0, lateral),
                new Vec3(1, 0, 0),
                new Vec3(-1, 0, 0))
            .handleLength();
    double h31 =
        SpatialCurveHandles.fitSpatial(
                new Vec3(0, 0, 0),
                new Vec3(31.0, 0, lateral),
                new Vec3(1, 0, 0),
                new Vec3(-1, 0, 0))
            .handleLength();
    assertTrue(
        Math.abs(h30 - h29) < 2.0 && Math.abs(h31 - h30) < 2.0,
        "Discontinuity across axial/lateral = 3.0: h29=" + h29 + " h30=" + h30 + " h31=" + h31);

    Vec3 zeroHelixStart = new Vec3(0, 0, 0);
    Vec3 zeroHelixEnd = new Vec3(18, 12, 12);
    RationalCurveHandles.Fit zeroFit;
    SpatialCurveHandles.enterSpatialResolve();
    try {
      zeroFit =
          SpatialCurveHandles.fit(
              zeroHelixStart, zeroHelixEnd, new Vec3(1, 0, 0), new Vec3(-1, 0, 0));
    } finally {
      SpatialCurveHandles.exitSpatialResolve();
    }
    assertTrue(zeroFit != null, "Spatial resolve must intercept 0-deg parallel-XZ tangents");
    double zeroMinR =
        SpatialCurves.minimumRadius(
            zeroHelixStart,
            zeroHelixEnd,
            new Vec3(1, 0, 0),
            new Vec3(-1, 0, 0),
            zeroFit.handleLength(),
            64);
    assertTrue(zeroMinR >= MIN_RADIUS, "0-deg helix minRadius too low: " + zeroMinR);
    assertEquals(
        SpatialCurveHandles.fitSpatial(
                zeroHelixStart, zeroHelixEnd, new Vec3(1, 0, 0), new Vec3(-1, 0, 0))
            .handleLength(),
        zeroFit.handleLength(),
        1e-12);
  }

  @Test
  void innerAndOuterHelicesSatisfyRadiusTwistAndEndpointNormalsAcrossRatios() {
    List<Vec3> localDirections =
        List.of(
            new Vec3(1, 0, 0), // 0 deg
            new Vec3(1, 0, 1), // 45 deg
            RationalAxis.X2_Z1.vector(), // 2:1
            RationalAxis.X3_Z1.vector(), // 3:1
            RationalAxis.X4_Z3.vector(), // 4:3
            RationalAxis.X6_Z1.vector(), // 6:1
            RationalAxis.X1_Z2.vector() // 1:2
            );
    Direction[] innerFaces = {
      Direction.UP, Direction.NORTH, Direction.DOWN, Direction.SOUTH, Direction.UP
    };
    Direction[] outerFaces = {
      Direction.UP, Direction.SOUTH, Direction.DOWN, Direction.NORTH, Direction.UP
    };
    double pitch = 18.0;
    double innerRadius = 12.0;
    double outerRadius = 10.0;

    for (Vec3 localDir : localDirections) {
      verifyHelix("inner", innerFaces, localDir, innerRadius, pitch);
      verifyHelix("outer", outerFaces, localDir, outerRadius, pitch);
    }
  }

  private static void verifyHelix(
      String kind, Direction[] faces, Vec3 localDir, double radius, double pitch) {
    for (int i = 0; i < 4; i++) {
      Direction f0 = faces[i];
      Direction f1 = faces[i + 1];
      Vec3 n0 = Vec3.atLowerCornerOf(f0.getNormal());
      Vec3 n1 = Vec3.atLowerCornerOf(f1.getNormal());
      double radialSign = kind.equals("outer") ? 1.0 : -1.0;
      Vec3 p0 = new Vec3(i * pitch, 0, 0).add(n0.scale(radialSign * radius));
      Vec3 p1 = new Vec3((i + 1) * pitch, 0, 0).add(n1.scale(radialSign * radius));
      Vec3 a0 = SpatialPlane.toWorldVector(f0, localDir).normalize();
      Vec3 a1 = SpatialPlane.toWorldVector(f1, localDir).normalize().scale(-1.0);

      RationalCurveHandles.Fit fit = SpatialCurveHandles.fitSpatial(p0, p1, a0, a1);
      double minR = SpatialCurves.minimumRadius(p0, p1, a0, a1, fit.handleLength(), 64);
      assertTrue(
          fit.handleLength() >= 1.0 && minR >= MIN_RADIUS,
          kind
              + " helix failed radius for dir="
              + localDir
              + " q="
              + i
              + " h="
              + fit.handleLength()
              + " minR="
              + minR);

      SpatialCurveHandles.enterSpatialResolve();
      BezierConnection bc;
      try {
        bc =
            new BezierConnection(
                Couple.create(BlockPos.containing(p0), BlockPos.containing(p1)),
                Couple.create(p0, p1),
                Couple.create(a0, a1),
                Couple.create(n0, n1),
                true,
                kind.equals("outer"),
                null);
        double twist = Math.abs(SpatialCurves.totalTwistRadians(bc));
        assertTrue(
            twist <= MAX_TWIST_RADIANS,
            kind
                + " helix twist too high for dir="
                + localDir
                + " q="
                + i
                + " twistDeg="
                + Math.toDegrees(twist));
        assertTrue(
            SpatialCurves.normal(bc, 0.0).distanceTo(n0) < 1e-4,
            kind + " helix start normal mismatch for dir=" + localDir + " q=" + i);
        assertTrue(
            SpatialCurves.normal(bc, 1.0).distanceTo(n1) < 1e-4,
            kind + " helix end normal mismatch for dir=" + localDir + " q=" + i);
      } finally {
        SpatialCurveHandles.exitSpatialResolve();
      }
    }
  }
}
