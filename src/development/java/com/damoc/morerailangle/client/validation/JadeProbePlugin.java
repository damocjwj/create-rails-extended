/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client.validation;

import snownee.jade.api.*;

@WailaPlugin
public final class JadeProbePlugin implements IWailaPlugin {
  static String message = "";

  @Override
  public void registerClient(IWailaClientRegistration registration) {
    registration.addTooltipCollectedCallback(
        (box, accessor) -> {
          if (Boolean.getBoolean("morerailangle.blueprintCheck"))
            message = box.getTooltip().getMessage();
        });
  }
}
