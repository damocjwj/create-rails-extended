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

import org.junit.jupiter.api.Test;

class TrackStyleTest {
  @Test
  void monorailPhysicalBeamIsIndependentOfPreview() {
    var mono = TrackStyle.resolve("railways:monorail", "railways:monorail");
    assertEquals(.5, mono.halfWidth(), 1e-12);
    assertEquals(1, mono.height(), 1e-12);
    assertEquals(0, mono.railOffset(), 1e-12);
  }

  @Test
  void gaugesMatchRailwaysAndDoNotScaleTrackHeight() {
    var standard = TrackStyle.resolve("create:standard", "create:andesite");
    var wide = TrackStyle.resolve("railways:wide_gauge", "railways:oak_wide");
    var narrow = TrackStyle.resolve("railways:narrow_gauge", "railways:oak_narrow");
    assertEquals(.5, wide.railOffset() - standard.railOffset(), 1e-12);
    assertEquals(.4375, standard.railOffset() - narrow.railOffset(), 1e-12);
    assertEquals(standard.height(), wide.height());
  }

  @Test
  void universalPhantomExceptionAndMonorailAreNotDoubleRails() {
    assertEquals(
        TrackStyle.STANDARD.railOffset(),
        TrackStyle.resolve("railways:universal", "railways:phantom").railOffset());
    assertTrue(TrackStyle.resolve("railways:universal", "railways:phantom").phantom());
    assertEquals(
        TrackStyle.STANDARD.railOffset() - .4375,
        TrackStyle.resolve("railways:universal", "railways:universal").railOffset());
    var mono = TrackStyle.resolve("railways:monorail", "railways:monorail");
    assertTrue(mono.monorail());
    assertEquals(1, mono.height());
    assertEquals(0, mono.railOffset());
  }

  @Test
  void clearanceUsesMaterialWidthAndHeight() {
    var axis = RationalAxis.X2_Z1;
    var c = axis.unit(1);
    var side = new net.minecraft.world.phys.Vec3(-c.z, 0, c.x);
    var point = side.scale(1.65);
    var obstacle =
        new net.minecraft.world.phys.AABB(
            point.x - .01, .01, point.z - .01, point.x + .01, .2, point.z + .01);
    assertFalse(
        RationalTrackGeometry.intersects(
            axis, RationalTrackGeometry.CORE_SPAN, obstacle, TrackStyle.STANDARD));
    assertTrue(
        RationalTrackGeometry.intersects(
            axis,
            RationalTrackGeometry.CORE_SPAN,
            obstacle,
            TrackStyle.resolve("railways:wide_gauge", "railways:oak_wide")));
    var raised = new net.minecraft.world.phys.AABB(-.1, .5, -.1, .1, .8, .1);
    assertFalse(
        RationalTrackGeometry.intersects(
            axis, RationalTrackGeometry.CORE_SPAN, raised, TrackStyle.STANDARD));
    assertTrue(
        RationalTrackGeometry.intersects(
            axis,
            RationalTrackGeometry.CORE_SPAN,
            raised,
            TrackStyle.resolve("railways:monorail", "railways:monorail")));
  }

  @Test
  void tielessAndPhantomVariantsResolveAccurateGaugesAndFlags() {
    var tieless = TrackStyle.resolve("create:standard", "railways:tieless");
    assertEquals(TrackStyle.STANDARD.railOffset(), tieless.railOffset(), 1e-12);
    assertFalse(tieless.phantom());
    assertFalse(tieless.monorail());

    var tielessWide = TrackStyle.resolve("railways:wide_gauge", "railways:tieless_wide");
    assertEquals(TrackStyle.STANDARD.railOffset() + .5, tielessWide.railOffset(), 1e-12);
    assertFalse(tielessWide.phantom());

    var tielessNarrow = TrackStyle.resolve("railways:narrow_gauge", "railways:tieless_narrow");
    assertEquals(TrackStyle.STANDARD.railOffset() - .4375, tielessNarrow.railOffset(), 1e-12);
    assertFalse(tielessNarrow.phantom());

    var phantomStd = TrackStyle.resolve("railways:universal", "railways:phantom");
    assertEquals(TrackStyle.STANDARD.railOffset(), phantomStd.railOffset(), 1e-12);
    assertTrue(phantomStd.phantom());

    var phantomWideGauge = TrackStyle.resolve("railways:wide_gauge", "railways:phantom_wide");
    assertEquals(TrackStyle.STANDARD.railOffset() + .5, phantomWideGauge.railOffset(), 1e-12);
    assertTrue(phantomWideGauge.phantom());

    var phantomWideUniversal = TrackStyle.resolve("railways:universal", "railways:phantom_wide");
    assertEquals(TrackStyle.STANDARD.railOffset() + .5, phantomWideUniversal.railOffset(), 1e-12);
    assertTrue(phantomWideUniversal.phantom());

    var phantomNarrow = TrackStyle.resolve("railways:narrow_gauge", "railways:phantom_narrow");
    assertEquals(TrackStyle.STANDARD.railOffset() - .4375, phantomNarrow.railOffset(), 1e-12);
    assertTrue(phantomNarrow.phantom());

    var phantomFuture = TrackStyle.resolve("railways:universal", "railways:phantom_future_narrow");
    assertEquals(TrackStyle.STANDARD.railOffset() - .4375, phantomFuture.railOffset(), 1e-12);
    assertTrue(phantomFuture.phantom());
  }

  @Test
  void spatialTurnRadiusAndHandleFactorsScaleWithGauge() {
    var standard = TrackStyle.resolve("create:standard", "create:andesite");
    var wide = TrackStyle.resolve("railways:wide_gauge", "railways:create_andesite_wide");
    var narrow = TrackStyle.resolve("railways:narrow_gauge", "railways:create_andesite_narrow");
    var monorail = TrackStyle.resolve("railways:monorail", "railways:monorail");

    assertEquals(3.8, narrow.minSpatialTurnRadius(), 1e-12);
    assertEquals(5.5, standard.minSpatialTurnRadius(), 1e-12);
    assertEquals(5.5, monorail.minSpatialTurnRadius(), 1e-12);
    assertEquals(7.0, wide.minSpatialTurnRadius(), 1e-12);
    assertTrue(narrow.minSpatialTurnRadius() < standard.minSpatialTurnRadius());
    assertTrue(standard.minSpatialTurnRadius() < wide.minSpatialTurnRadius());

    assertEquals(4.5, narrow.minSpatialTurnHandleFactor(), 1e-12);
    assertEquals(6.5, standard.minSpatialTurnHandleFactor(), 1e-12);
    assertEquals(6.5, monorail.minSpatialTurnHandleFactor(), 1e-12);
    assertEquals(8.5, wide.minSpatialTurnHandleFactor(), 1e-12);
    assertTrue(narrow.minSpatialTurnHandleFactor() < standard.minSpatialTurnHandleFactor());
    assertTrue(standard.minSpatialTurnHandleFactor() < wide.minSpatialTurnHandleFactor());
  }
}
