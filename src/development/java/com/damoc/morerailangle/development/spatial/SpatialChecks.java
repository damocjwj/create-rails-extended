/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.spatial;

import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.damoc.morerailangle.track.spatial.SpatialFrame;
import com.simibubi.create.content.trains.track.BezierConnection;
import java.util.Iterator;
import net.minecraft.world.phys.Vec3;

/** Shared fail-fast numerical checks, used by the server and actual client fixture. */
public final class SpatialChecks {
  private SpatialChecks() {}

  public static void require(boolean condition, String message) {
    if (!condition) {
      throw new IllegalStateException(message);
    }
  }

  public static void geometry(SpatialRoutes.Fixture fixture) {
    for (BezierConnection curve : fixture.curves()) {
      require(curve.getLength() > 0 && Double.isFinite(curve.getLength()), "Invalid curve length");
      var secondary = curve.secondary();
      require(
          curve.normals.getFirst().equals(secondary.normals.getSecond())
              && curve.normals.getSecond().equals(secondary.normals.getFirst()),
          "Primary/secondary endpoint normal data differ");
      SpatialFrame previous = null;
      double maximumNormalDisagreement = 0;
      for (int i = 0; i <= 256; i++) {
        double t = i / 256d;
        Vec3 position = curve.getPosition(t);
        Vec3 normal = curve.getNormal(t);
        Vec3 tangent = SpatialCurves.tangent(curve, t);
        require(
            position.distanceTo(secondary.getPosition(1 - t)) < 1e-6,
            "Primary/secondary positions differ");
        maximumNormalDisagreement =
            Math.max(
                maximumNormalDisagreement,
                Math.toDegrees(
                    2.0
                        * Math.asin(
                            Math.min(1.0, normal.distanceTo(secondary.getNormal(1 - t)) * 0.5))));
        require(
            Math.abs(tangent.dot(normal)) < 1e-6 && Math.abs(normal.length() - 1) < 1e-6,
            "Normal/tangent frame degenerate");
        var frame = SpatialFrame.of(position, tangent, normal);
        var test = new Vec3(3.25, -1.75, 2.125);
        require(frame.toLocal(frame.toWorld(test)).distanceTo(test) < 1e-6, "Frame inverse failed");
        require(Math.abs(frame.rotation().lengthSquared() - 1) < 1e-12, "Unnormalized quaternion");
        if (previous != null) {
          require(
              previous.angularDistance(frame) < Math.toRadians(10), "Discontinuous curve frame");
        }
        previous = frame;
      }
      require(
          curve.getPosition(0).distanceTo(curve.starts.getFirst()) < 1e-8, "Start port mismatch");
      require(
          curve.getPosition(1).distanceTo(curve.starts.getSecond()) < 1e-8, "End port mismatch");
      require(
          maximumNormalDisagreement < 1e-6,
          "Primary/secondary normal disagreement="
              + maximumNormalDisagreement
              + " degrees, starts="
              + curve.starts);

      // Verify local-normal 3/16 segment join offset (fixes inverted/wall join gap).
      Vec3 beOrigin = Vec3.atLowerCornerOf(curve.bePositions.getFirst());
      Iterator<BezierConnection.Segment> it = curve.iterator();
      BezierConnection.Segment firstSeg = null;
      BezierConnection.Segment lastSeg = null;
      while (it.hasNext()) {
        BezierConnection.Segment s = it.next();
        if (firstSeg == null) {
          firstSeg = new BezierConnection.Segment();
          firstSeg.position = s.position;
          firstSeg.faceNormal = s.faceNormal;
        }
        lastSeg = s;
      }
      require(firstSeg != null && lastSeg != null, "Empty curve iterator");
      Vec3 expectedStart =
          curve.starts.getFirst().add(curve.normals.getFirst().normalize().scale(3.0 / 16.0));
      Vec3 expectedEnd =
          curve.starts.getSecond().add(curve.normals.getSecond().normalize().scale(3.0 / 16.0));
      require(
          beOrigin.add(firstSeg.position).distanceTo(expectedStart) < 1e-5,
          "Curve start join offset mismatch: "
              + beOrigin.add(firstSeg.position)
              + " vs "
              + expectedStart);
      require(
          beOrigin.add(lastSeg.position).distanceTo(expectedEnd) < 1e-5,
          "Curve end join offset mismatch: "
              + beOrigin.add(lastSeg.position)
              + " vs "
              + expectedEnd);
    }
  }
}
