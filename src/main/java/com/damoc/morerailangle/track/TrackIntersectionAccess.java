/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackNode;
import java.util.Collection;

/** Internal, transient broad phase; never part of saved track data. */
public interface TrackIntersectionAccess {
  Collection<TrackNode> morerailangle$intersectionCandidates(TrackEdge edge);

  void morerailangle$invalidateIntersectionIndex();
}
