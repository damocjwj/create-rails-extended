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

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class ShortNodeGeometryTest {
  @Test
  void isolatedAndOneSidedSpans() {
    for (var axis : RationalAxis.values()) {
      assertEquals(1, RationalTrackGeometry.span(axis, 0).length());
      assertEquals(.5, RationalTrackGeometry.span(axis, 1).positive());
      assertEquals(.5, RationalTrackGeometry.span(axis, 2).negative());
      assertEquals(axis.length() / 2, RationalTrackGeometry.span(axis, 1).negative());
      assertEquals(axis.length(), RationalTrackGeometry.span(axis, 3).length());
    }
  }

  @Test
  void sharedFacesAndShortOuterTailsInBothDirections() {
    BlockPos a = new BlockPos(-91, 2, -43);
    for (var axis : RationalAxis.values())
      for (int sign : new int[] {-1, 1}) {
        BlockPos b = axis.offset(a, sign, a.getY());
        var first = RationalTrackGeometry.span(axis, sign > 0 ? 2 : 1);
        var second = RationalTrackGeometry.span(axis, sign > 0 ? 1 : 2);
        assertEquals(
            0,
            RationalTrackGeometry.modelEnd(a, axis, first, sign)
                .distanceTo(RationalTrackGeometry.modelEnd(b, axis, second, -sign)),
            1e-12);
        assertEquals(
            0,
            RationalTrackGeometry.modelEnd(a, axis, first, -sign)
                .distanceTo(RationalTrackGeometry.port(a, axis, -sign)),
            1e-12);
        assertEquals(axis.length() + 1, first.length() + second.length(), 1e-12);
      }
  }

  @Test
  void curvePortsNeverMoveWithNeighborMasks() {
    BlockPos c = new BlockPos(7, 4, -13);
    for (var axis : RationalAxis.values())
      for (int sign : new int[] {-1, 1}) {
        var side = RationalTrackGeometry.span(axis, sign > 0 ? 1 : 2);
        assertEquals(
            0,
            RationalTrackGeometry.modelEnd(c, axis, side, sign)
                .distanceTo(RationalTrackGeometry.port(c, axis, sign)),
            1e-12);
      }
  }

  @Test
  void fixedCoreMatchesPortWhileExtensionsGrowIndependently() {
    BlockPos node = new BlockPos(-71, 8, -39);
    for (var axis : RationalAxis.values())
      for (int sign : new int[] {-1, 1}) {
        var port = RationalTrackGeometry.port(node, axis, sign);
        assertEquals(
            0,
            port.distanceTo(RationalTrackGeometry.corePort(node, axis.vector().scale(sign))),
            1e-12);
        assertEquals(
            0, port.distanceTo(RationalTrackGeometry.corePort(node, axis.unit(sign))), 1e-12);
        assertEquals(
            0,
            port.distanceTo(
                RationalTrackGeometry.modelEnd(node, axis, RationalTrackGeometry.CORE_SPAN, sign)),
            1e-12);
        for (int mask = 0; mask < 4; mask++) {
          var end =
              RationalTrackGeometry.modelEnd(
                  node, axis, RationalTrackGeometry.span(axis, mask), sign);
          boolean extended = (mask & (sign < 0 ? 1 : 2)) != 0;
          assertEquals(
              extended ? axis.length() / 2 - RationalTrackGeometry.CORE_HALF_LENGTH : 0,
              port.distanceTo(end),
              1e-12);
        }
      }
  }

  @Test
  void nodeAndLinkBillingIsAdditiveNotLengthOfWholeRoute() {
    for (var axis : RationalAxis.values())
      for (int k : new int[] {1, 2, 3, 9}) {
        int nodes = k + 1, links = k;
        assertEquals(1 + k * axis.cost(), nodes + links * (axis.cost() - 1));
      }
  }
}
