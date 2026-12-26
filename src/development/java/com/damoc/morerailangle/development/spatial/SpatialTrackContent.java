/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.spatial;

/** Launch gate for the opt-in automated spatial client acceptance runner. */
public final class SpatialTrackContent {
  private SpatialTrackContent() {}

  public static boolean enabled() {
    return Boolean.getBoolean("morerailangle.spatialTrackCheck");
  }
}
