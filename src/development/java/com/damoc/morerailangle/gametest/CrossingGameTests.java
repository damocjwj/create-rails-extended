/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.gametest;

import com.damoc.morerailangle.registry.MRAContent;
import com.damoc.morerailangle.track.*;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.graph.*;
import com.simibubi.create.content.trains.track.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("morerailangle")
@PrefixGameTestTemplate(false)
public final class CrossingGameTests {
  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "crossing08",
      timeoutTicks = 100)
  public static void boundSingleLaneRejectsOverlayBeforeCharging(GameTestHelper h) {
    var center = h.absolutePos(new BlockPos(0, 120, 90));
    var axis = RationalAxis.X6_Z1;
    var a = center.offset(-6, 0, -1);
    var b = center.offset(6, 0, 1);
    node(h, a, axis);
    connect(h, a, b, state(TrackLane.of(axis)), axis.vector());
    TrackPropagator.onRailAdded(h.getLevel(), center, h.getLevel().getBlockState(center));
    h.runAfterDelay(
        12,
        () -> {
          var pc = address(h, center, TrackLane.of(axis));
          var pb = address(h, b, TrackLane.of(axis));
          var graph = Create.RAILWAYS.getGraph(h.getLevel(), pc);
          h.assertTrue(graph != null, "Bound lane graph missing");
          signal(graph, pc, pb, .1);
          h.assertTrue(
              TrackOverlay.bound(h.getLevel(), center),
              "Native signal not detected on single lane");
          var crossing = RationalAxis.X1_Z2;
          var start = center.offset(-1, 0, -2);
          var end = center.offset(1, 0, 2);
          node(h, start, crossing);
          var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
          var stack = TrackMaterial.ANDESITE.asStack().copyWithCount(16);
          player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
          TrackBlockItem.select(h.getLevel(), start, crossing.vector(), stack);
          var info =
              TrackPlacement.tryConnect(
                  h.getLevel(), player, end, state(TrackLane.of(crossing)), stack, false, false);
          var result = (com.damoc.morerailangle.mixin.PlacementInfoAccessor) (Object) info;
          h.assertTrue(
              !result.morerailangle$isValid()
                  && result.morerailangle$getMessage().endsWith("rational_bound_target"),
              "Bound overlay was not rejected clearly: " + result.morerailangle$getMessage());
          h.assertTrue(
              stack.getCount() == 16
                  && RationalTrackBlock.getAnchor(h.getLevel(), center).lanes().size() == 1
                  && h.getLevel().isEmptyBlock(end),
              "Rejected bound overlay mutated/charged");
          for (var point : List.copyOf(graph.getPoints(EdgePointType.SIGNAL)))
            graph.removePoint(EdgePointType.SIGNAL, point.id);
          connect(h, start, end, state(TrackLane.of(crossing)), crossing.vector());
          h.assertTrue(
              RationalTrackBlock.getAnchor(h.getLevel(), center).lanes().size() == 2,
              "Unbound overlay remained blocked");
          h.succeed();
        });
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "crossing07",
      timeoutTicks = 100)
  public static void shallowCenterCrossingStaysOnLaneAndWrenchRefundsAll(GameTestHelper h) {
    var center = h.absolutePos(new BlockPos(0, 110, 90));
    var lanes = List.of(TrackLane.of(RationalAxis.X6_Z1), TrackLane.of(RationalAxis.XN6_Z1));
    for (var lane : lanes) {
      var d = new BlockPos(lane.dx(), 0, lane.dz());
      h.getLevel().setBlockAndUpdate(center.subtract(d), state(lane));
      connect(h, center.subtract(d), center.offset(d), state(lane), lane.vector());
    }
    TrackPropagator.onRailAdded(h.getLevel(), center, h.getLevel().getBlockState(center));
    h.runAfterDelay(
        12,
        () -> {
          for (var lane : lanes) {
            var d = new BlockPos(lane.dx(), 0, lane.dz());
            var address = address(h, center, lane);
            var graph = Create.RAILWAYS.getGraph(h.getLevel(), address);
            h.assertTrue(graph != null, "Missing co-located lane graph");
            var n = graph.locateNode(address);
            var left = graph.locateNode(address(h, center.subtract(d), lane));
            var edge = graph.getConnectionsFrom(left).get(n);
            var otherLane = lanes.get(1 - lanes.indexOf(lane));
            var otherAddress = address(h, center, otherLane);
            var otherGraph = Create.RAILWAYS.getGraph(h.getLevel(), otherAddress);
            var otherNode = otherGraph.locateNode(otherAddress);
            var otherEdge = otherGraph.getConnectionsFrom(otherNode).values().iterator().next();
            h.assertTrue(
                !edge.getEdgeData().getIntersections().isEmpty(),
                "Center-end crossing omitted from conflict records: "
                    + lane
                    + " sameGraph="
                    + (graph == otherGraph)
                    + " geometricHits="
                    + CenteredIntersections.find(edge, otherEdge).size()
                    + " otherHits="
                    + otherEdge.getEdgeData().getIntersections().size());
            var point =
                new com.simibubi.create.content.trains.entity.TravellingPoint(
                    left, n, edge, .1, false);
            double length = 2 * lane.vector().length() - .2;
            h.assertTrue(
                Math.abs(point.travel(graph, length, point.random()) - length) < 1e-6
                    && !point.blocked,
                "Crossing route blocked");
            h.assertTrue(
                LaneLocation.id(point.node1.getLocation()) == lane.id()
                    && LaneLocation.id(point.node2.getLocation()) == lane.id(),
                "Shallow crossing switched lanes");
            var palette = new DimensionPalette();
            var restored =
                TrackGraph.read(
                    graph.write(h.getLevel().registryAccess(), palette),
                    h.getLevel().registryAccess(),
                    palette);
            h.assertTrue(
                restored.locateNode(address) != null
                    && restored.getNodes().equals(graph.getNodes()),
                "Graph reload merged lane identities");
          }
          var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
          player.setItemInHand(
              net.minecraft.world.InteractionHand.MAIN_HAND,
              com.simibubi.create.AllItems.WRENCH.asStack());
          var hit =
              new net.minecraft.world.phys.BlockHitResult(
                  Vec3.atCenterOf(center), net.minecraft.core.Direction.UP, center, false);
          var context =
              new net.minecraft.world.item.context.UseOnContext(
                  player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
          var block = (RationalTrackBlock) h.getLevel().getBlockState(center).getBlock();
          h.assertTrue(
              block.onSneakWrenched(h.getLevel().getBlockState(center), context).consumesAction(),
              "Wrench failed");
          h.assertTrue(h.getLevel().isEmptyBlock(center), "Wrench left crossing carrier");
          int count =
              player.getInventory().items.stream()
                  .filter(s -> s.is(TrackMaterial.ANDESITE.asStack().getItem()))
                  .mapToInt(net.minecraft.world.item.ItemStack::getCount)
                  .sum();
          h.assertTrue(
              count == 22,
              "Crossing wrench refund should be 2 cores + 4 x 5 extensions, got " + count);
          for (var lane : lanes)
            for (int sign : new int[] {-1, 1}) {
              var peer = center.offset(lane.dx() * sign, 0, lane.dz() * sign);
              h.assertTrue(
                  RationalTrackBlock.getAnchor(h.getLevel(), peer).straightLinks().isEmpty(),
                  "Wrench left reciprocal extension");
            }
          h.succeed();
        });
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "crossing06",
      timeoutTicks = 100)
  public static void stockCurveOwnerConversionPreservesCurveAndTargeting(GameTestHelper h) {
    var start = h.absolutePos(new BlockPos(0, 70, 90));
    var end = start.offset(24, 0, 8);
    h.getLevel().setBlockAndUpdate(start, state(new TrackLane(1, 0)));
    var info = connect(h, start, end, state(TrackLane.of(RationalAxis.X2_Z1)), new Vec3(1, 0, 0));
    var curve =
        ((com.damoc.morerailangle.mixin.PlacementInfoAccessor) (Object) info)
            .morerailangle$getCurve();
    h.assertTrue(curve != null, "No curve to preserve");
    var owner = curve.bePositions.getFirst();
    var peer = curve.bePositions.getSecond();
    var crossing = TrackLane.of(RationalAxis.X1_Z3);
    var delta = new BlockPos(crossing.dx(), 0, crossing.dz());
    h.getLevel().setBlockAndUpdate(owner.subtract(delta), state(crossing));
    connect(h, owner.subtract(delta), owner.offset(delta), state(crossing), crossing.vector());
    var be = RationalTrackBlock.getAnchor(h.getLevel(), owner);
    h.assertTrue(
        be != null && be.lanes().size() == 2 && be.getConnections().containsKey(peer),
        "Carrier conversion lost original curve");
    var remote = (TrackBlockEntity) h.getLevel().getBlockEntity(peer);
    h.assertTrue(
        remote.getConnections().containsKey(owner), "Carrier conversion removed reciprocal curve");
    h.assertTrue(
        be.getConnections().get(peer).equalsSansMaterial(curve),
        "Conversion changed native curve geometry");
    for (var p : List.of(owner, peer, owner.subtract(delta), owner.offset(delta)))
      TrackPropagator.onRailAdded(h.getLevel(), p, h.getLevel().getBlockState(p));
    h.runAfterDelay(
        12,
        () -> {
          var location =
              TrackGraphHelper.getBezierGraphLocationAt(
                  h.getLevel(),
                  owner,
                  net.minecraft.core.Direction.AxisDirection.NEGATIVE,
                  new BezierTrackPointLocation(peer, 2));
          h.assertTrue(location != null, "Converted stock curve lost signal/target graph location");
          h.succeed();
        });
  }

  private static net.minecraft.world.level.block.state.BlockState state(TrackLane lane) {
    return lane.rational() == null
        ? TrackMaterial.ANDESITE
            .getBlock()
            .defaultBlockState()
            .setValue(TrackBlock.SHAPE, lane.stockShape())
        : MRAContent.RATIONAL_TRACK_ANCHOR
            .get()
            .defaultBlockState()
            .setValue(RationalTrackBlock.AXIS, lane.rational());
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "crossing05",
      timeoutTicks = 200)
  public static void everyMixedAxisPairPlacesInBothOrders(GameTestHelper h) {
    int index = 0;
    for (int a = 0; a < TrackLane.ALL.size(); a++)
      for (int b = a + 1; b < TrackLane.ALL.size(); b++)
        for (int reverse = 0; reverse < 2; reverse++) {
          var first = TrackLane.ALL.get(reverse == 0 ? a : b);
          var second = TrackLane.ALL.get(reverse == 0 ? b : a);
          if (first.rational() == null && second.rational() == null) continue;
          var center =
              h.absolutePos(new BlockPos((index % 20) * 24 - 240, 140, (index / 20) * 24 + 180));
          index++;
          for (var lane : List.of(first, second)) {
            var delta = new BlockPos(lane.dx(), 0, lane.dz());
            var start = center.subtract(delta);
            var end = center.offset(delta);
            h.getLevel().setBlockAndUpdate(start, state(lane));
            connect(h, start, end, state(lane), lane.vector());
          }
          var be = RationalTrackBlock.getAnchor(h.getLevel(), center);
          h.assertTrue(
              be != null && be.lanes().keySet().equals(Set.of(first, second)),
              "Pair overlay lost lanes: " + first + " / " + second);
          h.assertTrue(be.getConnections().isEmpty(), "Crossing created an unsolicited curve");
          // Clicking a crossing chooses the physical lane; it must not fall back to its primary
          // state.
          for (var lane : List.of(first, second)) {
            var stack = TrackMaterial.ANDESITE.asStack();
            h.assertTrue(
                TrackBlockItem.select(h.getLevel(), center, lane.vector(), stack),
                "Cannot select overlay");
            h.assertTrue(
                TrackLane.from(
                        stack
                            .get(com.simibubi.create.AllDataComponents.TRACK_CONNECTING_FROM)
                            .axis())
                    .equals(lane),
                "Selected wrong crossing lane");
          }
        }
    h.assertTrue(index == 368, "Pair matrix incomplete");
    h.succeed();
  }

  private static TrackPlacement.PlacementInfo connect(
      GameTestHelper h,
      BlockPos start,
      BlockPos end,
      net.minecraft.world.level.block.state.BlockState state,
      Vec3 axis) {
    var stack = TrackMaterial.ANDESITE.asStack();
    h.assertTrue(
        TrackBlockItem.select(h.getLevel(), start, axis, stack), "Cannot select crossing approach");
    var info =
        TrackPlacement.tryConnect(
            h.getLevel(),
            h.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE),
            end,
            state,
            stack,
            false,
            false);
    var access = (com.damoc.morerailangle.mixin.PlacementInfoAccessor) (Object) info;
    h.assertTrue(
        access.morerailangle$isValid(),
        "Crossing placement failed: " + access.morerailangle$getMessage());
    return info;
  }

  private static TrackNodeLocation address(GameTestHelper h, BlockPos pos, TrackLane lane) {
    return LaneLocation.tag(
        new TrackNodeLocation(Vec3.atBottomCenterOf(pos)).in(h.getLevel()), lane);
  }

  private static void node(GameTestHelper h, BlockPos p, RationalAxis axis) {
    h.getLevel()
        .setBlockAndUpdate(
            p,
            MRAContent.RATIONAL_TRACK_ANCHOR
                .get()
                .defaultBlockState()
                .setValue(RationalTrackBlock.AXIS, axis));
  }

  private static void signal(
      TrackGraph graph, TrackNodeLocation a, TrackNodeLocation b, double position) {
    var signal = EdgePointType.SIGNAL.create();
    signal.setId(UUID.randomUUID());
    signal.setLocation(net.createmod.catnip.data.Couple.create(a, b), position);
    graph.addPoint(EdgePointType.SIGNAL, signal);
  }

  /** Exercises native partitioning and Train occupancy, not an assembled/autodriven contraption. */
  private static void checkSignalOccupancy(
      GameTestHelper h,
      TrackGraph g1,
      TrackGraph g2,
      TrackNodeLocation pa,
      TrackNodeLocation pb,
      TrackNodeLocation pc,
      TrackNodeLocation pd,
      TrackEdge e1,
      TrackEdge e2) {
    for (double distance : new double[] {2.3, 4.8}) {
      signal(g1, pa, pb, distance);
      signal(g2, pc, pd, distance);
    }
    g1.tickPoints(true);
    g2.tickPoints(true);
    g1.resolveIntersectingEdgeGroups(h.getLevel());
    g2.resolveIntersectingEdgeGroups(h.getLevel());
    var groups = Create.RAILWAYS.sided(h.getLevel()).signalEdgeGroups;
    var group1 = groups.get(e1.getEdgeData().getGroupAtPosition(g1, e1.getLength() / 2));
    var group2 = groups.get(e2.getEdgeData().getGroupAtPosition(g2, e2.getLength() / 2));
    h.assertTrue(
        group1 != null && group2 != null && !group1.fallbackGroup && !group2.fallbackGroup,
        "Signals did not partition crossing");
    h.assertTrue(
        group1.intersecting.containsValue(group2.id), "Signal insertion lost crossing association");
    var front =
        new com.simibubi.create.content.trains.entity.TravellingPoint(
            g1.locateNode(pa), g1.locateNode(pb), e1, 4.5, false);
    var rear =
        new com.simibubi.create.content.trains.entity.TravellingPoint(
            g1.locateNode(pa), g1.locateNode(pb), e1, 2.5, false);
    var bogey =
        new com.simibubi.create.content.trains.entity.CarriageBogey(
            com.simibubi.create.AllBlocks.SMALL_BOGEY.get(),
            false,
            new net.minecraft.nbt.CompoundTag(),
            front,
            rear);
    var train =
        new com.simibubi.create.content.trains.entity.Train(
            UUID.randomUUID(),
            UUID.randomUUID(),
            g1,
            List.of(new com.simibubi.create.content.trains.entity.Carriage(bogey, null, 0)),
            List.of(),
            false,
            0);
    train.updateSignalBlocks = true;
    train.earlyTick(h.getLevel());
    h.assertTrue(
        train.occupiedSignalBlocks.containsKey(group1.id),
        "Train did not occupy physical crossing segment");
    h.assertTrue(
        group2.isOccupiedUnless((com.simibubi.create.content.trains.entity.Train) null),
        "Conflicting route ignores train occupancy");
    front.travel(g1, -2.3, front.random());
    rear.travel(g1, -2.3, rear.random());
    // Native manager clears the previous tick's occupancy before calling earlyTick again.
    groups.values().forEach(group -> group.trains.remove(train));
    train.updateSignalBlocks = true;
    train.earlyTick(h.getLevel());
    h.assertTrue(
        !train.occupiedSignalBlocks.containsKey(group1.id),
        "Train failed to leave crossing segment");
    h.assertTrue(
        !group2.isOccupiedUnless((com.simibubi.create.content.trains.entity.Train) null),
        "Released crossing remains blocked");
    groups.values().forEach(group -> group.trains.remove(train));
    for (var graph : List.of(g1, g2))
      for (var boundary : List.copyOf(graph.getPoints(EdgePointType.SIGNAL)))
        graph.removePoint(EdgePointType.SIGNAL, boundary.id);
    g1.tickPoints(true);
    g2.tickPoints(true);
    g1.resolveIntersectingEdgeGroups(h.getLevel());
    g2.resolveIntersectingEdgeGroups(h.getLevel());
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "crossing03")
  public static void allTwentyLanesPreserveIdentityAndMaterial(GameTestHelper h) {
    var pos = h.absolutePos(new BlockPos(0, 90, 80));
    node(h, pos, RationalAxis.X2_Z1);
    var material = TrackMaterial.ANDESITE;
    var alternate =
        new TrackMaterial(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                "morerailangle", "test_crossing_material"),
            "Crossing material",
            material.trackBlock,
            material.particle,
            material.sleeperIngredient,
            material.railsIngredient,
            material.trackType,
            () -> material::getModelHolder);
    int index = 0;
    for (var lane : TrackLane.ALL)
      TrackOverlay.add(h.getLevel(), pos, List.of(lane), index++ % 2 == 0 ? alternate : material);
    var be = RationalTrackBlock.getAnchor(h.getLevel(), pos);
    h.assertTrue(be.lanes().size() == 20, "Lost overlay lanes");
    h.assertTrue(
        be.lanes().containsValue(alternate) && be.lanes().containsValue(material),
        "Mixed lane materials collapsed");
    var before = new LinkedHashMap<>(be.lanes());
    TrackOverlay.add(h.getLevel(), pos, TrackLane.ALL, alternate);
    h.assertTrue(be.lanes().equals(before), "Repeated overlay replaced existing material");
    var tag = be.saveWithoutMetadata(h.getLevel().registryAccess());
    var copy = new RationalTrackBlockEntity(pos, be.getBlockState());
    copy.loadWithComponents(tag, h.getLevel().registryAccess());
    h.assertTrue(copy.lanes().equals(be.lanes()), "Lane/material NBT mismatch");
    var block = (RationalTrackBlock) be.getBlockState().getBlock();
    var points = block.getConnected(h.getLevel(), pos, be.getBlockState(), true, null);
    h.assertTrue(
        points.stream().filter(p -> LaneLocation.id(p) != 0).count() == 20
            && new HashSet<>(points).size() == 28,
        "Lane addresses collapsed in discovery");
    for (var point : points)
      for (var next : block.getConnected(h.getLevel(), pos, be.getBlockState(), false, point))
        h.assertTrue(
            LaneLocation.id(point) == 0
                || LaneLocation.id(next) == 0
                || LaneLocation.id(next) == LaneLocation.id(point),
            "Crossing allowed a route switch");
    for (var lane : TrackLane.ALL)
      if (lane.rational() == null) {
        var stock =
            material.getBlock().defaultBlockState().setValue(TrackBlock.SHAPE, lane.stockShape());
        h.assertTrue(
            TrackLane.from(
                    ((ITrackBlock) stock.getBlock())
                        .getTrackAxes(h.getLevel(), pos, stock)
                        .getFirst())
                .equals(lane),
            "Stock shape mapping reversed");
      }
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "crossing04",
      timeoutTicks = 100)
  public static void nativePlacementSupportsBothStockRationalOrders(GameTestHelper h) {
    var centers = new ArrayList<BlockPos>();
    for (int order = 0; order < 2; order++) {
      var a = h.absolutePos(new BlockPos(0, 100 + order * 10, 80));
      var axis = RationalAxis.X6_Z1;
      var center = a.offset(6, 0, 1);
      centers.add(center);
      var stock =
          TrackMaterial.ANDESITE
              .getBlock()
              .defaultBlockState()
              .setValue(TrackBlock.SHAPE, TrackShape.XO);
      var rational =
          MRAContent.RATIONAL_TRACK_ANCHOR
              .get()
              .defaultBlockState()
              .setValue(RationalTrackBlock.AXIS, axis);
      var west = center.offset(-4, 0, 0);
      var east = center.offset(4, 0, 0);
      node(h, a, axis);
      h.getLevel().setBlockAndUpdate(west, stock);
      if (order == 0) connect(h, west, east, stock, new Vec3(1, 0, 0));
      var info = connect(h, a, a.offset(12, 0, 2), rational, axis.unit(1));
      h.assertTrue(
          info.requiredTracks == 12, "Rational overlay cost changed: " + info.requiredTracks);
      if (order == 1) connect(h, west, east, stock, new Vec3(1, 0, 0));
      var be = RationalTrackBlock.getAnchor(h.getLevel(), center);
      h.assertTrue(
          be != null && be.lanes().size() == 2 && be.hasAxis(axis),
          "Stock/rational overlay replaced a lane");
      h.assertTrue(
          be.getConnections().isEmpty() && be.straightLinks().size() == 2,
          "Straight overlay created curve or lost link");
      for (var p : List.of(a, center, a.offset(12, 0, 2), west, east))
        TrackPropagator.onRailAdded(h.getLevel(), p, h.getLevel().getBlockState(p));
    }
    h.runAfterDelay(
        12,
        () -> {
          for (var center : centers) {
            var rational = address(h, center, TrackLane.of(RationalAxis.X6_Z1));
            var stock = address(h, center, new TrackLane(1, 0));
            var manager = Create.RAILWAYS.sided(h.getLevel());
            var ga = manager.getGraph(h.getLevel(), rational);
            var gb = manager.getGraph(h.getLevel(), stock);
            h.assertTrue(ga != null && gb != null, "Mixed carrier lost a graph lane");
            var node = ga.locateNode(rational);
            h.assertTrue(
                ga.getConnectionsFrom(node).keySet().stream()
                    .allMatch(n -> LaneLocation.id(n.getLocation()) == LaneLocation.id(rational)),
                "Rational route connected to stock axis");
          }
          h.succeed();
        });
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "crossing01")
  public static void coincidentGraphAddressesRemainDistinctAfterSaveAndNetwork(GameTestHelper h) {
    var pos = h.absolutePos(new BlockPos(0, 70, 1400));
    var palette = new DimensionPalette();
    var addresses = new HashSet<TrackNodeLocation>();
    var buffer = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
    try {
      for (var lane : TrackLane.ALL) {
        var p = address(h, pos, lane);
        addresses.add(p);
        h.assertTrue(
            p.getLocation().equals(Vec3.atBottomCenterOf(pos)),
            "Lane changed physical coordinates");
        h.assertTrue(p.equals(TrackNodeLocation.read(p.write(palette), palette)), "NBT lost lane");
        p.send(buffer, palette);
      }
      h.assertTrue(addresses.size() == 20, "Coincident lanes merged");
      for (var lane : TrackLane.ALL)
        h.assertTrue(
            address(h, pos, lane).equals(TrackNodeLocation.receive(buffer, palette)),
            "Network lost lane");
      h.assertTrue(!buffer.isReadable(), "Address framing mismatch");
    } finally {
      buffer.release();
    }
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "crossing02",
      timeoutTicks = 100)
  public static void crossingBetweenOwnersCreatesConflictNotNode(GameTestHelper h) {
    var a = h.absolutePos(new BlockPos(0, 70, 80));
    var b = a.offset(6, 0, 1);
    var c = a.offset(0, 0, 1);
    var d = a.offset(6, 0, 0);
    node(h, a, RationalAxis.X6_Z1);
    node(h, b, RationalAxis.X6_Z1);
    node(h, c, RationalAxis.XN6_Z1);
    node(h, d, RationalAxis.XN6_Z1);
    RationalStraightLinks.connect(h.getLevel(), a, b, TrackMaterial.ANDESITE);
    RationalStraightLinks.connect(h.getLevel(), c, d, TrackMaterial.ANDESITE);
    for (var p : List.of(a, b, c, d))
      TrackPropagator.onRailAdded(h.getLevel(), p, h.getLevel().getBlockState(p));
    h.runAfterDelay(
        15,
        () -> {
          var manager = Create.RAILWAYS.sided(h.getLevel());
          var pa = address(h, a, TrackLane.of(RationalAxis.X6_Z1));
          var pb = address(h, b, TrackLane.of(RationalAxis.X6_Z1));
          var pc = address(h, c, TrackLane.of(RationalAxis.XN6_Z1));
          var pd = address(h, d, TrackLane.of(RationalAxis.XN6_Z1));
          var g1 = manager.getGraph(h.getLevel(), pa);
          var g2 = manager.getGraph(h.getLevel(), pc);
          h.assertTrue(
              g1 != null && g2 != null && g1 != g2,
              "Crossing route graphs missing/merged: " + g1 + " / " + g2);
          var e1 = g1.getConnectionsFrom(g1.locateNode(pa)).get(g1.locateNode(pb));
          var e2 = g2.getConnectionsFrom(g2.locateNode(pc)).get(g2.locateNode(pd));
          h.assertTrue(e1 != null && e2 != null, "Missing physical straight edges");
          h.assertTrue(
              !e1.getEdgeData().getIntersections().isEmpty()
                  && !e2.getEdgeData().getIntersections().isEmpty(),
              "Non-node crossing missing native signal intersections");
          h.assertTrue(
              h.getLevel().isEmptyBlock(a.offset(3, 0, 0)),
              "Intersection created an unsolicited owner block");
          var hit = e1.getEdgeData().getIntersections().getFirst();
          h.assertTrue(
              Math.abs(hit.location - e1.getLength() / 2) < 1e-6,
              "Intersection not at physical midpoint");
          var group1 =
              manager.signalEdgeGroups.get(e1.getEdgeData().getGroupAtPosition(g1, hit.location));
          var group2 =
              manager.signalEdgeGroups.get(
                  e2.getEdgeData().getGroupAtPosition(g2, hit.targetLocation));
          h.assertTrue(
              group1 != null && group2 != null && group1.intersecting.containsValue(group2.id),
              "Native signal groups not linked");
          checkSignalOccupancy(h, g1, g2, pa, pb, pc, pd, e1, e2);
          h.getLevel().destroyBlock(c, false);
          h.runAfterDelay(
              10,
              () -> {
                h.assertTrue(
                    e1.getEdgeData().getIntersections().isEmpty(),
                    "Removed route left stale crossing records");
                h.assertTrue(
                    !group1.intersecting.containsValue(group2.id),
                    "Removed route left stale signal conflict");
                h.succeed();
              });
        });
  }
}
