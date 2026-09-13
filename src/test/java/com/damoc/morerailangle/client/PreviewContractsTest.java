/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

import static org.junit.jupiter.api.Assertions.*;

import com.damoc.morerailangle.track.RationalAxis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class PreviewContractsTest {
  @Test
  void upstreamOffsetsSurviveEveryAxisAndExtensionDirection() {
    for (var axis : RationalAxis.values())
      for (int sign : new int[] {-1, 1})
        for (double width : new double[] {.5, .9375, 1.4375, 1.13}) {
          var tangent = axis.unit(sign);
          var side = new Vec3(0, 1, 0).cross(tangent).scale(width);
          var originalEnd = new Vec3(-20.5, 81, 6.5);
          var offset = side.add(0, .27, 0);
          var begin = originalEnd.subtract(tangent.scale(2));
          var end = begin.add(tangent.scale(axis.length() * 3));
          var line = PreviewLineGeometry.relocate(originalEnd.add(offset), originalEnd, begin, end);
          assertTrue(line.start().subtract(begin).distanceTo(offset) < 1e-12);
          assertEquals(Vec3.ZERO, line.inset());
          assertTrue(line.start().add(line.extent()).distanceTo(end.add(offset)) < 1e-12);
        }
  }

  @Test
  void cacheSessionChangesAndExplicitClearReleaseResults() {
    var session = new PreviewSession<String, String, Object>();
    Object info = new Object();
    assertTrue(session.enter("main/start/item/lock1", true));
    session.put("target", info);
    assertFalse(session.enter("main/start/item/lock1", true));
    assertSame(info, session.get("target"));
    assertNull(session.get("other-target"));
    assertTrue(session.enter("main/start/item/lock1", false));
    assertNull(session.get("target"));
    session.put("target", info);
    assertTrue(session.enter("off/start/item/lock1", false));
    assertNull(session.get("target"));
    session.put("target", info);
    session.clear();
    assertNull(session.get("target"));
  }

  @Test
  void cacheKeysUseExactImmutableInventoryAndAllModeInputs() {
    var stack = new PreviewCacheKey.StackState(null, 16, DataComponentPatch.EMPTY);
    var inventory = new ArrayList<>(List.of(stack));
    var base = key(inventory, false, 0, AxisDirection.POSITIVE);
    assertEquals(base, key(List.of(stack), false, 0, AxisDirection.POSITIVE));
    inventory.clear();
    assertEquals(1, base.inventory().size());
    assertThrows(UnsupportedOperationException.class, () -> base.inventory().clear());
    assertNotEquals(
        base,
        key(
            List.of(new PreviewCacheKey.StackState(null, 15, DataComponentPatch.EMPTY)),
            false,
            0,
            AxisDirection.POSITIVE));
    assertNotEquals(base, key(List.of(stack), true, 0, AxisDirection.POSITIVE));
    assertNotEquals(base, key(List.of(stack), false, 1, AxisDirection.POSITIVE));
    assertNotEquals(base, key(List.of(stack), false, 0, AxisDirection.NEGATIVE));
  }

  private static PreviewCacheKey key(
      List<PreviewCacheKey.StackState> items,
      boolean smooth,
      long revision,
      AxisDirection direction) {
    return new PreviewCacheKey(
        BlockPos.ZERO,
        null,
        new Vec3(2, 0, 1),
        direction,
        null,
        null,
        items,
        false,
        false,
        smooth,
        revision);
  }
}
