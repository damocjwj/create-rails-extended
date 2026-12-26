/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development;

import com.damoc.morerailangle.gametest.RationalTrackGameTests;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

/** Local test fixtures and diagnostics. Never included in the distributable mod. */
@Mod("morerailangle_development")
public final class DevelopmentMod {
  public DevelopmentMod(IEventBus bus) {
    bus.addListener(
        (RegisterGameTestsEvent event) -> {
          event.register(com.damoc.morerailangle.gametest.PerformanceRegressionGameTests.class);
          event.register(RationalTrackGameTests.class);
          event.register(com.damoc.morerailangle.gametest.SchematicTrackGameTests.class);
          event.register(com.damoc.morerailangle.gametest.SpatialPlacementGameTests.class);
          event.register(com.damoc.morerailangle.development.spatial.SpatialGameTests.class);
        });
  }
}
