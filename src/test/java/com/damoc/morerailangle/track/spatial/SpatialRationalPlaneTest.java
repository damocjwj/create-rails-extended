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

import com.damoc.morerailangle.track.CenteredCurve;
import com.damoc.morerailangle.track.RationalAxis;
import com.damoc.morerailangle.track.RationalTrackGeometry;
import com.damoc.morerailangle.track.TrackLane;
import com.simibubi.create.content.trains.track.BezierConnection;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class SpatialRationalPlaneTest {
  @Test
  void allSixteenRationalAxesMapRoundtripOnEveryFace() {
    BlockPos start = new BlockPos(10, 80, -20);
    for (Direction face : Direction.values()) {
      for (RationalAxis axis : RationalAxis.values()) {
        Vec3i step = SpatialPlane.toWorldStep(face, axis.dx(), axis.dz());
        BlockPos p1 = SpatialPlane.offset(start, face, axis, 1);
        assertEquals(start.offset(step.getX(), step.getY(), step.getZ()), p1);
        assertEquals(1, SpatialPlane.primitiveCount(start, p1, face, axis));
        BlockPos p3 = SpatialPlane.offset(start, face, axis, 3);
        assertEquals(3, SpatialPlane.primitiveCount(start, p3, face, axis));
        assertNull(SpatialPlane.primitiveCount(start, p3.relative(face), face, axis));

        var snapped = SpatialPlane.snap(start, p3, face, axis);
        assertEquals(p3, snapped.position());
        assertEquals(3, snapped.k());

        Vec3 worldAxis = SpatialPlane.toWorldVector(face, axis.vector());
        TrackLane matched = SpatialPlane.matchLane(face, worldAxis);
        assertEquals(TrackLane.of(axis), matched);

        Vec3 corePort = SpatialPlane.corePort(start, face, worldAxis);
        if (face == Direction.UP) {
          assertTrue(
              corePort.distanceTo(RationalTrackGeometry.corePort(start, axis.vector())) < 1e-10);
        }
        assertTrue(
            Math.abs(
                    corePort.distanceTo(SpatialPlane.faceCenter(start, face))
                        - RationalTrackGeometry.CORE_HALF_LENGTH)
                < 1e-10);

        var resolved = SpatialPlane.resolveAngleFromLook(face, worldAxis);
        assertTrue(resolved.isRational());
        assertEquals(axis, resolved.rationalAxis());
      }
    }
  }

  @Test
  void centeredCurveDetects3DSpatialCollarsAndPreservesFaceCenter() {
    BlockPos ground = new BlockPos(0, 64, 0);
    BlockPos wall = new BlockPos(10, 68, 8);
    Vec3 gAxis = new Vec3(1, 0, 0);
    Vec3 wAxis = SpatialPlane.toWorldVector(Direction.NORTH, RationalAxis.X2_Z1.vector()).scale(-1);
    Vec3 gPort = Vec3.atBottomCenterOf(ground).add(gAxis.scale(0.5));
    Vec3 wPort = SpatialPlane.corePort(wall, Direction.NORTH, wAxis);
    BezierConnection curve =
        new BezierConnection(
            Couple.create(ground, wall),
            Couple.create(gPort, wPort),
            Couple.create(gAxis.normalize(), wAxis.normalize()),
            Couple.create(new Vec3(0, 1, 0), new Vec3(0, 0, -1)),
            true,
            false,
            null);

    assertFalse(CenteredCurve.hasCollar(curve, true));
    assertTrue(CenteredCurve.hasCollar(curve, false));
    assertTrue(CenteredCurve.active(curve));
    assertEquals(TrackLane.of(RationalAxis.X2_Z1), CenteredCurve.collarLane(curve, false));
    assertTrue(
        CenteredCurve.graphEnd(curve, false)
                .distanceTo(SpatialPlane.faceCenter(wall, Direction.NORTH))
            < 1e-10);
  }

  @Test
  void nodeLocationSnapsFloatTrigDriftAcrossIntegerBoundaries() {
    var drifted = SpatialPlane.nodeLocation(new Vec3(10.5, 63.99999999999999, 20.0));
    var exact = SpatialPlane.nodeLocation(new Vec3(10.5, 64.0, 20.0));
    assertTrue(drifted.equalsIgnoreDim(exact));
    assertEquals(0, drifted.yOffsetPixels);
    assertEquals(exact.getY(), drifted.getY());
    assertEquals(8, SpatialPlane.yOffsetPixels(new Vec3(10.5, 64.5, 20.0)));
  }
}
