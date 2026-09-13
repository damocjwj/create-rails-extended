/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.trace;

import com.simibubi.create.content.trains.track.BezierConnection;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/** Development observation only: a render submission or a built native visual, not a packet. */
public final class AppearanceProbe {
  private static final Map<BezierConnection, Long> APPEARED =
      Collections.synchronizedMap(new WeakHashMap<>());

  public static void mark(BezierConnection curve) {
    if (Boolean.getBoolean("morerailangle.latencyMatrix") && curve.isPrimary())
      APPEARED.putIfAbsent(curve, System.nanoTime());
  }

  public static Long time(BezierConnection curve) {
    return APPEARED.get(curve);
  }
}
