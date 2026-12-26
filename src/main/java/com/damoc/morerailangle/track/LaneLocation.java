/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.track.BezierConnection;

/** Internal extension of Create's graph address, not its physical position. */
public interface LaneLocation {
  int morerailangle$lane();

  void morerailangle$lane(int id);

  static int id(TrackNodeLocation p) {
    return ((LaneLocation) p).morerailangle$lane();
  }

  static <T extends TrackNodeLocation> T tag(T p, TrackLane lane) {
    ((LaneLocation) p).morerailangle$lane(lane == null ? 0 : lane.id());
    return p;
  }

  static <T extends TrackNodeLocation> T curveEnd(T p, BezierConnection curve) {
    if (curve != null)
      for (boolean first : new boolean[] {true, false})
        if (CenteredCurve.hasCollar(curve, first)) {
          var expected =
              com.damoc.morerailangle.track.spatial.SpatialPlane.nodeLocation(
                  CenteredCurve.graphEnd(curve, first));
          if (p.getX() == expected.getX()
              && p.getY() == expected.getY()
              && p.getZ() == expected.getZ()) {
            p.yOffsetPixels = expected.yOffsetPixels;
            return tag(p, CenteredCurve.collarLane(curve, first));
          }
        }
    if (curve != null
        && curve.smoothing == null
        && com.damoc.morerailangle.track.spatial.SpatialCurves.isSpatial(curve)) {
      for (boolean first : new boolean[] {true, false}) {
        var expected =
            com.damoc.morerailangle.track.spatial.SpatialPlane.nodeLocation(
                curve.starts.get(first));
        if (p.getX() == expected.getX()
            && p.getY() == expected.getY()
            && p.getZ() == expected.getZ()) {
          p.yOffsetPixels = expected.yOffsetPixels;
          return p;
        }
      }
    }
    return p;
  }
}
