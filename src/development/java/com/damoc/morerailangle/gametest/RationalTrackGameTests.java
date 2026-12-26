/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.gametest;

import com.damoc.morerailangle.MoreRailAngle;
import com.damoc.morerailangle.mixin.PlacementInfoAccessor;
import com.damoc.morerailangle.registry.MRAContent;
import com.damoc.morerailangle.track.*;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.trains.track.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MoreRailAngle.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RationalTrackGameTests {
  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "mra24",
      timeoutTicks = 100)
  public static void removingShortCurveOwnerSplitsBothSides(GameTestHelper h) {
    BlockPos start = arena(h, 23), target = start.offset(10, 0, 20);
    h.getLevel().setBlockAndUpdate(start, rational(RationalAxis.X2_Z1));
    var curve =
        access(connect(h, start, target, stock(TrackShape.ZO), RationalAxis.X2_Z1.unit(1), false))
            .morerailangle$getCurve();
    var removed = curve.bePositions.getFirst();
    var left = RationalAxis.X2_Z1.offset(removed, -1, removed.getY());
    h.runAfterDelay(
        12,
        () -> {
          var before = graphAt(h, left);
          var beforeRight =
              com.simibubi.create.content.trains.graph.TrackGraphHelper.getGraphLocationAt(
                  h.getLevel(), target, Direction.AxisDirection.POSITIVE, new Vec3(0, 0, 1));
          h.assertTrue(
              before != null && beforeRight != null && before == beforeRight.graph,
              "Curve removal setup not one graph");
          h.getLevel().destroyBlock(removed, false);
          h.getLevel()
              .getEntitiesOfClass(
                  net.minecraft.world.entity.item.ItemEntity.class,
                  new net.minecraft.world.phys.AABB(
                      Vec3.atLowerCornerOf(start.offset(-4, -4, -4)),
                      Vec3.atLowerCornerOf(start.offset(25, 5, 30))))
              .forEach(net.minecraft.world.entity.Entity::discard);
          h.runAfterDelay(
              8,
              () -> {
                var remaining = graphAt(h, left);
                var right =
                    com.simibubi.create.content.trains.graph.TrackGraphHelper.getGraphLocationAt(
                        h.getLevel(), target, Direction.AxisDirection.POSITIVE, new Vec3(0, 0, 1));
                h.assertTrue(
                    remaining != null && right != null && remaining != right.graph,
                    "Removing rational curve owner left disconnected branches in one graph");
                h.assertTrue(
                    RationalTrackGeometry.span(h.getLevel(), left, RationalAxis.X2_Z1).positive()
                        == .5,
                    "Curve owner removal left stretched neighbor");
                h.succeed();
              });
        });
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "mra23")
  public static void relativeLinkSaveAndHorizontalStructureRotation(GameTestHelper h) {
    BlockPos a = arena(h, 22);
    var axis = RationalAxis.X2_Z1;
    h.getLevel().setBlockAndUpdate(a, rational(axis));
    var curve =
        access(connect(h, a, a.offset(10, 0, 20), stock(TrackShape.ZO), axis.unit(1), false))
            .morerailangle$getCurve();
    var be = RationalTrackBlock.getAnchor(h.getLevel(), curve.bePositions.getFirst());
    var move = new BlockPos(-80, 0, -80);
    var moved =
        (RationalTrackBlockEntity)
            BlockEntity.loadStatic(
                be.getBlockPos().offset(move),
                be.getBlockState(),
                be.saveWithFullMetadata(h.getLevel().registryAccess()),
                h.getLevel().registryAccess());
    h.assertTrue(
        moved
            .straightLinks()
            .containsKey(axis.offset(moved.getBlockPos(), -1, moved.getBlockPos().getY())),
        "Straight links used absolute NBT positions");
    var transform =
        new com.simibubi.create.content.contraptions.StructureTransform(
            BlockPos.ZERO,
            Direction.Axis.Y,
            net.minecraft.world.level.block.Rotation.CLOCKWISE_90,
            net.minecraft.world.level.block.Mirror.NONE);
    moved.setBlockState(transform.apply(moved.getBlockState()));
    transform.apply(moved);
    var newAxis = moved.getBlockState().getValue(RationalTrackBlock.AXIS);
    h.assertTrue(
        newAxis == axis.rotate(net.minecraft.world.level.block.Rotation.CLOCKWISE_90),
        "Structure rotation lost rational axis");
    h.assertTrue(
        moved.straightLinks().keySet().stream()
            .allMatch(
                peer -> {
                  Integer k =
                      RationalTrackGeometry.primitiveCount(moved.getBlockPos(), peer, newAxis);
                  return k != null && Math.abs(k) == 1;
                }),
        "Structure rotation did not rotate paid link offsets");
    var rotated = moved.getConnections().values().iterator().next();
    h.assertTrue(
        CenteredCurve.hasCollar(rotated, true),
        "Structure rotation rounded the rational start port: "
            + rotated.starts.getFirst()
            + " / "
            + rotated.bePositions.getFirst()
            + " / "
            + rotated.axes.getFirst()
            + " rational="
            + RationalAxis.fromDirection(rotated.axes.getFirst()));
    // Test the other entity's native transformer too: the rational port is its SECOND endpoint.
    var other = (TrackBlockEntity) h.getLevel().getBlockEntity(curve.bePositions.getSecond());
    var movedOther =
        (TrackBlockEntity)
            BlockEntity.loadStatic(
                other.getBlockPos().offset(move),
                other.getBlockState(),
                other.saveWithFullMetadata(h.getLevel().registryAccess()),
                h.getLevel().registryAccess());
    movedOther.setBlockState(transform.apply(movedOther.getBlockState()));
    transform.apply(movedOther);
    h.assertTrue(
        CenteredCurve.hasCollar(movedOther.getConnections().values().iterator().next(), false),
        "Native stock transform rounded the remote rational port");
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "mra19",
      timeoutTicks = 100)
  public static void shortLinksPersistRetractAndAllowCurveSideBranch(GameTestHelper h) {
    BlockPos a = arena(h, 18);
    var axis = RationalAxis.X6_Z1;
    BlockPos b = axis.offset(a, 1, a.getY()), c = axis.offset(a, 2, a.getY());
    h.getLevel().setBlockAndUpdate(a, rational(axis));
    var info = connect(h, a, c, rational(axis), axis.unit(1), false);
    h.assertTrue(access(info).morerailangle$isValid(), "Short-link setup failed");
    h.assertTrue(
        RationalStraightLinks.mask(h.getLevel(), a) == 2
            && RationalStraightLinks.mask(h.getLevel(), b) == 3
            && RationalStraightLinks.mask(h.getLevel(), c) == 1,
        "Wrong one/two-sided spans");
    for (var pos : new BlockPos[] {a, b, c}) {
      var be = RationalTrackBlock.getAnchor(h.getLevel(), pos);
      var loaded =
          (RationalTrackBlockEntity)
              BlockEntity.loadStatic(
                  pos,
                  be.getBlockState(),
                  be.saveWithFullMetadata(h.getLevel().registryAccess()),
                  h.getLevel().registryAccess());
      h.getLevel().setBlockEntity(loaded);
    }
    h.runAfterDelay(
        8,
        () -> {
          h.assertTrue(
              RationalStraightLinks.mask(h.getLevel(), b) == 3, "NBT reload lost paid links");
          h.getLevel().destroyBlock(b, false);
          h.assertTrue(
              RationalTrackGeometry.span(h.getLevel(), a, axis).length() == 1
                  && RationalTrackGeometry.span(h.getLevel(), c, axis).length() == 1,
              "Deleting middle node did not retract both neighbors");
          BlockPos source = a.offset(0, 4, 20);
          h.getLevel().setBlockAndUpdate(source, rational(RationalAxis.X2_Z1));
          var turn =
              access(
                      connect(
                          h,
                          source,
                          source.offset(10, 0, 20),
                          stock(TrackShape.ZO),
                          RationalAxis.X2_Z1.unit(1),
                          false))
                  .morerailangle$getCurve();
          var end = turn.bePositions.getFirst();
          var side = RationalTrackGeometry.span(h.getLevel(), end, RationalAxis.X2_Z1);
          h.assertTrue(side.positive() == .5, "Curve side grew instead of using short port");
          BlockPos peer = RationalAxis.X2_Z1.offset(end, 1, end.getY());
          var savedStart = turn.starts.getFirst();
          var savedHandle = turn.getHandleLength();
          h.assertTrue(
              RationalPlacementPlan.standalone(h.getLevel(), peer, RationalAxis.X2_Z1)
                  .validate(h.getLevel()),
              "Valid straight branch rejected because a turn shares its direction");
          var branch =
              access(
                  connect(
                      h,
                      end,
                      peer,
                      rational(RationalAxis.X2_Z1),
                      RationalAxis.X2_Z1.unit(1),
                      false));
          h.assertTrue(
              branch.morerailangle$isValid() && branch.morerailangle$getCurve() == null,
              "Straight branch was not placed");
          var owner = RationalTrackBlock.getAnchor(h.getLevel(), end);
          var retained = owner.getConnections().get(turn.bePositions.getSecond());
          h.assertTrue(
              retained != null
                  && retained.starts.getFirst().equals(savedStart)
                  && retained.getHandleLength() == savedHandle
                  && owner.straightLinks().containsKey(peer),
              "Straight branch moved or lost the turn");
          // This sub-case is outside the marker's ticking area. Exercise the real propagation
          // synchronously rather than depending on remote chunks receiving scheduled ticks.
          TrackPropagator.onRailAdded(h.getLevel(), end, h.getLevel().getBlockState(end));
          h.runAfterDelay(
              8,
              () -> {
                var graph = graphAt(h, end);
                var lane = TrackLane.of(RationalAxis.X2_Z1);
                var center =
                    LaneLocation.tag(
                        new com.simibubi.create.content.trains.graph.TrackNodeLocation(
                                Vec3.atBottomCenterOf(end))
                            .in(h.getLevel()),
                        lane);
                h.assertTrue(
                    graph != null && graph.locateNode(center) != null, "Branch graph missing");
                var edges = graph.getConnectionsFrom(graph.locateNode(center)).values();
                h.assertTrue(
                    edges.stream().anyMatch(e -> e.isTurn())
                        && edges.stream().anyMatch(e -> !e.isTurn()),
                    "Graph lost straight or turn branch");
                h.succeed();
              });
        });
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "mra20")
  public static void shortBodyAllowsDistantObstacleButNewLinkDoesNot(GameTestHelper h) {
    BlockPos a = arena(h, 19);
    var axis = RationalAxis.X6_Z1;
    var player = h.makeMockPlayer(GameType.SURVIVAL);
    player.setItemInHand(
        InteractionHand.MAIN_HAND, TrackMaterial.ANDESITE.asStack().copyWithCount(20));
    aim(player, axis, 1);
    h.getLevel().setBlockAndUpdate(a.below(), Blocks.STONE.defaultBlockState());
    h.getLevel().setBlockAndUpdate(a.offset(3, 0, 1), Blocks.STONE.defaultBlockState());
    click(player, a.below());
    h.assertTrue(
        RationalTrackBlock.getAnchor(h.getLevel(), a) != null
            && player.getMainHandItem().getCount() == 19,
        "Distant gap obstruction blocked isolated short body");
    BlockPos b = axis.offset(a, 1, a.getY());
    h.getLevel().setBlockAndUpdate(b.below(), Blocks.STONE.defaultBlockState());
    click(player, b.below());
    h.assertTrue(
        h.getLevel().isEmptyBlock(b)
            && player.getMainHandItem().getCount() == 19
            && RationalStraightLinks.mask(h.getLevel(), a) == 0,
        "Blocked automatic extension placed or charged");
    h.getLevel().removeBlock(a.offset(3, 0, 1), false);
    java.util.function.Consumer<net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent>
        cancel =
            e -> {
              if (e.getEntity() == player) e.setCanceled(true);
            };
    net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(cancel);
    try {
      click(player, b.below());
    } finally {
      net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(cancel);
    }
    h.assertTrue(
        h.getLevel().isEmptyBlock(b)
            && player.getMainHandItem().getCount() == 19
            && RationalStraightLinks.mask(h.getLevel(), a) == 0,
        "Canceled placement retained a link or fee");
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "mra21",
      timeoutTicks = 100)
  public static void centeredCurveTravelLocationAndNativeRoundTrips(GameTestHelper h) {
    BlockPos a = arena(h, 20);
    h.getLevel().setBlockAndUpdate(a, rational(RationalAxis.X2_Z1));
    var curve =
        access(
                connect(
                    h,
                    a,
                    a.offset(10, 0, 20),
                    stock(TrackShape.ZO),
                    RationalAxis.X2_Z1.unit(1),
                    false))
            .morerailangle$getCurve();
    h.assertTrue(
        curve != null
            && CenteredCurve.collar(curve, true) == .5
            && CenteredCurve.collar(curve, false) == 0,
        "Mixed curve collar classification failed");
    h.runAfterDelay(
        12,
        () -> {
          var graph = graphAt(h, curve.bePositions.getFirst());
          h.assertTrue(graph != null, "Curve center not in graph");
          var n1 =
              graph.locateNode(
                  LaneLocation.curveEnd(
                      new com.simibubi.create.content.trains.graph.TrackNodeLocation(
                              CenteredCurve.graphEnd(curve, true))
                          .in(h.getLevel()),
                      curve));
          var n2 =
              graph.locateNode(
                  LaneLocation.curveEnd(
                      new com.simibubi.create.content.trains.graph.TrackNodeLocation(
                              CenteredCurve.graphEnd(curve, false))
                          .in(h.getLevel()),
                      curve));
          var edge = graph.getConnectionsFrom(n1).get(n2);
          h.assertTrue(
              edge != null && Math.abs(edge.getLength() - curve.getLength() - .5) < 1e-8,
              "Graph omitted short collar");
          h.assertTrue(
              edge.getPosition(graph, 0).distanceTo(CenteredCurve.graphEnd(curve, true)) < 1e-8
                  && edge.getPosition(graph, .5 / edge.getLength())
                          .distanceTo(curve.starts.getFirst())
                      < 1e-8,
              "Center/port discontinuity");
          var reverse = graph.getConnectionsFrom(n2).get(n1);
          for (int i = 0; i <= 100; i++)
            h.assertTrue(
                edge.getPosition(graph, i / 100.0)
                        .distanceTo(reverse.getPosition(graph, 1 - i / 100.0))
                    < 2e-5,
                "Reverse curve follows a different path");
          var dimensions = new com.simibubi.create.content.trains.graph.DimensionPalette();
          var restored =
              com.simibubi.create.content.trains.graph.TrackEdge.read(
                  n1, n2, edge.write(dimensions), graph, dimensions);
          h.assertTrue(
              Math.abs(restored.getLength() - edge.getLength()) < 1e-8,
              "Native graph NBT changed composite length");
          var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
          try {
            curve.write(buf);
            var received = new BezierConnection(buf);
            h.assertTrue(
                CenteredCurve.active(received)
                    && CenteredCurve.position(received, .4).distanceTo(edge.getPosition(graph, .4))
                        < 1e-7,
                "Native curve network lost composite path");
          } finally {
            buf.release();
          }
          for (var direction : Direction.AxisDirection.values()) {
            var location =
                com.simibubi.create.content.trains.graph.TrackGraphHelper.getBezierGraphLocationAt(
                    h.getLevel(),
                    curve.bePositions.getFirst(),
                    direction,
                    new BezierTrackPointLocation(curve.bePositions.getSecond(), 2));
            double expected = 1.5 + .5;
            if (direction == Direction.AxisDirection.POSITIVE)
              expected = edge.getLength() - expected;
            h.assertTrue(
                location != null && Math.abs(location.position - expected) < 1e-7,
                "Curve target/signal offset excludes collar");
          }
          // Use Create's actual travelling point, including both edge transitions and reverse
          // travel.
          var incoming =
              graph.getConnectionsFrom(n1).entrySet().stream()
                  .filter(e -> !e.getValue().isTurn())
                  .findFirst()
                  .orElseThrow();
          var prior = graph.getConnectionsFrom(incoming.getKey()).get(n1);
          var point =
              new com.simibubi.create.content.trains.entity.TravellingPoint(
                  incoming.getKey(), n1, prior, prior.getLength() - .2, false);
          var initial = point.getPosition(graph);
          double distance = edge.getLength() + .4;
          int steps = (int) Math.ceil(distance / .05);
          double step = distance / steps;
          for (int i = 0; i < steps; i++) {
            var before = point.getPosition(graph);
            h.assertTrue(
                Math.abs(point.travel(graph, step, point.random()) - step) < 1e-5 && !point.blocked,
                "Forward train traversal blocked");
            double move = point.getPosition(graph).distanceTo(before);
            h.assertTrue(
                move < step * 1.03 && move > step * .97,
                "Train jumped or stalled at collar: " + move + "/" + step);
          }
          var pointRestored =
              com.simibubi.create.content.trains.entity.TravellingPoint.read(
                  point.write(dimensions), graph, dimensions);
          h.assertTrue(
              pointRestored.getPosition(graph).distanceTo(point.getPosition(graph)) < 1e-6,
              "Train save/reload moved position");
          for (int i = 0; i < steps; i++)
            h.assertTrue(
                Math.abs(point.travel(graph, -step, point.random()) + step) < 1e-5
                    && !point.blocked,
                "Reverse train traversal blocked");
          h.assertTrue(
              point.getPosition(graph).distanceTo(initial) < 2e-3,
              "Forward/backward traversal did not return to initial position");
          h.succeed();
        });
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "mra22")
  public static void bothCurveCollarsAreContinuousAndIntersectable(GameTestHelper h) {
    BlockPos a = arena(h, 21);
    var axis = RationalAxis.X2_Z1;
    h.getLevel().setBlockAndUpdate(a, rational(axis));
    var curve =
        access(connect(h, a, a.offset(20, 0, 20), rational(RationalAxis.X1_Z2), axis.unit(1), true))
            .morerailangle$getCurve();
    h.assertTrue(
        curve != null
            && CenteredCurve.collar(curve, true) == .5
            && CenteredCurve.collar(curve, false) == .5,
        "Two rational ends lost collars");
    double len = CenteredCurve.length(curve);
    h.assertTrue(
        CenteredCurve.position(curve, .5 / len).distanceTo(curve.starts.getFirst()) < 1e-8
            && CenteredCurve.position(curve, (len - .5) / len).distanceTo(curve.starts.getSecond())
                < 1e-8,
        "Collars do not meet raw Bezier");
    var first =
        new com.simibubi.create.content.trains.graph.TrackNode(
            new com.simibubi.create.content.trains.graph.TrackNodeLocation(
                    CenteredCurve.graphEnd(curve, true))
                .in(h.getLevel()),
            1,
            new Vec3(0, 1, 0));
    var last =
        new com.simibubi.create.content.trains.graph.TrackNode(
            new com.simibubi.create.content.trains.graph.TrackNodeLocation(
                    CenteredCurve.graphEnd(curve, false))
                .in(h.getLevel()),
            2,
            new Vec3(0, 1, 0));
    var edge =
        new com.simibubi.create.content.trains.graph.TrackEdge(
            first, last, curve, TrackMaterial.ANDESITE);
    // A half-grid diagonal crosses INSIDE the first collar (distance sqrt(.2^2+.1^2)).
    Vec3 center = first.getLocation().getLocation();
    var x =
        new com.simibubi.create.content.trains.graph.TrackNode(
            new com.simibubi.create.content.trains.graph.TrackNodeLocation(center.add(0, 0, .5))
                .in(h.getLevel()),
            3,
            new Vec3(0, 1, 0));
    var y =
        new com.simibubi.create.content.trains.graph.TrackNode(
            new com.simibubi.create.content.trains.graph.TrackNodeLocation(center.add(.5, 0, -.5))
                .in(h.getLevel()),
            4,
            new Vec3(0, 1, 0));
    var crossing =
        new com.simibubi.create.content.trains.graph.TrackEdge(x, y, null, TrackMaterial.ANDESITE);
    var hits = edge.getIntersection(first, last, crossing, x, y);
    h.assertTrue(!hits.isEmpty(), "Composite path missing crossing");
    for (double[] hit : hits)
      h.assertTrue(
          edge.getPosition(null, hit[0] / len)
                  .distanceTo(crossing.getPosition(null, hit[1] / crossing.getLength()))
              < .02,
          "Intersection offset is not composite distance");
    h.succeed();
  }

  private static com.simibubi.create.content.trains.graph.TrackGraph graphAt(
      GameTestHelper h, BlockPos pos) {
    return com.simibubi.create.Create.RAILWAYS
        .sided(h.getLevel())
        .getGraph(
            h.getLevel(),
            LaneLocation.tag(
                new com.simibubi.create.content.trains.graph.TrackNodeLocation(
                        Vec3.atBottomCenterOf(pos))
                    .in(h.getLevel()),
                TrackLane.of(h.getLevel().getBlockState(pos).getValue(RationalTrackBlock.AXIS))));
  }

  private static BlockPos arena(GameTestHelper h, int index) {
    // Dedicated air layers, far above the small marker templates. No path can touch another test.
    return h.absolutePos(new BlockPos(8, 24 + index * 12, 8));
  }

  private static BlockState rational(RationalAxis axis) {
    return MRAContent.RATIONAL_TRACK_ANCHOR
        .get()
        .defaultBlockState()
        .setValue(RationalTrackBlock.AXIS, axis);
  }

  private static BlockState stock(TrackShape shape) {
    return AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, shape);
  }

  private static PlacementInfoAccessor access(TrackPlacement.PlacementInfo info) {
    return (PlacementInfoAccessor) (Object) info;
  }

  private static void aim(Player player, RationalAxis axis, int sign) {
    player.setYRot((float) -Math.toDegrees(Math.atan2(axis.dx() * sign, axis.dz() * sign)));
    player.setXRot(0);
  }

  private static void click(Player player, BlockPos pos) {
    player
        .getMainHandItem()
        .useOn(
            new UseOnContext(
                player,
                InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
  }

  private static TrackPlacement.PlacementInfo connect(
      GameTestHelper h,
      BlockPos start,
      BlockPos target,
      BlockState state,
      Vec3 axis,
      boolean smooth) {
    ItemStack stack = TrackMaterial.ANDESITE.asStack();
    h.assertTrue(TrackBlockItem.select(h.getLevel(), start, axis, stack), "Cannot select " + start);
    return TrackPlacement.tryConnect(
        h.getLevel(), h.makeMockPlayer(GameType.CREATIVE), target, state, stack, false, smooth);
  }

  private static void chain(GameTestHelper h, BlockPos start, RationalAxis axis, int k) {
    for (int i = 0; i <= Math.abs(k); i++) {
      BlockPos pos = axis.offset(start, i * Integer.signum(k), start.getY());
      var be = RationalTrackBlock.getAnchor(h.getLevel(), pos);
      h.assertTrue(be != null, "Missing physical node " + i + " at " + pos);
      h.assertTrue(be.getConnections().isEmpty(), "Straight node has a phantom curve at " + pos);
      h.assertTrue(be.getBlockState().getValue(RationalTrackBlock.AXIS) == axis, "Wrong axis");
    }
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "mra01",
      timeoutTicks = 100)
  public static void standaloneItemPersistsReloadsAndExtends(GameTestHelper h) {
    BlockPos start = arena(h, 0);
    Player player = h.makeMockPlayer(GameType.SURVIVAL);
    ItemStack stack = TrackMaterial.ANDESITE.asStack();
    stack.setCount(8);
    player.setItemInHand(InteractionHand.MAIN_HAND, stack);
    aim(player, RationalAxis.X2_Z1, 1);
    h.getLevel().setBlockAndUpdate(start.below(), Blocks.STONE.defaultBlockState());
    click(player, start.below());
    h.assertTrue(
        RationalTrackBlock.getAnchor(h.getLevel(), start) != null,
        "Normal item did not independently place a rational node");
    h.assertTrue(stack.getCount() == 7, "Standalone short node must cost one track");
    h.assertTrue(
        !stack.has(AllDataComponents.TRACK_CONNECTING_FROM),
        "Standalone placement auto-selected a start");
    h.runAfterDelay(
        8,
        () -> {
          var entity = RationalTrackBlock.getAnchor(h.getLevel(), start);
          h.assertTrue(entity != null, "Isolated node disappeared after ticking");
          var saved = entity.saveWithFullMetadata(h.getLevel().registryAccess());
          var restored =
              BlockEntity.loadStatic(
                  start, entity.getBlockState(), saved, h.getLevel().registryAccess());
          h.getLevel().setBlockEntity(restored);
          click(player, start);
          h.assertTrue(
              stack.has(AllDataComponents.TRACK_CONNECTING_FROM), "Cannot select reloaded node");
          // Deliberately face opposite to extension: the target, not viewing sign, must determine
          // direction.
          aim(player, RationalAxis.X2_Z1, -1);
          BlockPos target = start.offset(2, 0, 1);
          click(player, target);
          chain(h, start, RationalAxis.X2_Z1, 1);
          h.assertTrue(
              player.getMainHandItem().getCount() == 5,
              "One-unit extension must cost one node plus one link; actual="
                  + player.getMainHandItem().getCount());
          h.runAfterDelay(
              8,
              () -> {
                chain(h, start, RationalAxis.X2_Z1, 1);
                h.succeed();
              });
        });
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "mra02")
  public static void allDirectionsAndPrimitiveLengthsHaveNoBezier(GameTestHelper h) {
    int caseIndex = 0;
    for (var axis : RationalAxis.values())
      for (int sign : new int[] {-1, 1})
        for (int length : new int[] {1, 2, 3, 9}) {
          BlockPos start = arena(h, 1).offset((caseIndex % 8) * 130 - 450, (caseIndex / 8) * 3, 0);
          caseIndex++;
          h.getLevel().setBlockAndUpdate(start, rational(axis));
          BlockPos target = axis.offset(start, sign * length, start.getY());
          var info = connect(h, start, target, rational(axis), axis.unit(-sign), false);
          if (length * axis.length()
              > com.simibubi.create.infrastructure.config.AllConfigs.server()
                  .trains
                  .maxTrackPlacementLength
                  .get()) {
            h.assertTrue(
                !access(info).morerailangle$isValid() && h.getLevel().isEmptyBlock(target),
                "Native maximum length was bypassed");
            continue;
          }
          h.assertTrue(
              access(info).morerailangle$isValid(),
              "Invalid "
                  + axis
                  + "/"
                  + sign
                  + "/"
                  + length
                  + ": "
                  + access(info).morerailangle$getMessage());
          h.assertTrue(
              access(info).morerailangle$getCurve() == null, "Pure straight retained a Bezier");
          h.assertTrue(
              info.requiredTracks == length * axis.cost(),
              "Incorrect new node cost: "
                  + axis
                  + " k="
                  + sign * length
                  + " expected="
                  + length * axis.cost()
                  + " actual="
                  + info.requiredTracks
                  + " extents="
                  + access(info).morerailangle$getEnd1Extent()
                  + ","
                  + access(info).morerailangle$getEnd2Extent()
                  + " axes="
                  + access(info).morerailangle$getAxis1()
                  + ","
                  + access(info).morerailangle$getAxis2());
          chain(h, start, axis, sign * length);
        }
    h.succeed();
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "mra03")
  public static void obstructionConflictAndRepeatDoNotCharge(GameTestHelper h) {
    BlockPos start = arena(h, 2), target = start.offset(6, 0, 3), middle = start.offset(2, 0, 1);
    h.getLevel().setBlockAndUpdate(start, rational(RationalAxis.X2_Z1));
    h.getLevel().setBlockAndUpdate(middle, Blocks.STONE.defaultBlockState());
    var info =
        connect(h, start, target, rational(RationalAxis.X2_Z1), RationalAxis.X2_Z1.unit(1), false);
    h.assertTrue(
        !access(info).morerailangle$isValid() && h.getLevel().isEmptyBlock(target),
        "Obstructed chain was partly placed");
    h.getLevel().setBlockAndUpdate(middle, rational(RationalAxis.X1_Z2));
    info =
        connect(h, start, target, rational(RationalAxis.X2_Z1), RationalAxis.X2_Z1.unit(1), false);
    h.assertTrue(
        access(info).morerailangle$isValid()
            && RationalTrackBlock.getAnchor(h.getLevel(), middle).lanes().size() == 2,
        "Compatible crossing was rejected");
    h.getLevel().removeBlock(middle, false);
    info =
        connect(h, start, target, rational(RationalAxis.X2_Z1), RationalAxis.X2_Z1.unit(1), false);
    h.assertTrue(access(info).morerailangle$isValid(), "Unblocked chain rejected");
    info =
        connect(h, start, target, rational(RationalAxis.X2_Z1), RationalAxis.X2_Z1.unit(1), false);
    h.assertTrue(
        access(info).morerailangle$isValid() && info.requiredTracks == 0,
        "Repeated nodes were charged");
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "mra04",
      timeoutTicks = 100)
  public static void graphWalksPortsAndBreaksOnRemoval(GameTestHelper h) {
    BlockPos start = arena(h, 3);
    h.getLevel().setBlockAndUpdate(start, rational(RationalAxis.X2_Z1));
    var info =
        connect(
            h,
            start,
            start.offset(12, 0, 6),
            rational(RationalAxis.X2_Z1),
            RationalAxis.X2_Z1.unit(1),
            false);
    h.assertTrue(access(info).morerailangle$isValid(), "Graph chain placement failed");
    h.runAfterDelay(
        10,
        () -> {
          var located =
              com.simibubi.create.content.trains.graph.TrackGraphHelper.getGraphLocationAt(
                  h.getLevel(),
                  start.offset(6, 0, 3),
                  Direction.AxisDirection.POSITIVE,
                  RationalAxis.X2_Z1.vector());
          h.assertTrue(
              located != null && located.graph != null,
              "Actual propagated TrackGraph cannot locate middle node");
          var block = (RationalTrackBlock) h.getLevel().getBlockState(start).getBlock();
          var ends =
              block.getConnected(
                  h.getLevel(), start, h.getLevel().getBlockState(start), true, null);
          h.assertTrue(ends.size() == 1, "Short node must expose exactly one center graph node");
          var port = ends.iterator().next();
          var reached = ITrackBlock.walkConnectedTracks(h.getLevel(), port, false);
          h.assertTrue(
              reached.stream()
                  .anyMatch(
                      e ->
                          e.getLocation().distanceTo(Vec3.atBottomCenterOf(start.offset(2, 0, 1)))
                              < 1e-6),
              "Graph cannot discover neighbouring center outside its cell");
          h.getLevel().destroyBlock(start.offset(2, 0, 1), false);
          h.runAfterDelay(
              5,
              () -> {
                var remaining = ITrackBlock.walkConnectedTracks(h.getLevel(), port, false);
                h.assertTrue(remaining.isEmpty(), "Isolated center still traverses destroyed node");
                var left = graphAt(h, start);
                var right =
                    com.simibubi.create.content.trains.graph.TrackGraphHelper.getGraphLocationAt(
                        h.getLevel(),
                        start.offset(6, 0, 3),
                        Direction.AxisDirection.POSITIVE,
                        RationalAxis.X2_Z1.vector());
                h.assertTrue(
                    left != null && right != null && left != right.graph,
                    "Removal did not split actual train graphs");
                h.succeed();
              });
        });
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "mra05")
  public static void curvesMeetPhysicalPortsAndCtrlPreservesRadiusRules(GameTestHelper h) {
    BlockPos start = arena(h, 4), target = start.offset(10, 0, 20);
    h.getLevel().setBlockAndUpdate(start, rational(RationalAxis.X2_Z1));
    var info = connect(h, start, target, stock(TrackShape.ZO), RationalAxis.X2_Z1.unit(1), false);
    var a = access(info);
    h.assertTrue(a.morerailangle$isValid(), "Rational-to-stock: " + a.morerailangle$getMessage());
    h.assertTrue(
        a.morerailangle$getEnd1Extent() > 0, "No straight prefix before minimum-radius curve");
    var curve = a.morerailangle$getCurve();
    BlockPos end = curve.bePositions.getFirst();
    h.assertTrue(
        curve.starts.getFirst().distanceTo(RationalTrackGeometry.port(end, RationalAxis.X2_Z1, 1))
            < 1e-6,
        "Curve does not meet node outer port");
    var be = RationalTrackBlock.getAnchor(h.getLevel(), end);
    h.assertTrue(be.getConnections().size() == 1, "Spurious straight bridges remain");
    BlockPos smoothStart = start.offset(40, 0, 0);
    h.getLevel().setBlockAndUpdate(smoothStart, rational(RationalAxis.X2_Z1));
    var smooth =
        access(
            connect(
                h,
                smoothStart,
                smoothStart.offset(10, 0, 20),
                stock(TrackShape.ZO),
                RationalAxis.X2_Z1.unit(1),
                true));
    h.assertTrue(smooth.morerailangle$isValid(), "Ctrl transition rejected");
    h.assertTrue(
        smooth.morerailangle$getEnd1Extent() < a.morerailangle$getEnd1Extent(),
        "Ctrl did not reduce straight prefix");
    h.assertTrue(
        smooth.morerailangle$getCurve().getRadius() > curve.getRadius(),
        "Ctrl did not increase curve radius");
    h.succeed();
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "mra06")
  public static void stockToRationalThenStraightThenStock(GameTestHelper h) {
    BlockPos start = arena(h, 5), joint = start.offset(8, 0, 24);
    h.getLevel().setBlockAndUpdate(start, stock(TrackShape.ZO));
    var transition =
        connect(h, start, joint, rational(RationalAxis.X1_Z2), new Vec3(0, 0, 1), false);
    h.assertTrue(access(transition).morerailangle$isValid(), "Incoming transition failed");
    // Start at the selected target, regardless of how far Create extended back toward the curve.
    BlockPos next = joint.offset(3, 0, 6);
    var straight =
        connect(h, joint, next, rational(RationalAxis.X1_Z2), RationalAxis.X1_Z2.unit(1), false);
    h.assertTrue(
        access(straight).morerailangle$isValid()
            && access(straight).morerailangle$getCurve() == null,
        "Connected node cannot extend straight");
    var outgoing =
        connect(
            h,
            next,
            next.offset(8, 0, 24),
            stock(TrackShape.ZO),
            RationalAxis.X1_Z2.unit(1),
            false);
    h.assertTrue(
        access(outgoing).morerailangle$isValid(),
        "Outgoing transition failed: " + access(outgoing).morerailangle$getMessage());
    h.runAfterDelay(
        12,
        () -> {
          var before =
              com.simibubi.create.content.trains.graph.TrackGraphHelper.getGraphLocationAt(
                  h.getLevel(), start, Direction.AxisDirection.POSITIVE, new Vec3(0, 0, 1));
          var after =
              com.simibubi.create.content.trains.graph.TrackGraphHelper.getGraphLocationAt(
                  h.getLevel(),
                  next.offset(8, 0, 24),
                  Direction.AxisDirection.POSITIVE,
                  new Vec3(0, 0, 1));
          h.assertTrue(
              before != null && after != null && before.graph == after.graph,
              "Full stock/rational/straight/stock route is not one propagated graph");
          h.succeed();
        });
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "mra07")
  public static void vanillaRemainsVanilla(GameTestHelper h) {
    BlockPos start = arena(h, 6), target = start.offset(0, 0, 12);
    h.getLevel().setBlockAndUpdate(start, stock(TrackShape.ZO));
    var info = connect(h, start, target, stock(TrackShape.ZO), new Vec3(0, 0, 1), false);
    h.assertTrue(
        access(info).morerailangle$isValid() && access(info).morerailangle$getCurve() == null,
        "Vanilla straight changed");
    for (int i = 0; i <= 12; i++)
      h.assertTrue(
          h.getLevel().getBlockState(start.offset(0, 0, i)).is(AllBlocks.TRACK),
          "Vanilla block replaced");
    h.succeed();
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "mra08")
  public static void slopesAnglesAndLengthLimits(GameTestHelper h) {
    BlockPos start = arena(h, 7);
    BlockState[] targets = {
      stock(TrackShape.PD), rational(RationalAxis.X1_Z2), rational(RationalAxis.X2_Z1)
    };
    BlockPos[] offsets = {
      new BlockPos(24, 0, 16), new BlockPos(20, 0, 20), new BlockPos(24, 2, 12)
    };
    for (int i = 0; i < 3; i++) {
      BlockPos s = start.offset(i * 40, 0, 0);
      h.getLevel().setBlockAndUpdate(s, rational(RationalAxis.X2_Z1));
      var a =
          access(
              connect(h, s, s.offset(offsets[i]), targets[i], RationalAxis.X2_Z1.unit(1), false));
      h.assertTrue(
          a.morerailangle$isValid() && a.morerailangle$getCurve() != null,
          "Curve case " + i + ": " + a.morerailangle$getMessage());
    }
    h.getLevel().setBlockAndUpdate(start, rational(RationalAxis.X2_Z1));
    for (BlockPos offset :
        new BlockPos[] {BlockPos.ZERO, new BlockPos(2, 16, 1), new BlockPos(200, 0, 100)}) {
      var a =
          access(
              connect(
                  h,
                  start,
                  start.offset(offset),
                  rational(RationalAxis.X2_Z1),
                  RationalAxis.X2_Z1.unit(1),
                  false));
      h.assertTrue(!a.morerailangle$isValid(), "Invalid length/slope accepted: " + offset);
    }
    h.succeed();
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "mra09")
  public static void insufficientMaterialsAreAtomicAndRoadbedUsesNodes(GameTestHelper h) {
    BlockPos start = arena(h, 8), target = start.offset(6, 0, 3);
    h.getLevel().setBlockAndUpdate(start, rational(RationalAxis.X2_Z1));
    Player player = h.makeMockPlayer(GameType.SURVIVAL);
    ItemStack stack = TrackMaterial.ANDESITE.asStack();
    stack.setCount(2);
    player.setItemInHand(InteractionHand.MAIN_HAND, stack);
    TrackBlockItem.select(h.getLevel(), start, RationalAxis.X2_Z1.unit(1), stack);
    var a =
        access(
            TrackPlacement.tryConnect(
                h.getLevel(), player, target, rational(RationalAxis.X2_Z1), stack, false, false));
    h.assertTrue(
        !a.morerailangle$isValid()
            && player.getMainHandItem().getCount() == 2
            && h.getLevel().isEmptyBlock(start.offset(2, 0, 1)),
        "Insufficient inventory partially placed/charged");
    stack.setCount(16);
    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Blocks.STONE, 64));
    var info =
        TrackPlacement.tryConnect(
            h.getLevel(), player, target, rational(RationalAxis.X2_Z1), stack, false, false);
    h.assertTrue(
        access(info).morerailangle$isValid(),
        "Roadbed placement failed: " + access(info).morerailangle$getMessage());
    h.assertTrue(player.getMainHandItem().getCount() == 10, "Node-only cost changed with paving");
    h.assertTrue(
        info.requiredPavement > 0
            && h.getLevel().getBlockState(start.offset(2, -1, 1)).is(Blocks.STONE),
        "No paved roadbed under physical node");
    h.succeed();
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "mra10")
  public static void nodeMaterialSurvivesReuseAndSerialization(GameTestHelper h) {
    BlockPos start = arena(h, 9);
    var base = TrackMaterial.ANDESITE;
    var material =
        new TrackMaterial(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                MoreRailAngle.MOD_ID, "test_material"),
            "Test material",
            base.trackBlock,
            base.particle,
            base.sleeperIngredient,
            base.railsIngredient,
            base.trackType,
            () -> base::getModelHolder);
    h.getLevel().setBlockAndUpdate(start, rational(RationalAxis.X2_Z1));
    var be = RationalTrackBlock.getAnchor(h.getLevel(), start);
    be.setBaseMaterial(material);
    var info =
        connect(
            h,
            start,
            start.offset(4, 0, 2),
            rational(RationalAxis.X2_Z1),
            RationalAxis.X2_Z1.unit(1),
            false);
    h.assertTrue(
        access(info).morerailangle$isValid() && be.getBaseMaterial() == material,
        "Reused node lost its original material");
    h.assertTrue(
        RationalTrackBlock.getAnchor(h.getLevel(), start.offset(2, 0, 1)).getBaseMaterial() == base,
        "New node did not use held item material");
    var saved = be.saveWithFullMetadata(h.getLevel().registryAccess());
    var restored =
        (RationalTrackBlockEntity)
            BlockEntity.loadStatic(start, be.getBlockState(), saved, h.getLevel().registryAccess());
    h.getLevel().setBlockEntity(restored);
    h.assertTrue(restored.getBaseMaterial() == material, "NBT lost material");
    h.assertTrue(
        ITrackBlock.getMaterialSimple(h.getLevel(), Vec3.atCenterOf(start), base) == material,
        "Graph material query fell back to andesite");
    var ends =
        ((RationalTrackBlock) restored.getBlockState().getBlock())
            .getConnected(h.getLevel(), start, restored.getBlockState(), true, null);
    h.assertTrue(
        ends.size() == 1 && restored.straightLinks().get(start.offset(2, 0, 1)) == base,
        "Center boundary lost saved link material");
    h.succeed();
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "mra11")
  public static void straightGirdersAreRealPavementWithoutBridgeCharges(GameTestHelper h) {
    BlockPos start = arena(h, 10);
    h.getLevel().setBlockAndUpdate(start, rational(RationalAxis.X2_Z1));
    var player = h.makeMockPlayer(GameType.CREATIVE);
    var stack = TrackMaterial.ANDESITE.asStack();
    player.setItemInHand(InteractionHand.OFF_HAND, AllBlocks.METAL_GIRDER.asStack());
    TrackBlockItem.select(h.getLevel(), start, RationalAxis.X2_Z1.unit(1), stack);
    var info =
        TrackPlacement.tryConnect(
            h.getLevel(),
            player,
            start.offset(6, 0, 3),
            rational(RationalAxis.X2_Z1),
            stack,
            true,
            false);
    h.assertTrue(
        access(info).morerailangle$isValid() && info.requiredTracks == 6,
        "Girders changed node cost");
    int placed = 0;
    for (var pos : BlockPos.betweenClosed(start.offset(-3, -1, -3), start.offset(9, -1, 6)))
      if (AllBlocks.METAL_GIRDER.has(h.getLevel().getBlockState(pos))) placed++;
    h.assertTrue(
        placed > 0 && placed == info.requiredPavement,
        "Girder pavement count mismatch: " + placed + "/" + info.requiredPavement);
    chain(h, start, RationalAxis.X2_Z1, 3);
    h.succeed();
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "mra13")
  public static void allPricesIndependentMultiStackAndReturns(GameTestHelper h) {
    int n = 0;
    for (var axis :
        new RationalAxis[] {
          RationalAxis.X2_Z1, RationalAxis.X3_Z1, RationalAxis.X4_Z3, RationalAxis.X6_Z1
        }) {
      BlockPos pos = arena(h, 12).offset(0, n++ * 5, 0), peer = axis.offset(pos, 1, pos.getY());
      var player = h.makeMockPlayer(GameType.SURVIVAL);
      player.setItemInHand(InteractionHand.MAIN_HAND, TrackMaterial.ANDESITE.asStack());
      aim(player, axis, 1);
      h.getLevel().setBlockAndUpdate(peer.below(), Blocks.STONE.defaultBlockState());
      click(player, peer.below());
      h.assertTrue(
          RationalTrackBlock.getAnchor(h.getLevel(), peer) != null
              && TrackInventory.count(player, AllBlocks.TRACK.asItem()) == 0,
          "Isolated short node must cost exactly one");
      h.assertTrue(
          RationalTrackGeometry.span(h.getLevel(), peer, axis).length() == 1,
          "Isolated model is not short");
      player.setItemInHand(InteractionHand.MAIN_HAND, TrackMaterial.ANDESITE.asStack());
      player
          .getInventory()
          .setItem(9, TrackMaterial.ANDESITE.asStack().copyWithCount(axis.cost() - 2));
      h.getLevel().setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
      click(player, pos.below());
      h.assertTrue(
          h.getLevel().isEmptyBlock(pos)
              && TrackInventory.count(player, AllBlocks.TRACK.asItem()) == axis.cost() - 1,
          "One-item-short neighbor placement charged or succeeded");
      player.getInventory().setItem(10, TrackMaterial.ANDESITE.asStack().copyWithCount(2));
      click(player, pos.below());
      h.assertTrue(
          RationalTrackBlock.getAnchor(h.getLevel(), pos) != null,
          "Multi-stack neighbor placement failed for " + axis);
      h.assertTrue(
          TrackInventory.count(player, AllBlocks.TRACK.asItem()) == 1,
          "Incorrect node-plus-link cost for " + axis);
      h.assertTrue(
          RationalStraightLinks.mask(h.getLevel(), pos) == 2
              && RationalStraightLinks.mask(h.getLevel(), peer) == 1,
          "Neighbor link was not symmetric");
      h.getLevel().destroyBlock(pos, true);
      int dropped =
          h
              .getLevel()
              .getEntitiesOfClass(
                  net.minecraft.world.entity.item.ItemEntity.class,
                  new net.minecraft.world.phys.AABB(pos).inflate(2))
              .stream()
              .filter(e -> e.getItem().is(AllBlocks.TRACK.asItem()))
              .mapToInt(e -> e.getItem().getCount())
              .sum();
      h.assertTrue(
          dropped == axis.cost(), "Node plus link return incorrect for " + axis + ": " + dropped);
      h.assertTrue(
          RationalTrackGeometry.span(h.getLevel(), peer, axis).length() == 1,
          "Surviving neighbor did not retract");
    }
    h.succeed();
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "mra14")
  public static void canceledAndMiddleObstructedStandaloneNeverCharge(GameTestHelper h) {
    BlockPos pos = arena(h, 13);
    var player = h.makeMockPlayer(GameType.SURVIVAL);
    player.setItemInHand(
        InteractionHand.MAIN_HAND, TrackMaterial.ANDESITE.asStack().copyWithCount(10));
    aim(player, RationalAxis.X6_Z1, 1);
    h.getLevel().setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
    h.getLevel().setBlockAndUpdate(pos.north(), Blocks.STONE.defaultBlockState());
    click(player, pos.below());
    h.assertTrue(
        h.getLevel().isEmptyBlock(pos) && player.getMainHandItem().getCount() == 10,
        "Long-body obstruction lost items");
    h.getLevel().removeBlock(pos.north(), false);
    java.util.function.Consumer<net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent>
        cancel =
            event -> {
              if (event.getEntity() == player) event.setCanceled(true);
            };
    net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(cancel);
    try {
      click(player, pos.below());
    } finally {
      net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(cancel);
    }
    h.assertTrue(
        h.getLevel().isEmptyBlock(pos) && player.getMainHandItem().getCount() == 10,
        "Canceled NeoForge placement lost items");
    h.succeed();
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "mra15")
  public static void longBodiesRejectMidspanAndAllowEmptyBoundsCorners(GameTestHelper h) {
    BlockPos start = arena(h, 14);
    var axis = RationalAxis.X6_Z1;
    h.getLevel().setBlockAndUpdate(start, rational(axis));
    BlockPos obstruction = start.offset(4, 0, 1), target = axis.offset(start, 3, start.getY());
    h.getLevel().setBlockAndUpdate(obstruction, Blocks.STONE.defaultBlockState());
    var info = connect(h, start, target, rational(axis), axis.unit(1), false);
    h.assertTrue(
        !access(info).morerailangle$isValid() && h.getLevel().isEmptyBlock(target),
        "Midspan solid accepted");
    h.getLevel().removeBlock(obstruction, false);
    info = connect(h, start, target, rational(axis), axis.unit(1), false);
    h.assertTrue(
        access(info).morerailangle$isValid() && info.requiredTracks == 18,
        "Unblocked long chain cost wrong");
    chain(h, start, axis, 3);
    BlockPos diagonal = start.offset(40, 0, 0);
    h.getLevel().setBlockAndUpdate(diagonal.offset(-3, 0, 2), Blocks.STONE.defaultBlockState());
    h.assertTrue(
        RationalTrackGeometry.clearance(h.getLevel(), diagonal, RationalAxis.X4_Z3),
        "Empty corner of bounds treated as solid footprint");
    h.succeed();
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "mra16")
  public static void lockSessionValidationAndStockPlacementDirection(GameTestHelper h) {
    var player = h.makeMockPlayer(GameType.CREATIVE);
    player.getAbilities().instabuild = true;
    player.setItemInHand(InteractionHand.MAIN_HAND, TrackMaterial.ANDESITE.asStack());
    int locked = TrackAngleResolver.indexOf(RationalAxis.X4_Z3.vector());
    h.assertTrue(
        AngleLockState.accept(player, 1, InteractionHand.MAIN_HAND, locked) == locked,
        "Valid lock rejected");
    h.assertTrue(
        AngleLockState.accept(player, 0, InteractionHand.MAIN_HAND, 0) == locked,
        "Stale packet changed lock");
    h.assertTrue(
        AngleLockState.accept(player, 2, InteractionHand.MAIN_HAND, 100) == -1,
        "Illegal candidate accepted");
    h.assertTrue(
        AngleLockState.accept(player, 3, InteractionHand.OFF_HAND, locked) == -1,
        "Invalid effective hand accepted");
    BlockPos pos = arena(h, 15);
    h.getLevel().setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
    AngleLockState.accept(player, 4, InteractionHand.MAIN_HAND, locked);
    aim(player, RationalAxis.X1_Z6, 1);
    click(player, pos.below());
    h.assertTrue(
        h.getLevel().getBlockState(pos).getValue(RationalTrackBlock.AXIS) == RationalAxis.X4_Z3,
        "Lock changed with camera");
    int diagonal = TrackAngleResolver.indexOf(new Vec3(1, 0, 1));
    AngleLockState.accept(player, 5, InteractionHand.MAIN_HAND, diagonal);
    BlockPos stockPos = pos.offset(12, 0, 0);
    h.getLevel().setBlockAndUpdate(stockPos.below(), Blocks.STONE.defaultBlockState());
    click(player, stockPos.below());
    h.assertTrue(
        h.getLevel().getBlockState(stockPos).getBlock() == AllBlocks.TRACK.get()
            && h.getLevel().getBlockState(stockPos).getValue(TrackBlock.SHAPE) == TrackShape.PD,
        "Stock diagonal lock failed: "
            + h.getLevel().getBlockState(stockPos)
            + " / "
            + player.getMainHandItem()
            + " / "
            + AngleLockState.get(player));
    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    h.assertTrue(AngleLockState.get(player).axis() == -1, "Hand change retained lock");
    AngleLockState.clear(player);
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "mra17",
      timeoutTicks = 100)
  public static void everyLongAxisPropagatesAcrossChunksAndSplits(GameTestHelper h) {
    var starts = new java.util.LinkedHashMap<BlockPos, RationalAxis>();
    var forced = new java.util.HashSet<net.minecraft.world.level.ChunkPos>();
    int i = 0;
    for (var axis : RationalAxis.values()) {
      // Keep scheduled graph ticks inside the test server's ticking area; isolate layers.
      BlockPos start = arena(h, 16).offset((i % 4) * 24, (i / 4) * 3, 0);
      i++;
      starts.put(start, axis);
      for (var cell : BlockPos.betweenClosed(start.offset(-24, 0, -24), start.offset(24, 0, 24))) {
        var chunk = new net.minecraft.world.level.ChunkPos(cell);
        if (forced.add(chunk)) h.getLevel().setChunkForced(chunk.x, chunk.z, true);
      }
      h.getLevel().setBlockAndUpdate(start, rational(axis));
      var info =
          connect(
              h, start, axis.offset(start, 3, start.getY()), rational(axis), axis.unit(1), false);
      h.assertTrue(access(info).morerailangle$isValid(), "Long graph setup failed " + axis);
    }
    h.runAfterDelay(
        25,
        () -> {
          starts.forEach(
              (start, axis) -> {
                var left =
                    com.simibubi.create.content.trains.graph.TrackGraphHelper.getGraphLocationAt(
                        h.getLevel(), start, Direction.AxisDirection.POSITIVE, axis.vector());
                var end = axis.offset(start, 3, start.getY());
                var right =
                    com.simibubi.create.content.trains.graph.TrackGraphHelper.getGraphLocationAt(
                        h.getLevel(), end, Direction.AxisDirection.POSITIVE, axis.vector());
                h.assertTrue(
                    left != null && right != null && left.graph == right.graph,
                    "Ports failed graph propagation " + axis + " left=" + left + " right=" + right);
                h.getLevel().destroyBlock(axis.offset(start, 1, start.getY()), false);
              });
          h.runAfterDelay(
              8,
              () -> {
                starts.forEach(
                    (start, axis) -> {
                      var left = graphAt(h, start);
                      var right =
                          com.simibubi.create.content.trains.graph.TrackGraphHelper
                              .getGraphLocationAt(
                                  h.getLevel(),
                                  axis.offset(start, 3, start.getY()),
                                  Direction.AxisDirection.POSITIVE,
                                  axis.vector());
                      h.assertTrue(
                          left != null && right != null && left != right.graph,
                          "Long node deletion did not split graph " + axis);
                    });
                forced.forEach(chunk -> h.getLevel().setChunkForced(chunk.x, chunk.z, false));
                h.succeed();
              });
        });
  }

  @GameTest(templateNamespace = "minecraft", template = "bastion/mobs/empty", batch = "mra18")
  public static void newRatiosReuseNativeTurningAndCtrl(GameTestHelper h) {
    int index = 0;
    for (var axis :
        new RationalAxis[] {RationalAxis.X3_Z1, RationalAxis.X4_Z3, RationalAxis.X6_Z1}) {
      for (var targetState :
          new BlockState[] {
            stock(TrackShape.ZO), stock(TrackShape.PD), rational(RationalAxis.X1_Z3)
          }) {
        var targetAxis =
            ((ITrackBlock) targetState.getBlock())
                .getTrackAxes(h.getLevel(), BlockPos.ZERO, targetState)
                .getFirst();
        TrackPlacement.PlacementInfo normal = null;
        for (boolean smooth : new boolean[] {false, true}) {
          BlockPos start = arena(h, 17).offset(index++ * 80, 0, 0);
          h.getLevel().setBlockAndUpdate(start, rational(axis));
          BlockPos target =
              start.offset(
                  BlockPos.containing(
                      axis.unit(1).scale(12).add(targetAxis.normalize().scale(12))));
          var info = connect(h, start, target, targetState, axis.unit(1), smooth);
          var a = access(info);
          h.assertTrue(
              a.morerailangle$isValid() && a.morerailangle$getCurve() != null,
              "New transition "
                  + axis
                  + " -> "
                  + targetState
                  + " smooth="
                  + smooth
                  + ": "
                  + a.morerailangle$getMessage());
          var c = a.morerailangle$getCurve();
          var node = c.bePositions.getFirst();
          h.assertTrue(
              c.starts.getFirst().distanceTo(RationalTrackGeometry.port(node, axis, 1)) < 1e-6,
              "New-axis curve misses physical port");
          if (smooth) {
            h.assertTrue(
                a.morerailangle$getEnd1Extent() <= access(normal).morerailangle$getEnd1Extent(),
                "Ctrl grew straight prefix");
            h.assertTrue(
                c.getRadius() + 1e-5 >= access(normal).morerailangle$getCurve().getRadius(),
                "Ctrl shrank radius");
          } else normal = info;
        }
      }
    }
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "mra12",
      timeoutTicks = 100)
  public static void removingCurveReturnsMaterialsAndKeepsPhysicalNode(GameTestHelper h) {
    BlockPos start = arena(h, 11);
    h.getLevel().setBlockAndUpdate(start, rational(RationalAxis.X2_Z1));
    var info =
        connect(
            h,
            start,
            start.offset(10, 0, 20),
            stock(TrackShape.ZO),
            RationalAxis.X2_Z1.unit(1),
            false);
    var curve = access(info).morerailangle$getCurve();
    h.assertTrue(curve != null, "Missing removal-test curve");
    BlockPos survivor = curve.bePositions.getFirst(), removed = curve.bePositions.getSecond();
    h.assertTrue(
        RationalTrackBlock.getAnchor(h.getLevel(), survivor).getConnections().containsKey(removed),
        "Missing primary");
    var other = (TrackBlockEntity) h.getLevel().getBlockEntity(removed);
    h.assertTrue(
        other.getConnections().containsKey(survivor)
            && !other.getConnections().get(survivor).isPrimary(),
        "Missing secondary");
    h.runAfterDelay(
        8,
        () -> {
          var searchBox =
              new net.minecraft.world.phys.AABB(
                  Vec3.atLowerCornerOf(start.offset(-4, -4, -4)),
                  Vec3.atLowerCornerOf(start.offset(25, 5, 30)));
          var preExisting =
              h
                  .getLevel()
                  .getEntitiesOfClass(
                      net.minecraft.world.entity.item.ItemEntity.class,
                      searchBox.inflate(0, 160, 0))
                  .stream()
                  .map(net.minecraft.world.entity.Entity::getUUID)
                  .collect(java.util.stream.Collectors.toSet());
          h.getLevel().destroyBlock(removed, true);
          h.runAfterDelay(
              8,
              () -> {
                var be = RationalTrackBlock.getAnchor(h.getLevel(), survivor);
                h.assertTrue(
                    be != null && be.getConnections().isEmpty(),
                    "Removing last curve deleted physical node or left stale connection");
                int items =
                    h
                        .getLevel()
                        .getEntitiesOfClass(
                            net.minecraft.world.entity.item.ItemEntity.class, searchBox)
                        .stream()
                        .filter(
                            e ->
                                !preExisting.contains(e.getUUID())
                                    && e.getItem().is(AllBlocks.TRACK.asItem()))
                        .mapToInt(e -> e.getItem().getCount())
                        .sum();
                h.assertTrue(
                    items == curve.getTrackItemCost() + 1,
                    "Wrong curve/node return: "
                        + items
                        + " expected "
                        + (curve.getTrackItemCost() + 1));
                h.succeed();
              });
        });
  }
}
