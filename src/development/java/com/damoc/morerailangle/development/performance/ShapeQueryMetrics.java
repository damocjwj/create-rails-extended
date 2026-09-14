/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.performance;

public final class ShapeQueryMetrics {
  public static Thread owner;
  public static long calls, nanos, builds, merges;

  public static boolean active() {
    return Thread.currentThread() == owner;
  }

  public static void build() {
    if (active()) builds++;
  }

  public static void merge() {
    if (active()) merges++;
  }

  public static void reset() {
    calls = nanos = builds = merges = 0;
  }
}
