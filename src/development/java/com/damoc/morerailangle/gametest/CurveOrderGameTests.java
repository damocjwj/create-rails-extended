/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.gametest;

import com.damoc.morerailangle.mixin.PlacementInfoAccessor;
import com.damoc.morerailangle.registry.MRAContent;
import com.damoc.morerailangle.track.*;
import com.simibubi.create.content.trains.track.*;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("morerailangle")
@PrefixGameTestTemplate(false)
public final class CurveOrderGameTests {
  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "curveorder01")
  public static void nativeRuntimePrimarySecondaryAndReloadAgree(GameTestHelper h) {
    BlockPos p = new BlockPos(-12, 80, -12), q = p.offset(6, 0, 6);
    Vec3 a = RationalAxis.X1_Z6.unit(1), b = RationalAxis.X2_Z1.unit(-1);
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
    var expected =
        RationalCurveHandles.fit(curve.starts.getFirst(), curve.starts.getSecond(), a, b);
    h.assertTrue(
        expected != null && Math.abs(curve.getHandleLength() - expected.handleLength()) < 1e-10,
        "Native Runtime did not apply the rational handle mixin");
    checkReverse(h, curve, curve.secondary());
    var restored = new BezierConnection(curve.write(p), p);
    checkReverse(h, curve, restored.secondary());
    var stock =
        new BezierConnection(
            Couple.create(BlockPos.ZERO, new BlockPos(7, 0, 7)),
            Couple.create(Vec3.ZERO, new Vec3(7, 0, 7)),
            Couple.create(new Vec3(1, 0, 0), new Vec3(0, 0, -1)),
            Couple.create(new Vec3(0, 1, 0), new Vec3(0, 1, 0)),
            true,
            false,
            TrackMaterial.ANDESITE);
    h.assertTrue(
        Math.abs(stock.getHandleLength() - 7 * 4.0 / 3 * Math.tan(Math.PI / 8)) < 1e-5,
        "Stock circular turn changed");
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "curveorder02",
      timeoutTicks = 100)
  public static void actualPlacementOrderIgnoresBackLinks(GameTestHelper h) {
    var first = RationalAxis.X1_Z6;
    var second = RationalAxis.X2_Z1;
    int scenario = 0;
    for (boolean smooth : new boolean[] {false, true})
      for (int mask = 0; mask < 4; mask++) {
        BezierConnection forward = null;
        BlockPos origin = null;
        for (boolean reverse : new boolean[] {false, true}) {
          // Independent locations, safely above the old regression arenas.
          BlockPos p = h.absolutePos(new BlockPos(32 * scenario++, 160, 100));
          BlockPos q = p.offset(6, 0, 7); // (6,6) is rejected by native minimum-turn-space checks.
          node(h, p, first);
          node(h, q, second);
          if ((mask & 1) != 0) {
            BlockPos peer = first.offset(p, -1, p.getY());
            node(h, peer, first);
            RationalStraightLinks.connect(h.getLevel(), p, peer, TrackMaterial.ANDESITE);
          }
          if ((mask & 2) != 0) {
            BlockPos peer = second.offset(q, 1, q.getY());
            node(h, peer, second);
            RationalStraightLinks.connect(h.getLevel(), q, peer, TrackMaterial.ANDESITE);
          }
          var stack = TrackMaterial.ANDESITE.asStack();
          BlockPos start = reverse ? q : p, end = reverse ? p : q;
          Vec3 look = reverse ? second.unit(-1) : first.unit(1);
          h.assertTrue(
              TrackBlockItem.select(h.getLevel(), start, look, stack),
              "Cannot select curve source");
          var info =
              TrackPlacement.tryConnect(
                  h.getLevel(),
                  h.makeMockPlayer(GameType.CREATIVE),
                  end,
                  h.getLevel().getBlockState(end),
                  stack,
                  false,
                  smooth);
          var access = (PlacementInfoAccessor) (Object) info;
          h.assertTrue(
              access.morerailangle$isValid() && access.morerailangle$getCurve() != null,
              "Order placement rejected: " + access.morerailangle$getMessage());
          var curve = access.morerailangle$getCurve();
          checkReverse(h, curve, curve.secondary());
          var source = RationalTrackBlock.getAnchor(h.getLevel(), curve.bePositions.getFirst());
          var target = RationalTrackBlock.getAnchor(h.getLevel(), curve.bePositions.getSecond());
          h.assertTrue(
              source.getConnections().containsKey(target.getBlockPos())
                  && target.getConnections().containsKey(source.getBlockPos()),
              "Missing persisted primary/secondary");
          if (!reverse) {
            forward = curve;
            origin = p;
          } else {
            h.assertTrue(
                Math.abs(forward.getHandleLength() - curve.getHandleLength()) < 1e-9,
                "Actual reverse placement changed handles, back-link mask=" + mask);
            Vec3 shift = Vec3.atLowerCornerOf(p.subtract(origin));
            for (int i = 0; i <= 32; i++)
              h.assertTrue(
                  forward
                          .getPosition(i / 32.0)
                          .add(shift)
                          .distanceTo(curve.getPosition(1 - i / 32.0))
                      < 1e-3,
                  "Actual placement shape depends on direction");
          }
        }
      }
    h.runAfterDelay(5, h::succeed);
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "curveorder03")
  public static void straightFirstAllowsSameSideCurveBranch(GameTestHelper h) {
    for (int mask = 1; mask <= 3; mask++) {
      BlockPos p = h.absolutePos(new BlockPos(mask * 32, 180, 100)), q = p.offset(6, 0, 7);
      var a = RationalAxis.X1_Z6;
      var b = RationalAxis.X2_Z1;
      node(h, p, a);
      node(h, q, b);
      BlockPos peerA = a.offset(p, 1, p.getY()), peerB = b.offset(q, -1, q.getY());
      if ((mask & 1) != 0) {
        node(h, peerA, a);
        RationalStraightLinks.connect(h.getLevel(), p, peerA, TrackMaterial.ANDESITE);
      }
      if ((mask & 2) != 0) {
        node(h, peerB, b);
        RationalStraightLinks.connect(h.getLevel(), q, peerB, TrackMaterial.ANDESITE);
      }
      var stack = TrackMaterial.ANDESITE.asStack();
      h.assertTrue(
          TrackBlockItem.select(h.getLevel(), p, a.unit(1), stack),
          "Cannot select straight branch");
      var info =
          (PlacementInfoAccessor)
              (Object)
                  TrackPlacement.tryConnect(
                      h.getLevel(),
                      h.makeMockPlayer(GameType.CREATIVE),
                      q,
                      h.getLevel().getBlockState(q),
                      stack,
                      false,
                      true);
      h.assertTrue(
          info.morerailangle$isValid() && info.morerailangle$getCurve() != null,
          "Existing straight rejected same-side curve: " + info.morerailangle$getMessage());
      var curve = info.morerailangle$getCurve();
      h.assertTrue(
          curve.bePositions.getFirst().equals(p) && curve.bePositions.getSecond().equals(q),
          "Test lost its intended branch owners");
      h.assertTrue(
          curve.starts.getFirst().distanceTo(Vec3.atBottomCenterOf(p).add(a.unit(1).scale(.5)))
                  < 1e-9
              && curve
                      .starts
                      .getSecond()
                      .distanceTo(Vec3.atBottomCenterOf(q).add(b.unit(-1).scale(.5)))
                  < 1e-9,
          "Existing straight moved short curve ports");
      var ownerA = RationalTrackBlock.getAnchor(h.getLevel(), p);
      var ownerB = RationalTrackBlock.getAnchor(h.getLevel(), q);
      h.assertTrue(
          ownerA.getConnections().containsKey(q) && ownerB.getConnections().containsKey(p),
          "Missing branch curve pair");
      if ((mask & 1) != 0)
        h.assertTrue(ownerA.straightLinks().containsKey(peerA), "Curve deleted source straight");
      if ((mask & 2) != 0)
        h.assertTrue(ownerB.straightLinks().containsKey(peerB), "Curve deleted target straight");
    }
    h.succeed();
  }

  private static void node(GameTestHelper h, BlockPos pos, RationalAxis axis) {
    h.getLevel()
        .setBlockAndUpdate(
            pos,
            MRAContent.RATIONAL_TRACK_ANCHOR
                .get()
                .defaultBlockState()
                .setValue(RationalTrackBlock.AXIS, axis)
                .setValue(TrackBlock.HAS_BE, true));
  }

  private record BranchCase(
      BlockPos source,
      BlockPos target,
      int sign,
      boolean smooth,
      boolean straightFirst,
      BezierConnection saved) {}

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "curveorder04",
      timeoutTicks = 100)
  public static void branchGeometryIsIndependentOfConstructionOrderAfterTicksAndReload(
      GameTestHelper h) {
    var cases = new java.util.ArrayList<BranchCase>();
    int arena = 0;
    for (boolean smooth : new boolean[] {false, true})
      for (int sign : new int[] {-1, 1})
        for (boolean straightFirst : new boolean[] {true, false}) {
          BlockPos p = h.absolutePos(new BlockPos(40 * arena++, 210, 100));
          BlockPos q = p.offset(6 * sign, 0, 7 * sign);
          node(h, p, RationalAxis.X1_Z6);
          node(h, q, RationalAxis.X2_Z1);
          BezierConnection saved = null;
          if (straightFirst) placeThroughStraight(h, p, RationalAxis.X1_Z6);
          else saved = placeBranch(h, p, q, sign, smooth);
          cases.add(new BranchCase(p, q, sign, smooth, straightFirst, saved));
        }
    h.runAfterDelay(
        5,
        () -> {
          var completed = new java.util.ArrayList<BranchCase>();
          for (var scenario : cases) {
            var curve = scenario.saved;
            if (scenario.straightFirst)
              curve =
                  placeBranch(h, scenario.source, scenario.target, scenario.sign, scenario.smooth);
            else placeThroughStraight(h, scenario.source, RationalAxis.X1_Z6);
            completed.add(
                new BranchCase(
                    scenario.source,
                    scenario.target,
                    scenario.sign,
                    scenario.smooth,
                    scenario.straightFirst,
                    curve));
          }
          h.runAfterDelay(
              5,
              () -> {
                assertBranchCases(h, completed);
                var owners = new java.util.LinkedHashSet<BlockPos>();
                for (var scenario : completed) {
                  owners.add(scenario.source);
                  owners.add(scenario.target);
                  owners.add(scenario.saved.bePositions.getFirst());
                  owners.add(scenario.saved.bePositions.getSecond());
                  for (int sign : new int[] {-1, 1})
                    owners.add(
                        RationalAxis.X1_Z6.offset(scenario.source, sign, scenario.source.getY()));
                }
                for (var pos : owners) {
                  var be = RationalTrackBlock.getAnchor(h.getLevel(), pos);
                  var restored =
                      net.minecraft.world.level.block.entity.BlockEntity.loadStatic(
                          pos,
                          be.getBlockState(),
                          be.saveWithFullMetadata(h.getLevel().registryAccess()),
                          h.getLevel().registryAccess());
                  h.getLevel().setBlockEntity(restored);
                }
                // Remote independent arenas need explicit discovery rather than relying on chunk
                // ticks.
                for (var pos : owners)
                  TrackPropagator.onRailAdded(h.getLevel(), pos, h.getLevel().getBlockState(pos));
                h.runAfterDelay(
                    5,
                    () -> {
                      assertBranchCases(h, completed);
                      for (var scenario : completed) {
                        var location =
                            LaneLocation.tag(
                                new com.simibubi.create.content.trains.graph.TrackNodeLocation(
                                        Vec3.atBottomCenterOf(scenario.source))
                                    .in(h.getLevel()),
                                TrackLane.of(RationalAxis.X1_Z6));
                        var graph =
                            com.simibubi.create.Create.RAILWAYS
                                .sided(h.getLevel())
                                .getGraph(h.getLevel(), location);
                        h.assertTrue(
                            graph != null && graph.locateNode(location) != null,
                            "Reload lost branch graph");
                        var edges = graph.getConnectionsFrom(graph.locateNode(location)).values();
                        h.assertTrue(
                            edges.stream().filter(e -> !e.isTurn()).count() == 2
                                && edges.stream().anyMatch(e -> e.isTurn()),
                            "Graph must retain both straight exits and the branch");
                        h.getLevel()
                            .destroyBlock(
                                RationalAxis.X1_Z6.offset(
                                    scenario.source, -1, scenario.source.getY()),
                                false);
                      }
                      h.runAfterDelay(
                          5,
                          () -> {
                            assertBranchCases(h, completed, 2);
                            h.succeed();
                          });
                    });
              });
        });
  }

  private static void placeThroughStraight(GameTestHelper h, BlockPos middle, RationalAxis axis) {
    for (int sign : new int[] {-1, 1}) {
      BlockPos end = axis.offset(middle, sign, middle.getY());
      var stack = TrackMaterial.ANDESITE.asStack();
      h.assertTrue(
          TrackBlockItem.select(h.getLevel(), middle, axis.unit(sign), stack),
          "Cannot select branch core for straight");
      var state =
          MRAContent.RATIONAL_TRACK_ANCHOR
              .get()
              .defaultBlockState()
              .setValue(RationalTrackBlock.AXIS, axis)
              .setValue(TrackBlock.HAS_BE, true);
      var info =
          (PlacementInfoAccessor)
              (Object)
                  TrackPlacement.tryConnect(
                      h.getLevel(),
                      h.makeMockPlayer(GameType.CREATIVE),
                      end,
                      state,
                      stack,
                      false,
                      false);
      h.assertTrue(
          info.morerailangle$isValid() && info.morerailangle$getCurve() == null,
          "Through straight failed: " + info.morerailangle$getMessage());
    }
  }

  private static BezierConnection placeBranch(
      GameTestHelper h, BlockPos source, BlockPos target, int sign, boolean smooth) {
    var stack = TrackMaterial.ANDESITE.asStack();
    h.assertTrue(
        TrackBlockItem.select(h.getLevel(), source, RationalAxis.X1_Z6.unit(sign), stack),
        "Cannot select branch core");
    var info =
        (PlacementInfoAccessor)
            (Object)
                TrackPlacement.tryConnect(
                    h.getLevel(),
                    h.makeMockPlayer(GameType.CREATIVE),
                    target,
                    h.getLevel().getBlockState(target),
                    stack,
                    false,
                    smooth);
    h.assertTrue(
        info.morerailangle$isValid() && info.morerailangle$getCurve() != null,
        "Branch failed: " + info.morerailangle$getMessage());
    // Snapshot through native persistence, not a mutable reference later reused by placement.
    var curve = info.morerailangle$getCurve();
    return new BezierConnection(
        curve.write(curve.bePositions.getFirst()), curve.bePositions.getFirst());
  }

  private static void assertBranchCases(GameTestHelper h, java.util.List<BranchCase> cases) {
    assertBranchCases(h, cases, 3);
  }

  private static void assertBranchCases(
      GameTestHelper h, java.util.List<BranchCase> cases, int expectedMask) {
    for (int i = 0; i < cases.size(); i++) {
      var scenario = cases.get(i);
      var saved = scenario.saved;
      var current =
          RationalTrackBlock.getAnchor(h.getLevel(), saved.bePositions.getFirst())
              .getConnections()
              .get(saved.bePositions.getSecond());
      h.assertTrue(current != null, "Growing straight lost branch");
      for (boolean first : new boolean[] {true, false}) {
        h.assertTrue(
            current
                    .starts
                    .get(first)
                    .distanceTo(
                        RationalTrackGeometry.corePort(
                            current.bePositions.get(first), current.axes.get(first)))
                < 1e-9,
            "Curve left its fixed short core");
        h.assertTrue(
            current.starts.get(first).distanceTo(saved.starts.get(first)) < 1e-9,
            "Existing curve port moved");
      }
      checkReverse(
          h,
          current,
          RationalTrackBlock.getAnchor(h.getLevel(), current.bePositions.getSecond())
              .getConnections()
              .get(current.bePositions.getFirst()));
      h.assertTrue(
          RationalStraightLinks.mask(h.getLevel(), scenario.source, RationalAxis.X1_Z6)
              == expectedMask,
          "Branch lost through straight");
      for (int sample = 0; sample <= 32; sample++)
        h.assertTrue(
            current.getPosition(sample / 32.0).distanceTo(saved.getPosition(sample / 32.0)) < 1e-6,
            "Growing straight changed saved curve geometry");
      if (i % 2 == 0) continue;
      var other = cases.get(i - 1);
      Vec3 shift = Vec3.atLowerCornerOf(scenario.source.subtract(other.source));
      for (boolean first : new boolean[] {true, false})
        h.assertTrue(
            other
                .saved
                .bePositions
                .get(first)
                .offset(scenario.source.subtract(other.source))
                .equals(current.bePositions.get(first)),
            "Construction order changed final curve owner/extent");
      for (int sample = 0; sample <= 32; sample++)
        h.assertTrue(
            other
                    .saved
                    .getPosition(sample / 32.0)
                    .add(shift)
                    .distanceTo(current.getPosition(sample / 32.0))
                < 1e-3,
            "Construction order changed branch shape");
    }
  }

  private static void checkReverse(GameTestHelper h, BezierConnection a, BezierConnection b) {
    h.assertTrue(
        Math.abs(a.getHandleLength() - b.getHandleLength()) < 1e-9,
        "Primary/secondary handles differ");
    h.assertTrue(
        Math.abs(a.getLength() - b.getLength()) < 1e-3, "Primary/secondary lengths differ");
    for (int i = 0; i <= 32; i++) {
      double t = i / 32.0;
      h.assertTrue(
          a.getPosition(t).distanceTo(b.getPosition(1 - t)) < 1e-3,
          "Native cubic is not reversible");
      h.assertTrue(
          CenteredCurve.position(a, t).distanceTo(CenteredCurve.position(b, 1 - t)) < 1e-6,
          "Graph collar path differs from reverse path");
    }
  }
}
