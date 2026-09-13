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
import com.damoc.morerailangle.track.*;
import com.simibubi.create.content.trains.track.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("morerailangle")
@PrefixGameTestTemplate(false)
public final class TrackStyleGameTests {
  public static List<TrackMaterial> materials() {
    var result = new ArrayList<TrackMaterial>();
    result.add(TrackMaterial.ANDESITE);
    if (!net.neoforged.fml.ModList.get().isLoaded("railways")) return result;
    for (String id :
        List.of(
            "railways:create_andesite_wide",
            "railways:create_andesite_narrow",
            "railways:monorail",
            "railways:phantom",
            "railways:phantom_wide",
            "railways:phantom_narrow")) {
      var material = TrackMaterial.ALL.get(net.minecraft.resources.ResourceLocation.parse(id));
      if (material == null) throw new IllegalStateException("Missing Railways 0.2.1 fixture " + id);
      result.add(material);
    }
    return result;
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "trackstyle01",
      timeoutTicks = 100)
  public static void realMaterialsPlacementShapeCurveAndReload(GameTestHelper h) {
    var materials = materials();
    if (materials.size() == 1)
      MoreRailAngle.LOGGER.info("TRACK STYLE TEST: Railways absent; only Create fixture exercised");
    var owners = new ArrayList<BlockPos>();
    int index = 0;
    for (var material : materials) {
      BlockPos p = h.absolutePos(new BlockPos(index++ * 40, 240, 180));
      var axis = RationalAxis.X2_Z1;
      var player = h.makeMockPlayer(GameType.SURVIVAL);
      player.setYRot((float) -Math.toDegrees(Math.atan2(axis.dx(), axis.dz())));
      player.setItemInHand(InteractionHand.MAIN_HAND, material.asStack().copyWithCount(32));
      h.getLevel().setBlockAndUpdate(p.below(), Blocks.STONE.defaultBlockState());
      var context =
          new UseOnContext(
              player,
              InteractionHand.MAIN_HAND,
              new BlockHitResult(
                  Vec3.atCenterOf(p.below()).add(0, .5, 0), Direction.UP, p.below(), false));
      player.getMainHandItem().getItem().useOn(context);
      var be = RationalTrackBlock.getAnchor(h.getLevel(), p);
      h.assertTrue(
          be != null && be.getBaseMaterial() == material,
          "Standalone lost material: " + material.id);
      h.assertTrue(player.getMainHandItem().getCount() == 31, "Wrong standalone bill");
      var original =
          material.getBlock().defaultBlockState().setValue(TrackBlock.SHAPE, TrackShape.ZO);
      var actualBogey =
          ((RationalTrackBlock) be.getBlockState().getBlock())
              .getBogeyAnchor(h.getLevel(), p, be.getBlockState());
      var nativeBogey = material.getBlock().getBogeyAnchor(h.getLevel(), p, original);
      h.assertTrue(
          actualBogey.getBlock() == nativeBogey.getBlock(),
          "Bogey selection lost material/type: " + material.id);
      var collision = be.getBlockState().getCollisionShape(h.getLevel(), p);
      h.assertTrue(
          collision.isEmpty() == original.getCollisionShape(h.getLevel(), p).isEmpty(),
          "Collision policy lost: " + material.id);
      h.assertTrue(
          Math.abs(
                  be.getBlockState().getShape(h.getLevel(), p).bounds().maxY
                      - TrackStyle.of(material).height())
              < 1e-8,
          "Wrong style height: " + material.id);
      BlockPos q = axis.offset(p, 2, p.getY());
      h.assertTrue(
          TrackBlockItem.select(h.getLevel(), p, axis.unit(1), player.getMainHandItem()),
          "Cannot select style node");
      var info =
          (PlacementInfoAccessor)
              (Object)
                  TrackPlacement.tryConnect(
                      h.getLevel(),
                      player,
                      q,
                      be.getBlockState(),
                      player.getMainHandItem(),
                      false,
                      false);
      h.assertTrue(
          info.morerailangle$isValid() && info.morerailangle$getCurve() == null,
          "Style straight failed: " + material.id);
      h.assertTrue(
          player.getMainHandItem().getCount() == 27,
          "Two links/two nodes should cost four: " + material.id);
      for (int i = 0; i <= 2; i++) {
        var pos = axis.offset(p, i, p.getY());
        owners.add(pos);
        var node = RationalTrackBlock.getAnchor(h.getLevel(), pos);
        h.assertTrue(
            node.getBaseMaterial() == material
                && node.straightLinks().values().stream().allMatch(m -> m == material),
            "Link material lost");
        var loaded =
            net.minecraft.world.level.block.entity.BlockEntity.loadStatic(
                pos,
                node.getBlockState(),
                node.saveWithFullMetadata(h.getLevel().registryAccess()),
                h.getLevel().registryAccess());
        h.getLevel().setBlockEntity(loaded);
      }
      var stack = material.asStack();
      h.assertTrue(
          TrackBlockItem.select(h.getLevel(), q, axis.unit(1), stack), "Cannot select style curve");
      var end = q.offset(10, 0, 20);
      var turn =
          (PlacementInfoAccessor)
              (Object)
                  TrackPlacement.tryConnect(
                      h.getLevel(),
                      h.makeMockPlayer(GameType.CREATIVE),
                      end,
                      original,
                      stack,
                      false,
                      true);
      h.assertTrue(
          turn.morerailangle$isValid() && turn.morerailangle$getCurve() != null,
          "Style turn failed: " + material.id + " " + turn.morerailangle$getMessage());
      h.assertTrue(
          turn.morerailangle$getCurve().getMaterial() == material, "Curve gauge material changed");
      // These isolated arenas extend beyond the tiny structure's ticking chunk range.
      // Seed the same propagation entry used by a track tick after restoring its BE.
      var middle = axis.offset(p, 1, p.getY());
      TrackPropagator.onRailAdded(h.getLevel(), middle, h.getLevel().getBlockState(middle));
      MoreRailAngle.LOGGER.info(
          "TRACK STYLE TEST {} profile={} collisionEmpty={}",
          material.id,
          TrackStyle.of(material),
          collision.isEmpty());
    }
    h.runAfterDelay(
        12,
        () -> {
          for (var pos : owners)
            h.assertTrue(
                RationalTrackBlock.getAnchor(h.getLevel(), pos) != null, "Style node disappeared");
          for (int i = 0; i < materials.size(); i++) {
            var pos = owners.get(i * 3);
            var address =
                LaneLocation.tag(
                    new com.simibubi.create.content.trains.graph.TrackNodeLocation(
                            Vec3.atBottomCenterOf(pos))
                        .in(h.getLevel()),
                    TrackLane.of(RationalAxis.X2_Z1));
            var graph = com.simibubi.create.Create.RAILWAYS.getGraph(h.getLevel(), address);
            h.assertTrue(
                graph != null,
                "Material line missing from real graph: " + materials.get(i).id + " " + address);
            var material = materials.get(i);
            boolean turnFound = false;
            for (var location : graph.getNodes()) {
              var node = graph.locateNode(location);
              for (var entry : graph.getConnectionsFrom(node).entrySet()) {
                var edge = entry.getValue();
                turnFound |= edge.isTurn();
                h.assertTrue(
                    edge.getTrackMaterial() == material,
                    "Graph fell back to standard material: " + material.id);
                var point =
                    new com.simibubi.create.content.trains.entity.TravellingPoint(
                        node, entry.getKey(), edge, edge.getLength() * .1, false);
                double distance = edge.getLength() * .8;
                h.assertTrue(
                    Math.abs(point.travel(graph, distance, point.random()) - distance) < 1e-5
                        && !point.blocked,
                    "Native travelling point blocked on style edge: " + material.id);
              }
            }
            h.assertTrue(turnFound, "Material line lost its curved graph edge");
          }
          h.succeed();
        });
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "trackstyle02",
      timeoutTicks = 100)
  public static void allAxisMaterialShapesAndWidthAwareObstruction(GameTestHelper h) {
    var level = h.getLevel();
    int index = 0;
    for (var material : materials())
      for (var axis : RationalAxis.values()) {
        var pos = h.absolutePos(new BlockPos(index++ * 12, 240, 260));
        h.assertTrue(
            TrackOverlay.add(level, pos, List.of(TrackLane.of(axis)), material),
            "Could not place shape fixture");
        var state = level.getBlockState(pos);
        var before =
            RationalTrackBlock.placementCollisionShape(
                level,
                pos,
                axis,
                material,
                net.minecraft.world.phys.shapes.CollisionContext.empty());
        var after = state.getCollisionShape(level, pos);
        h.assertTrue(
            !net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(
                before, after, net.minecraft.world.phys.shapes.BooleanOp.NOT_SAME),
            "Placement/entity collision changed after BE creation: " + material.id + " " + axis);
        for (int sign : new int[] {-1, 1}) {
          var peer = axis.offset(pos, sign, pos.getY());
          TrackOverlay.add(level, peer, List.of(TrackLane.of(axis)), material);
          RationalStraightLinks.connect(level, pos, peer, material);
        }
        var ranges = TrackBody.outlineRanges(level, pos, TrackLane.of(axis));
        h.assertTrue(
            ranges.size() == 1
                && Math.abs(ranges.getFirst().end() - axis.length() / 2) < 1e-8
                && Math.abs(ranges.getFirst().start() + axis.length() / 2) < 1e-8,
            "Split or truncated material outline");
        h.assertTrue(
            ranges.getFirst().material() == material, "Outline used first/default material");
      }
    if (net.neoforged.fml.ModList.get().isLoaded("railways")) {
      var pos = h.absolutePos(new BlockPos(0, 240, 320));
      level.setBlockAndUpdate(pos.offset(0, 0, 2), Blocks.STONE.defaultBlockState());
      var wide =
          TrackMaterial.ALL.get(
              net.minecraft.resources.ResourceLocation.parse("railways:create_andesite_wide"));
      var narrow =
          TrackMaterial.ALL.get(
              net.minecraft.resources.ResourceLocation.parse("railways:create_andesite_narrow"));
      h.assertTrue(
          RationalPlacementPlan.standalone(level, pos, RationalAxis.X6_Z1, narrow).validate(level),
          "Outside narrow rail falsely obstructed");
      h.assertTrue(
          !RationalPlacementPlan.standalone(level, pos, RationalAxis.X6_Z1, wide).validate(level),
          "Wide rail ignored occupied outer width");
    }
    h.succeed();
  }
}
