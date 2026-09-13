/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.trace;

import com.damoc.morerailangle.MoreRailAngle;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import java.util.*;

/** Opt-in diagnostics only: no persistent state, network changes or placement decisions. */
public final class TrackPlacementTrace {
  public static final boolean ENABLED = Boolean.getBoolean("morerailangle.trackTrace");
  private static final Map<Object, Set<String>> SEEN =
      Collections.synchronizedMap(new WeakHashMap<>());

  private TrackPlacementTrace() {}

  public static void log(String stage, Object detail, long begin) {
    if (ENABLED)
      MoreRailAngle.LOGGER.info(
          "TRACK TRACE {} {} elapsedMs={}",
          stage,
          detail,
          begin == 0 ? 0 : (System.nanoTime() - begin) / 1_000_000.0);
  }

  public static void curve(String stage, BezierConnection curve) {
    if (!ENABLED || !curve.isPrimary()) return;
    synchronized (SEEN) {
      if (!SEEN.computeIfAbsent(curve, c -> new HashSet<>()).add(stage)) return;
    }
    log(stage, curve.bePositions, 0);
  }

  public static void entity(String stage, TrackBlockEntity be, long begin) {
    if (!ENABLED) return;
    log(
        stage,
        (be.getLevel() != null && be.getLevel().isClientSide ? "CLIENT " : "SERVER ")
            + be.getBlockPos()
            + " curves="
            + be.getConnections().size(),
        begin);
  }
}
