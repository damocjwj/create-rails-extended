/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackNode;
import java.util.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** Conservative per-graph source-node index. Native graph code still registers every actual hit. */
public final class TrackIntersectionIndex {
  private record Cell(ResourceKey<Level> dimension, int x, int z) {}

  private record Entry(AABB bounds, ResourceKey<Level> dimension, List<Cell> cells) {}

  private final Map<TrackNode, Entry> entries = new IdentityHashMap<>();
  private final Map<Cell, Set<TrackNode>> buckets = new HashMap<>();
  private final Set<TrackNode> oversized = Collections.newSetFromMap(new IdentityHashMap<>());

  public void remove(TrackNode node) {
    var old = entries.remove(node);
    if (old == null) return;
    oversized.remove(node);
    for (var cell : old.cells) {
      var bucket = buckets.get(cell);
      bucket.remove(node);
      if (bucket.isEmpty()) buckets.remove(cell);
    }
  }

  public void update(TrackNode node, Collection<TrackEdge> edges) {
    remove(node);
    AABB bounds = null;
    for (var edge : edges) {
      if (edge.isInterDimensional()) continue;
      var next = bounds(edge);
      bounds = bounds == null ? next : bounds.minmax(next);
    }
    if (bounds == null) return;
    var dimension = node.getLocation().dimension;
    var cells = cells(bounds, dimension);
    entries.put(node, new Entry(bounds, dimension, cells));
    if (cells.isEmpty()) oversized.add(node);
    else
      for (var cell : cells)
        buckets
            .computeIfAbsent(cell, key -> Collections.newSetFromMap(new IdentityHashMap<>()))
            .add(node);
  }

  public Collection<TrackNode> query(TrackEdge edge) {
    if (edge.isInterDimensional()) return List.of();
    var area = bounds(edge);
    var dimension = edge.node1.getLocation().dimension;
    var cells = cells(area, dimension);
    Set<TrackNode> result = Collections.newSetFromMap(new IdentityHashMap<>());
    if (cells.isEmpty()) result.addAll(entries.keySet());
    else {
      result.addAll(oversized);
      for (var cell : cells) {
        var bucket = buckets.get(cell);
        if (bucket != null) result.addAll(bucket);
      }
    }
    result.removeIf(
        node -> {
          var entry = entries.get(node);
          return !Objects.equals(entry.dimension, dimension) || !entry.bounds.intersects(area);
        });
    return result;
  }

  public static AABB bounds(TrackEdge edge) {
    var result =
        new AABB(edge.node1.getLocation().getLocation(), edge.node2.getLocation().getLocation());
    var curve = edge.getTurn();
    if (curve != null) {
      // Use the cubic's control hull, not only its node positions or sampled extrema.
      // Include native bounds as well, retaining its safety margin and slope handling.
      double handle = curve.getHandleLength();
      for (boolean first : new boolean[] {true, false}) {
        var p = curve.starts.get(first);
        var control = p.add(curve.axes.get(first).scale(handle));
        result = result.minmax(new AABB(p, control));
      }
      result = result.minmax(curve.getBounds());
    }
    return result.inflate(SpatialCurves.isSpatialEdge(edge) ? 2.75 : 1e-5);
  }

  private static List<Cell> cells(AABB box, ResourceKey<Level> dimension) {
    int x0 = (int) Math.floor(box.minX / 16), x1 = (int) Math.floor(box.maxX / 16);
    int z0 = (int) Math.floor(box.minZ / 16), z1 = (int) Math.floor(box.maxZ / 16);
    long count = ((long) x1 - x0 + 1) * ((long) z1 - z0 + 1);
    // Very long third-party edges remain in a conservative fallback; no unbounded bucket fill.
    if (count <= 0 || count > 4096) return List.of();
    var cells = new ArrayList<Cell>((int) count);
    for (int x = x0; x <= x1; x++)
      for (int z = z0; z <= z1; z++) cells.add(new Cell(dimension, x, z));
    return cells;
  }
}
