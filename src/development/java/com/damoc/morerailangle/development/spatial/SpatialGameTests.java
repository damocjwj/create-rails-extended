/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.spatial;

import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Registered explicitly only in the opt-in spatial test mode. */
@PrefixGameTestTemplate(false)
public final class SpatialGameTests {
  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialClimb",
      timeoutTicks = 300)
  public static void groundStationAssemblyAndSpatialGeometry(GameTestHelper h) {
    var fixture = SpatialRoutes.build(h.getLevel(), false);
    SpatialChecks.geometry(fixture);
    var station = SpatialTrainFixture.prepare(h.getLevel(), false, 1);
    h.runAfterDelay(
        40,
        () -> {
          var train = SpatialTrainFixture.assemble(h.getLevel(), station, 1, false);
          SpatialChecks.require(train.graph != null, "Missing train graph");
          h.succeed();
        });
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialRoll",
      timeoutTicks = 300)
  public static void rollGeometryAndTwoCarriageAssembly(GameTestHelper h) {
    var fixture = SpatialRoutes.build(h.getLevel(), true);
    SpatialChecks.geometry(fixture);
    var station = SpatialTrainFixture.prepare(h.getLevel(), true, 2);
    h.runAfterDelay(
        40,
        () -> {
          SpatialTrainFixture.assemble(h.getLevel(), station, 2, true);
          h.succeed();
        });
  }
}
