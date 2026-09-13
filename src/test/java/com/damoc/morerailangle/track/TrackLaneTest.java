/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class TrackLaneTest {
  @Test
  void twentyStableUnorientedIdentities() {
    assertEquals(20, TrackLane.ALL.size());
    assertEquals(20, TrackLane.ALL.stream().map(TrackLane::id).distinct().count());
    for (var lane : TrackLane.ALL) {
      assertEquals(lane, TrackLane.byId(lane.id()));
      assertEquals(lane, TrackLane.from(lane.vector().scale(-3)));
      assertNotEquals(0, lane.id());
    }
    assertNull(TrackLane.from(new net.minecraft.world.phys.Vec3(1, 1, 0)));
    assertNull(TrackLane.byId(-1));
  }
}
