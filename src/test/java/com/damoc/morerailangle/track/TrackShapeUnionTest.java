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

import com.google.common.cache.LoadingCache;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.shapes.*;
import org.junit.jupiter.api.Test;

class TrackShapeUnionTest {
  @Test
  void emptyAndSingleReturnOriginalObjects() {
    var single = Shapes.box(-.7, 0, -.3, 1.8, .25, 2.1);
    assertSame(Shapes.empty(), TrackShapeUnion.of(List.of()));
    assertSame(single, TrackShapeUnion.of(List.of(single)));
  }

  @Test
  void orderedUnionRetainsGeometryAndIsReused() {
    var a = Shapes.box(-.3, 0, 0, .7, .25, 1);
    var b = Shapes.box(.2, 0, -.2, 1.2, .5, .4);
    var components = new ArrayList<>(List.of(a, b));
    var result = TrackShapeUnion.of(components);
    assertEquals(Shapes.or(Shapes.or(Shapes.empty(), a), b).toAabbs(), result.toAabbs());
    assertSame(result, TrackShapeUnion.of(List.of(a, b)));
    components.clear();
    assertSame(result, TrackShapeUnion.of(List.of(a, b)));
  }

  @Test
  void changedComponentDoesNotUseStaleUnion() {
    var a = Shapes.box(0, 0, 0, 1, .25, 1);
    var b = Shapes.box(1, 0, 0, 2, .25, 1);
    var c = Shapes.box(1, 0, 0, 3, .5, 1);
    var before = TrackShapeUnion.of(List.of(a, b));
    var after = TrackShapeUnion.of(List.of(a, c));
    assertNotSame(before, after);
    assertTrue(Shapes.joinIsNotEmpty(before, after, BooleanOp.NOT_SAME));
  }

  @Test
  void cacheHasBoundedSize() throws Exception {
    var field = TrackShapeUnion.class.getDeclaredField("CACHE");
    field.setAccessible(true);
    var cache = (LoadingCache<?, ?>) field.get(null);
    var a = Shapes.box(0, 0, 0, 1, .25, 1);
    for (int i = 0; i < 1100; i++)
      TrackShapeUnion.of(List.of(a, Shapes.box(1, 0, 0, 2 + i * .001, .25, 1)));
    cache.cleanUp();
    assertTrue(cache.size() <= 1024);
  }
}
