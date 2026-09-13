/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

import static org.junit.jupiter.api.Assertions.*;

import com.damoc.morerailangle.track.RationalAxis;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class PreviewPresentationTest {
  @Test
  void compactAnglesAndUnorientedRange() {
    assertEquals("0°", new TrackAngleDisplay(-1, 0).angle());
    assertEquals("45°", new TrackAngleDisplay(1, 1).angle());
    assertEquals("90°", new TrackAngleDisplay(0, -1).angle());
    assertEquals("26.565°", new TrackAngleDisplay(2, 1).angle());
    assertEquals("153.435°", new TrackAngleDisplay(-2, 1).angle());
  }

  @Test
  void actualAxisWinsOverViewAndSlopesUseHorizontalProjection() {
    assertEquals(
        "45°",
        TrackAngleDisplay.of(TrackAngleDisplay.directed(new Vec3(1, 0, 1), new Vec3(2, 0, 1)))
            .angle());
    assertEquals("90°", TrackAngleDisplay.of(new Vec3(0, 1, -1).normalize()).angle());
    assertEquals("0°", TrackAngleDisplay.of(new Vec3(1, 1, 0).normalize()).angle());
  }

  @Test
  void reverseExtensionRetainsSignsForEveryRationalAxis() {
    for (var axis : RationalAxis.values())
      for (int sign : new int[] {-1, 1}) {
        var value = TrackAngleDisplay.of(TrackAngleDisplay.directed(axis.unit(1), axis.unit(sign)));
        assertEquals(axis.dx() * sign, value.x());
        assertEquals(axis.dz() * sign, value.z());
        assertEquals(TrackAngleDisplay.of(axis.unit(1)).angle(), value.angle());
      }
    assertEquals("ΔX:ΔZ = -2:-1", new TrackAngleDisplay(-2, -1).ratio());
    assertEquals("ΔX:ΔZ = +0:+1", new TrackAngleDisplay(0, 1).ratio());
  }

  @Test
  void earlyReturnClearsSnapshotAndPublishPreservesIdentity() {
    var state = new PreviewState<Object>();
    Object first = new Object();
    state.publish(first);
    assertSame(first, state.current());
    state.begin();
    assertNull(state.current());
    state.begin();
    assertNull(state.current());
    Object next = new Object();
    state.publish(next);
    assertSame(next, state.current());
  }

  @Test
  void panelHasNinetyUnitBottomMargin() {
    for (int width : new int[] {320, 427, 640, 1280}) {
      var box = PreviewHudLayout.fit(width, 300, 160, 20);
      assertEquals(210, box.y() + box.height());
      assertEquals(170, box.width());
      assertTrue(Math.abs(box.x() + box.width() / 2 - width / 2) <= 1);
    }
  }

  @Test
  void narrowAndShortWindowsRemainInsideScreen() {
    for (int width : new int[] {1, 8, 64, 160, 320})
      for (int height : new int[] {1, 60, 160, 300}) {
        int wrap = PreviewHudLayout.textWidth(width);
        assertTrue(wrap >= 1);
        var box = PreviewHudLayout.fit(width, height, wrap, 80);
        assertTrue(box.x() >= 0 && box.y() >= 0);
        assertTrue(box.x() + box.width() <= width);
        assertTrue(box.y() + box.height() <= height);
      }
  }
}
