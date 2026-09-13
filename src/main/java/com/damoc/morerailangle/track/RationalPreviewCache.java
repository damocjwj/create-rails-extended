/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import com.simibubi.create.content.trains.track.TrackPlacement;

/**
 * Client-side state without client-only class dependencies. Never used as server placement
 * authority.
 */
public final class RationalPreviewCache {
  public static long worldRevision;
  public static TrackPlacement.PlacementInfo main;

  private RationalPreviewCache() {}
}
