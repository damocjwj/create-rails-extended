/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import java.util.ArrayList;
import java.util.List;

/** A primitive-periodic lattice, independent of how material ranges divide a node. */
public final class SleeperLayout {
  private static final double EPSILON = 1e-9;

  private SleeperLayout() {}

  public static List<Double> positions(
      RationalAxis axis, double start, double end, boolean connected) {
    if (!(end > start)) return List.of();
    if (!connected)
      return List.of(-.25, .25).stream()
          .filter(p -> p >= start - EPSILON && p < end - EPSILON)
          .toList();
    double pitch = axis.length() / axis.segments();
    int first = (int) Math.ceil(start / pitch - EPSILON);
    int limit = (int) Math.ceil(end / pitch - EPSILON);
    var result = new ArrayList<Double>(Math.max(0, limit - first));
    for (int j = first; j < limit; j++) result.add(j * pitch);
    return List.copyOf(result);
  }
}
