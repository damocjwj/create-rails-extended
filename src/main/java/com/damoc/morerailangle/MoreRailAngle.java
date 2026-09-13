/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle;

import com.damoc.morerailangle.registry.MRAContent;
import com.mojang.logging.LogUtils;
import com.simibubi.create.content.trains.track.TrackPlacement;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(MoreRailAngle.MOD_ID)
public final class MoreRailAngle {
  public static final String MOD_ID = "morerailangle";
  public static final Logger LOGGER = LogUtils.getLogger();

  public MoreRailAngle(IEventBus modBus) {
    verifyCreateIntegration();
    MRAContent.register(modBus);
    modBus.addListener(com.damoc.morerailangle.network.AngleSelectionPayload::register);
  }

  private static void verifyCreateIntegration() {
    try {
      Class.forName(TrackPlacement.class.getName(), true, TrackPlacement.class.getClassLoader());
    } catch (ClassNotFoundException exception) {
      throw new IllegalStateException("Create TrackPlacement is unavailable", exception);
    }
  }
}
