/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.spatial;

/** Development counters, only incremented after a scoped native render hook uses a valid pose. */
public final class SpatialRenderEvidence {
  public static long bodies;
  public static long bogeys;

  private SpatialRenderEvidence() {}
}
