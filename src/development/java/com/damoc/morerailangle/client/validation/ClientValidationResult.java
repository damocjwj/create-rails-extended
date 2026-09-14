/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client.validation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;

/** Development-only completion protocol; a normal game exit is not a successful assertion. */
public final class ClientValidationResult {
  private ClientValidationResult() {}

  /** Exercises each fixture's actual catch/finish path without running its long visual matrix. */
  public static void checkInjectedFailure() {
    if (Boolean.getBoolean("morerailangle.clientCheckForceFailure"))
      throw new AssertionError("Deliberate client validation failure-path smoke test");
  }

  public static void finish(Minecraft mc, String result) {
    var destination = System.getProperty("morerailangle.clientCheckResult");
    var runId = System.getProperty("morerailangle.clientCheckRunId");
    if (destination == null || runId == null)
      throw new IllegalStateException("Client validation must be launched with its Gradle mode");
    try {
      var path = Path.of(destination);
      Files.createDirectories(path.getParent());
      Files.writeString(path, runId + "\n" + result + "\n");
    } catch (IOException e) {
      // Do not turn a lost result into a normal success exit; Gradle also requires this run's ID.
      throw new IllegalStateException("Cannot report client validation result", e);
    }
    if (mc.level != null) mc.level.disconnect();
    mc.disconnect();
    mc.stop();
  }
}
