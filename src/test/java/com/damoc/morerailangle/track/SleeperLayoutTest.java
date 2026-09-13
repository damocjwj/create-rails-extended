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

import java.util.*;
import org.junit.jupiter.api.Test;

class SleeperLayoutTest {
  @Test
  void isolatedCoreRetainsTwoTiesAndRestoresAfterDisconnect() {
    for (var axis : RationalAxis.values()) {
      assertEquals(List.of(-.25, .25), SleeperLayout.positions(axis, -.5, .5, false));
      assertEquals(List.of(0.0), SleeperLayout.positions(axis, -.5, .5, true));
    }
  }

  @Test
  void materialRangeSplitsDoNotRestartLattice() {
    for (var axis : RationalAxis.values())
      for (int mask = 1; mask < 4; mask++) {
        var span = RationalTrackGeometry.span(axis, mask);
        var expected = SleeperLayout.positions(axis, -span.negative(), span.positive(), true);
        var divided = new ArrayList<Double>();
        divided.addAll(SleeperLayout.positions(axis, -span.negative(), -.5, true));
        divided.addAll(SleeperLayout.positions(axis, -.5, .5, true));
        divided.addAll(SleeperLayout.positions(axis, .5, span.positive(), true));
        assertEquals(expected, divided);
      }
  }

  @Test
  void allRatiosBothDirectionsAndNegativeOriginsHaveUniformSeams() {
    for (var axis : RationalAxis.values())
      for (int sign : new int[] {-1, 1})
        for (int count : new int[] {2, 3, 9}) {
          double pitch = axis.length() / axis.segments();
          var positions = new ArrayList<Double>();
          for (int node = 0; node < count; node++) {
            int mask =
                (node > 0 ? (sign < 0 ? 2 : 1) : 0) | (node < count - 1 ? (sign < 0 ? 1 : 2) : 0);
            var span = RationalTrackGeometry.span(axis, mask);
            for (double tie :
                SleeperLayout.positions(axis, -span.negative(), span.positive(), true))
              positions.add(-17.31 + sign * node * axis.length() + tie);
          }
          Collections.sort(positions);
          for (int i = 1; i < positions.size(); i++)
            assertEquals(pitch, positions.get(i) - positions.get(i - 1), 1e-9);
        }
  }

  @Test
  void halfOpenBoundaryHasExactlyOneOwner() {
    for (var axis : RationalAxis.values()) {
      double middle = axis.length() / 2;
      var a = SleeperLayout.positions(axis, -.5, middle, true);
      var b = SleeperLayout.positions(axis, -middle, .5, true);
      for (double x : a) for (double y : b) assertTrue(Math.abs(x - y - axis.length()) > 1e-9);
    }
  }
}
