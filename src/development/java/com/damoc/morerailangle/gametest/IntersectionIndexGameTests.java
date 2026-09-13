/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.gametest;

import com.damoc.morerailangle.track.*;
import com.simibubi.create.content.trains.graph.*;
import com.simibubi.create.content.trains.track.*;
import java.util.*;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("morerailangle")
@PrefixGameTestTemplate(false)
public final class IntersectionIndexGameTests {
  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "index01")
  public static void indexTracksInsertReplaceRemoveMergeSplitAndReload(GameTestHelper h) {
    var graph = new TrackGraph();
    var query = edge(h, new Vec3(-4, 80, -2), new Vec3(4, 80, 2), null);
    var near = edge(h, new Vec3(-2, 80, 4), new Vec3(2, 80, -4), null);
    insert(graph, near);
    for (int i = 1; i <= 256; i++)
      insert(graph, edge(h, new Vec3(64 * i, 80, -3), new Vec3(64 * i + 4, 80, 3), null));
    var access = (TrackIntersectionAccess) graph;
    h.assertTrue(
        access.morerailangle$intersectionCandidates(query).size() == 2,
        "Far sources leaked through broad phase");
    graph.disconnectNodes(near.node1, near.node2);
    h.assertTrue(
        access.morerailangle$intersectionCandidates(query).isEmpty(),
        "Disconnect left stale spatial entries");
    graph.putConnection(near.node1, near.node2, near);
    h.assertTrue(
        access.morerailangle$intersectionCandidates(query).contains(near.node1),
        "Insertion did not update live index");
    // Native removal discovers inbound neighbors through the reciprocal outgoing edges.
    // Restore a complete native pair before exercising removal.
    graph.putConnection(
        near.node2,
        near.node1,
        new TrackEdge(near.node2, near.node1, null, TrackMaterial.ANDESITE));
    graph.removeNode(null, near.node2.getLocation());
    h.assertTrue(
        access.morerailangle$intersectionCandidates(query).isEmpty(),
        "Removal left inbound spatial entries");
    insert(graph, near);
    var target = new TrackGraph();
    ((TrackIntersectionAccess) target)
        .morerailangle$intersectionCandidates(query); // prime empty target
    graph.transferAll(target);
    h.assertTrue(
        access.morerailangle$intersectionCandidates(query).isEmpty(),
        "Merged source retained entries");
    h.assertTrue(
        ((TrackIntersectionAccess) target).morerailangle$intersectionCandidates(query).size() == 2,
        "Merge target missed transferred edges");
    var split = new TrackGraph();
    ((TrackIntersectionAccess) split).morerailangle$intersectionCandidates(query);
    target.transfer(h.getLevel(), near.node1, split);
    target.transfer(h.getLevel(), near.node2, split);
    h.assertTrue(
        ((TrackIntersectionAccess) target).morerailangle$intersectionCandidates(query).isEmpty(),
        "Split source retained entries");
    h.assertTrue(
        ((TrackIntersectionAccess) split).morerailangle$intersectionCandidates(query).size() == 2,
        "Split target missed edges");
    var dimensions = new DimensionPalette();
    var loaded =
        TrackGraph.read(
            split.write(h.getLevel().registryAccess(), dimensions),
            h.getLevel().registryAccess(),
            dimensions);
    h.assertTrue(
        ((TrackIntersectionAccess) loaded).morerailangle$intersectionCandidates(query).size() == 2,
        "NBT reload missed indexed edges");
    // Same owners, new curve bulging far outside the original straight edge's bounds.
    var curved =
        new BezierConnection(
            Couple.create(
                BlockPos.containing(near.node1.getLocation().getLocation()),
                BlockPos.containing(near.node2.getLocation().getLocation())),
            Couple.create(
                near.node1.getLocation().getLocation(), near.node2.getLocation().getLocation()),
            Couple.create(new Vec3(1, 0, 0), new Vec3(1, 0, 0)),
            Couple.create(new Vec3(0, 1, 0), new Vec3(0, 1, 0)),
            true,
            false,
            TrackMaterial.ANDESITE);
    var replacement = new TrackEdge(near.node1, near.node2, curved, TrackMaterial.ANDESITE);
    split.putConnection(near.node1, near.node2, replacement);
    var mid = curved.getPosition(.5);
    var bulge = edge(h, mid.add(0, 0, -1), mid.add(0, 0, 1), null);
    h.assertTrue(
        ((TrackIntersectionAccess) split)
            .morerailangle$intersectionCandidates(bulge)
            .contains(near.node1),
        "Replacement ignored curve control hull");
    h.succeed();
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "index02")
  public static void cachedSweepMatchesExhaustiveIntersectionSamples(GameTestHelper h) {
    Vec3 a = RationalAxis.X1_Z6.unit(1), b = RationalAxis.X2_Z1.unit(-1);
    BlockPos p = new BlockPos(-20, 80, -20), q = p.offset(6, 0, 7);
    var curve =
        new BezierConnection(
            Couple.create(p, q),
            Couple.create(
                Vec3.atBottomCenterOf(p).add(a.scale(.5)),
                Vec3.atBottomCenterOf(q).add(b.scale(.5))),
            Couple.create(a, b),
            Couple.create(new Vec3(0, 1, 0), new Vec3(0, 1, 0)),
            true,
            false,
            TrackMaterial.ANDESITE);
    var primary =
        edge(h, CenteredCurve.graphEnd(curve, true), CenteredCurve.graphEnd(curve, false), curve);
    int hits = 0;
    for (int i = 0; i < 32; i++) {
      Vec3 c = primary.getPosition(null, (i + .5) / 32);
      var line = edge(h, c.add(-3, 0, -1), c.add(3, 0, 1), null);
      for (var pair :
          List.of(line, new TrackEdge(line.node2, line.node1, null, TrackMaterial.ANDESITE))) {
        var expected = exhaustive(primary, pair);
        var actual = CenteredIntersections.find(primary, pair);
        h.assertTrue(expected.size() == actual.size(), "Sweep changed intersection count");
        for (var hit : expected)
          h.assertTrue(
              actual.stream()
                  .anyMatch(v -> Math.abs(v[0] - hit[0]) < 1e-8 && Math.abs(v[1] - hit[1]) < 1e-8),
              "Sweep changed native distance parameters");
        h.assertTrue(
            CenteredIntersections.find(primary, pair).size() == actual.size(),
            "Cached repeat changed intersection");
        hits += actual.size();
      }
    }
    h.assertTrue(hits > 32, "Sweep test did not exercise enough real intersections");
    var above = edge(h, new Vec3(-20, 81, -20), new Vec3(-14, 81, -13), null);
    h.assertTrue(
        CenteredIntersections.find(primary, above).isEmpty(),
        "Grade-separated edges became conflicts");
    h.succeed();
  }

  private static List<double[]> exhaustive(TrackEdge a, TrackEdge b) {
    int na = a.isTurn() ? (int) Math.ceil(a.getLength() * 2) : 1,
        nb = b.isTurn() ? (int) Math.ceil(b.getLength() * 2) : 1;
    var hits = new ArrayList<double[]>();
    for (int i = 0; i < na; i++)
      for (int j = 0; j < nb; j++) {
        var p = a.getPosition(null, i / (double) na);
        var q = b.getPosition(null, j / (double) nb);
        var r = a.getPosition(null, (i + 1) / (double) na).subtract(p);
        var s = b.getPosition(null, (j + 1) / (double) nb).subtract(q);
        var d = q.subtract(p);
        double c = r.x * s.z - r.z * s.x;
        if (Math.abs(c) < 1e-10) continue;
        double t = (d.x * s.z - d.z * s.x) / c, u = (d.x * r.z - d.z * r.x) / c;
        if (t < 0 || t > 1 || u < 0 || u > 1) continue;
        double da = (i + t) / na * a.getLength(), db = (j + u) / nb * b.getLength();
        if (hits.stream().noneMatch(v -> Math.abs(v[0] - da) < 1e-5 && Math.abs(v[1] - db) < 1e-5))
          hits.add(new double[] {da, db});
      }
    return hits;
  }

  private static TrackEdge edge(GameTestHelper h, Vec3 a, Vec3 b, BezierConnection curve) {
    var n1 =
        new TrackNode(
            new TrackNodeLocation(a).in(h.getLevel()), TrackGraph.nextNodeId(), new Vec3(0, 1, 0));
    var n2 =
        new TrackNode(
            new TrackNodeLocation(b).in(h.getLevel()), TrackGraph.nextNodeId(), new Vec3(0, 1, 0));
    return new TrackEdge(n1, n2, curve, TrackMaterial.ANDESITE);
  }

  private static void insert(TrackGraph graph, TrackEdge edge) {
    graph.addNodeIfAbsent(edge.node1);
    graph.addNodeIfAbsent(edge.node2);
    graph.putConnection(edge.node1, edge.node2, edge);
    graph.putConnection(
        edge.node2,
        edge.node1,
        new TrackEdge(
            edge.node2,
            edge.node1,
            edge.getTurn() == null ? null : edge.getTurn().secondary(),
            TrackMaterial.ANDESITE));
  }
}
