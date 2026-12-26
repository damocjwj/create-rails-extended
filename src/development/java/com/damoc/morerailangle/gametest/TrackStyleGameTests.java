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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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

  private record SpatialFixture(
      TrackMaterial material,
      boolean synthetic,
      double expectedHeight,
      boolean wide,
      boolean narrow,
      boolean monorail) {}

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "trackstyle03",
      timeoutTicks = 100)
  public static void spatialStylesGaugesMonorailPhantomAndSmoothing(GameTestHelper h) {
    var level = h.getLevel();
    boolean hasRailways = net.neoforged.fml.ModList.get().isLoaded("railways");
    var fixtures = new ArrayList<SpatialFixture>();
    var syntheticMaterials = new ArrayList<TrackMaterial>();
    var placedPositions = new ArrayList<BlockPos>();
    try {
      if (hasRailways) {
        for (TrackMaterial mat : materials()) {
          TrackStyle style = TrackStyle.of(mat);
          fixtures.add(
              new SpatialFixture(
                  mat,
                  false,
                  style.height(),
                  style.railOffset() > TrackStyle.STANDARD_RAIL_OFFSET + 0.1,
                  style.railOffset() < TrackStyle.STANDARD_RAIL_OFFSET - 0.1,
                  style.monorail()));
        }
      } else {
        fixtures.add(new SpatialFixture(TrackMaterial.ANDESITE, false, 0.25, false, false, false));
        TrackMaterial wideSyn =
            syntheticMaterial("railways:fixture_wide", "railways:wide_gauge", syntheticMaterials);
        TrackMaterial narrowSyn =
            syntheticMaterial(
                "railways:fixture_narrow", "railways:narrow_gauge", syntheticMaterials);
        TrackMaterial monoSyn =
            syntheticMaterial("railways:fixture_monorail", "railways:monorail", syntheticMaterials);
        TrackMaterial phantomSyn =
            syntheticMaterial("railways:phantom", "railways:universal", syntheticMaterials);
        fixtures.add(new SpatialFixture(wideSyn, true, 0.25, true, false, false));
        fixtures.add(new SpatialFixture(narrowSyn, true, 0.25, false, true, false));
        fixtures.add(new SpatialFixture(monoSyn, true, 1.0, false, false, true));
        fixtures.add(new SpatialFixture(phantomSyn, true, 0.25, false, false, false));
      }

      TrackMaterial wideMat =
          fixtures.stream().filter(SpatialFixture::wide).findFirst().orElseThrow().material();
      TrackMaterial narrowMat =
          fixtures.stream().filter(SpatialFixture::narrow).findFirst().orElseThrow().material();
      TrackMaterial monoMat =
          fixtures.stream().filter(SpatialFixture::monorail).findFirst().orElseThrow().material();
      var anchorBlock = com.damoc.morerailangle.registry.MRAContent.SPATIAL_TRACK_ANCHOR.get();

      // 1. Wall (EAST) & ceiling (DOWN) stock + rational lanes: NBT BaseMaterial sync, rotated
      // shape reach along normal, bogey delegation, and mixed-gauge crossing.
      BlockPos base1 = h.absolutePos(new BlockPos(0, 200, 120));
      int col = 0;
      for (SpatialFixture fx : fixtures) {
        TrackMaterial mat = fx.material();
        for (Direction face : List.of(Direction.EAST, Direction.DOWN)) {
          BlockPos stockPos = base1.offset(col * 8, 0, face == Direction.EAST ? 0 : 4);
          BlockPos ratPos = stockPos.offset(0, 4, 0);
          placedPositions.add(stockPos);
          placedPositions.add(ratPos);

          BlockState stockState =
              anchorBlock
                  .defaultBlockState()
                  .setValue(com.damoc.morerailangle.track.spatial.SpatialTrackBlock.NORMAL, face)
                  .setValue(TrackBlock.SHAPE, TrackShape.XO)
                  .setValue(
                      com.damoc.morerailangle.track.spatial.SpatialTrackBlock.RATIONAL_LANE, 0)
                  .setValue(TrackBlock.HAS_BE, true);
          level.setBlock(stockPos, stockState, 3);
          var stockBe =
              com.damoc.morerailangle.track.spatial.SpatialTrackBlock.getAnchor(level, stockPos);
          h.assertTrue(stockBe != null, "Missing wall/ceiling stock spatial BE");
          stockBe.replaceLanes(Map.of(TrackLane.from(TrackShape.XO.getAxes().getFirst()), mat));
          var savedStock = stockBe.saveWithFullMetadata(level.registryAccess());
          h.assertTrue(
              savedStock.getString("BaseMaterial").equals(mat.id.toString()),
              "BaseMaterial NBT not synced after replaceLanes: " + savedStock);
          var reloadedStock =
              (com.damoc.morerailangle.track.spatial.SpatialTrackBlockEntity)
                  net.minecraft.world.level.block.entity.BlockEntity.loadStatic(
                      stockPos, stockState, savedStock, level.registryAccess());
          level.setBlockEntity(reloadedStock);
          h.assertTrue(
              reloadedStock.getBaseMaterial() == mat,
              "Reloaded spatial stock lost material: " + mat.id);

          BlockState bogey =
              anchorBlock.getBogeyAnchor(level, stockPos, reloadedStock.getBlockState());
          BlockState expectedBogey =
              mat.getBlock()
                  .getBogeyAnchor(
                      level,
                      stockPos,
                      mat.getBlock().defaultBlockState().setValue(TrackBlock.SHAPE, TrackShape.XO));
          h.assertTrue(
              bogey.getBlock() == expectedBogey.getBlock(),
              "Spatial bogey anchor mismatch for " + mat.id);

          BlockState ratState =
              anchorBlock
                  .defaultBlockState()
                  .setValue(com.damoc.morerailangle.track.spatial.SpatialTrackBlock.NORMAL, face)
                  .setValue(TrackBlock.SHAPE, TrackShape.XO)
                  .setValue(
                      com.damoc.morerailangle.track.spatial.SpatialTrackBlock.RATIONAL_LANE,
                      RationalAxis.X2_Z1.ordinal() + 1)
                  .setValue(TrackBlock.HAS_BE, true);
          level.setBlock(ratPos, ratState, 3);
          var ratBe =
              com.damoc.morerailangle.track.spatial.SpatialTrackBlock.getAnchor(level, ratPos);
          h.assertTrue(ratBe != null, "Missing wall/ceiling rational spatial BE");
          ratBe.replaceLanes(Map.of(TrackLane.of(RationalAxis.X2_Z1), mat));
          var savedRat = ratBe.saveWithFullMetadata(level.registryAccess());
          h.assertTrue(
              savedRat.getString("BaseMaterial").equals(mat.id.toString()),
              "Rational BaseMaterial NBT not synced: " + savedRat);
          var ratBounds = ratState.getShape(level, ratPos).bounds();
          double reach = face == Direction.EAST ? ratBounds.maxX : 1.0 - ratBounds.minY;
          h.assertTrue(
              Math.abs(reach - fx.expectedHeight()) < 1e-6,
              "Unexpected rotated rational shape reach for "
                  + mat.id
                  + " on "
                  + face
                  + ": got="
                  + reach
                  + " expected="
                  + fx.expectedHeight());
        }
        col++;
      }

      // Mixed-gauge crossing: wide XO + narrow ZO on EAST wall.
      BlockPos crossPos = base1.offset(0, 10, 0);
      placedPositions.add(crossPos);
      BlockState crossState =
          anchorBlock
              .defaultBlockState()
              .setValue(
                  com.damoc.morerailangle.track.spatial.SpatialTrackBlock.NORMAL, Direction.EAST)
              .setValue(TrackBlock.SHAPE, TrackShape.CR_O)
              .setValue(com.damoc.morerailangle.track.spatial.SpatialTrackBlock.RATIONAL_LANE, 0)
              .setValue(TrackBlock.HAS_BE, true);
      level.setBlock(crossPos, crossState, 3);
      var crossBe =
          com.damoc.morerailangle.track.spatial.SpatialTrackBlock.getAnchor(level, crossPos);
      TrackLane laneXO = TrackLane.from(TrackShape.XO.getAxes().getFirst());
      TrackLane laneZO = TrackLane.from(TrackShape.ZO.getAxes().getFirst());
      var crossLanes = new LinkedHashMap<TrackLane, TrackMaterial>();
      crossLanes.put(laneXO, wideMat);
      crossLanes.put(laneZO, narrowMat);
      crossBe.replaceLanes(crossLanes);
      var reloadedCross =
          (com.damoc.morerailangle.track.spatial.SpatialTrackBlockEntity)
              net.minecraft.world.level.block.entity.BlockEntity.loadStatic(
                  crossPos,
                  crossState,
                  crossBe.saveWithFullMetadata(level.registryAccess()),
                  level.registryAccess());
      level.setBlockEntity(reloadedCross);
      h.assertTrue(
          reloadedCross.material(laneXO) == wideMat && reloadedCross.material(laneZO) == narrowMat,
          "Mixed-gauge spatial crossing lost per-lane materials");
      h.assertTrue(
          !crossState.getShape(level, crossPos).isEmpty(),
          "Mixed-gauge spatial crossing produced empty shape");

      // 2. Width- and height-aware 3D clearance on wall EAST SpatialTrackBlock.
      BlockPos clearPos = base1.offset(48, 0, 0);
      placedPositions.add(clearPos);
      placedPositions.add(clearPos.offset(0, 2, 0));
      placedPositions.add(clearPos.offset(1, 0, 0));
      level.setBlockAndUpdate(clearPos.offset(0, 2, 0), Blocks.STONE.defaultBlockState());
      h.assertTrue(
          com.damoc.morerailangle.track.spatial.SpatialPlane.clearance(
              level,
              clearPos,
              Direction.EAST,
              RationalAxis.X6_Z1,
              RationalTrackGeometry.CORE_SPAN,
              TrackStyle.of(narrowMat)),
          "Wall narrow rail falsely obstructed by side block");
      h.assertTrue(
          !com.damoc.morerailangle.track.spatial.SpatialPlane.clearance(
              level,
              clearPos,
              Direction.EAST,
              RationalAxis.X6_Z1,
              RationalTrackGeometry.CORE_SPAN,
              TrackStyle.of(wideMat)),
          "Wall wide rail ignored occupied outer width");
      BlockPos heightClearPos = base1.offset(60, 0, 0);
      placedPositions.add(heightClearPos.offset(0, 0, 0));
      placedPositions.add(heightClearPos.offset(1, 0, 0));
      // For EAST wall: eY = +X, faceCenter is at (x, y+0.5, z+0.5). Block at (x+1, y, z)
      // has local Y in [0.0, 1.0]; place a slab on the far face? Use top half slab or full block at
      // local Y=0.5..1.5 via a trapdoor/slab? A full block at (x+1,y,z) covers 0..1; use top slab
      // shifted? Actually East faceCenter is x+0.0 (west side of clearPos). A block at x+0 is
      // clearPos itself; block at x+1 has world X in [x+1, x+2] which is local Y in [1,2].
      // Wait: for EAST wall, eY = (1,0,0), faceCenter = center - 0.5*(1,0,0) = (x+0.0, y+0.5,
      // z+0.5).
      // Use a bottom-side vertical offset: ceiling DOWN has faceCenter at (x+0.5, y+1.0, z+0.5)
      // and eY = (0,-1,0). A bottom slab at clearPos itself is Y in [0, 0.5] -> local Y in [0.5,
      // 1.0]!
      BlockPos ceilClear = base1.offset(64, 10, 0);
      BlockPos slabPos = ceilClear.offset(1, 0, 0);
      placedPositions.add(slabPos);
      level.setBlockAndUpdate(
          slabPos,
          Blocks.STONE_SLAB
              .defaultBlockState()
              .setValue(
                  net.minecraft.world.level.block.SlabBlock.TYPE,
                  net.minecraft.world.level.block.state.properties.SlabType.BOTTOM));
      h.assertTrue(
          com.damoc.morerailangle.track.spatial.SpatialPlane.clearance(
              level,
              ceilClear,
              Direction.DOWN,
              RationalAxis.X6_Z1,
              RationalTrackGeometry.CORE_SPAN,
              TrackStyle.STANDARD),
          "Ceiling standard rail falsely obstructed by 0.5..1.0 slab");
      h.assertTrue(
          !com.damoc.morerailangle.track.spatial.SpatialPlane.clearance(
              level,
              ceilClear,
              Direction.DOWN,
              RationalAxis.X6_Z1,
              RationalTrackGeometry.CORE_SPAN,
              TrackStyle.of(monoMat)),
          "Ceiling monorail ignored 0.5..1.0 slab inside 1.0-tall beam");

      // 3. Gauge-aware 3D spatial curve placement and monorail girder suppression.
      var creative = h.makeMockPlayer(GameType.CREATIVE);
      BlockPos curveBase = h.absolutePos(new BlockPos(0, 200, 180));
      // Tight curve: floor (0,0,0) -> WEST wall (4,4,0), end1=(0.5,0,0.5), end2=(5,4,0.5),
      // dx=4.5, dy=4.0, radius ~ 4.0..4.5 (narrow ok, standard/monorail/wide too_sharp).
      var tightRes =
          trySpatialCurve(level, creative, curveBase, 4, 4, narrowMat, false, placedPositions);
      h.assertTrue(
          tightRes.morerailangle$isValid() && tightRes.morerailangle$getCurve() != null,
          "Narrow gauge should accept tight 3D curve: " + tightRes.morerailangle$getMessage());
      var tightStd =
          trySpatialCurve(
              level, creative, curveBase, 4, 4, TrackMaterial.ANDESITE, false, placedPositions);
      h.assertTrue(
          !tightStd.morerailangle$isValid()
              && "track.too_sharp".equals(tightStd.morerailangle$getMessage()),
          "Standard gauge must reject tight 3D curve: " + tightStd.morerailangle$getMessage());
      var tightWide =
          trySpatialCurve(level, creative, curveBase, 4, 4, wideMat, false, placedPositions);
      h.assertTrue(
          !tightWide.morerailangle$isValid()
              && "track.too_sharp".equals(tightWide.morerailangle$getMessage()),
          "Wide gauge must reject tight 3D curve: " + tightWide.morerailangle$getMessage());

      // Medium curve: floor (0,0,10) -> WEST wall (6,6,10), dx=6.5, dy=6.0, radius ~ 6.0..6.4
      // (standard & monorail ok, wide too_sharp).
      BlockPos medBase = curveBase.offset(0, 0, 10);
      var medStd =
          trySpatialCurve(
              level, creative, medBase, 6, 6, TrackMaterial.ANDESITE, false, placedPositions);
      h.assertTrue(
          medStd.morerailangle$isValid() && medStd.morerailangle$getCurve() != null,
          "Standard gauge should accept medium 3D curve: " + medStd.morerailangle$getMessage());
      var medMono = trySpatialCurve(level, creative, medBase, 6, 6, monoMat, true, placedPositions);
      h.assertTrue(
          medMono.morerailangle$isValid() && medMono.morerailangle$getCurve() != null,
          "Monorail should accept medium 3D curve: " + medMono.morerailangle$getMessage());
      h.assertTrue(
          !medMono.morerailangle$getCurve().hasGirder
              && ((TrackPlacement.PlacementInfo) (Object) medMono).requiredPavement == 0,
          "Monorail spatial curve must suppress girders");
      var medWide = trySpatialCurve(level, creative, medBase, 6, 6, wideMat, true, placedPositions);
      h.assertTrue(
          !medWide.morerailangle$isValid()
              && "track.too_sharp".equals(medWide.morerailangle$getMessage()),
          "Wide gauge must reject medium 3D curve: " + medWide.morerailangle$getMessage());

      // Wide curve: floor (0,0,20) -> WEST wall (9,9,20), wide_gauge with girder=true succeeds!
      BlockPos wideBase = curveBase.offset(0, 0, 20);
      var wideOk = trySpatialCurve(level, creative, wideBase, 9, 9, wideMat, true, placedPositions);
      h.assertTrue(
          wideOk.morerailangle$isValid()
              && wideOk.morerailangle$getCurve() != null
              && wideOk.morerailangle$getCurve().hasGirder,
          "Wide gauge should accept wide 3D curve with girders: "
              + wideOk.morerailangle$getMessage());

      // 4. Ground mismatched-material stock overlay guard.
      BlockPos ovStart = h.absolutePos(new BlockPos(0, 200, 230));
      BlockPos ovMid = ovStart.offset(0, 0, 1);
      BlockPos ovEnd = ovStart.offset(0, 0, 2);
      placedPositions.add(ovStart);
      placedPositions.add(ovMid);
      placedPositions.add(ovEnd);
      BlockState existingTrack =
          TrackMaterial.ANDESITE
              .getBlock()
              .defaultBlockState()
              .setValue(TrackBlock.SHAPE, TrackShape.XO);
      level.setBlock(ovMid, existingTrack, 3);
      if (hasRailways) {
        level.setBlock(
            ovStart,
            wideMat.getBlock().defaultBlockState().setValue(TrackBlock.SHAPE, TrackShape.ZO),
            3);
        level.setBlock(
            ovEnd,
            wideMat.getBlock().defaultBlockState().setValue(TrackBlock.SHAPE, TrackShape.ZO),
            3);
        ItemStack stack = wideMat.asStack();
        TrackBlockItem.select(level, ovStart, new Vec3(0, 0, 1), stack);
        var ovInfo =
            (PlacementInfoAccessor)
                (Object)
                    com.damoc.morerailangle.track.spatial.SpatialTrackPlacement.tryConnect(
                        level,
                        creative,
                        ovEnd,
                        level.getBlockState(ovEnd),
                        stack,
                        wideMat,
                        false,
                        false);
        h.assertTrue(
            !ovInfo.morerailangle$isValid()
                && "track.rational_overlay_unsupported".equals(ovInfo.morerailangle$getMessage()),
            "Mismatched ground overlay should fail cleanly: " + ovInfo.morerailangle$getMessage());
        h.assertTrue(
            level.getBlockState(ovMid) == existingTrack,
            "Mismatched ground overlay must not mutate existing block");
      } else {
        // Without railways loaded, AllBlocks.TRACK is the only stock TrackBlock in registry;
        // verify same-material stock overlay still works cleanly and does not reject.
        TrackBlock sameBlock = TrackMaterial.ANDESITE.getBlock();
        h.assertTrue(
            sameBlock.overlay(
                    level,
                    ovMid,
                    existingTrack,
                    sameBlock.defaultBlockState().setValue(TrackBlock.SHAPE, TrackShape.ZO))
                != existingTrack,
            "Same-material ground overlay should produce CR_O");
      }

      // 5. 3-anchor 3D spatial smoothing chain with monorail and wide_gauge + hanging bogey travel.
      BlockPos smoothOrigin = h.absolutePos(new BlockPos(30, 200, 180));
      for (int sIdx = 0; sIdx < 2; sIdx++) {
        TrackMaterial mat = sIdx == 0 ? monoMat : wideMat;
        BlockPos posA = smoothOrigin.offset(sIdx * 24, 0, 0);
        BlockPos posB = posA.offset(9, 10, 0);
        BlockPos posC = posA.offset(0, 19, 0);
        placedPositions.add(posA);
        placedPositions.add(posB);
        placedPositions.add(posC);

        BlockState stateA =
            anchorBlock
                .defaultBlockState()
                .setValue(
                    com.damoc.morerailangle.track.spatial.SpatialTrackBlock.NORMAL, Direction.UP)
                .setValue(TrackBlock.SHAPE, TrackShape.XO)
                .setValue(com.damoc.morerailangle.track.spatial.SpatialTrackBlock.RATIONAL_LANE, 0)
                .setValue(TrackBlock.HAS_BE, true);
        BlockState stateB =
            anchorBlock
                .defaultBlockState()
                .setValue(
                    com.damoc.morerailangle.track.spatial.SpatialTrackBlock.NORMAL, Direction.WEST)
                .setValue(TrackBlock.SHAPE, TrackShape.ZO)
                .setValue(com.damoc.morerailangle.track.spatial.SpatialTrackBlock.RATIONAL_LANE, 0)
                .setValue(TrackBlock.HAS_BE, true);
        BlockState stateC =
            anchorBlock
                .defaultBlockState()
                .setValue(
                    com.damoc.morerailangle.track.spatial.SpatialTrackBlock.NORMAL, Direction.DOWN)
                .setValue(TrackBlock.SHAPE, TrackShape.XO)
                .setValue(com.damoc.morerailangle.track.spatial.SpatialTrackBlock.RATIONAL_LANE, 0)
                .setValue(TrackBlock.HAS_BE, true);
        level.setBlock(posA, stateA, 3);
        level.setBlock(posB, stateB, 3);
        level.setBlock(posC, stateC, 3);
        var beA = com.damoc.morerailangle.track.spatial.SpatialTrackBlock.getAnchor(level, posA);
        var beB = com.damoc.morerailangle.track.spatial.SpatialTrackBlock.getAnchor(level, posB);
        var beC = com.damoc.morerailangle.track.spatial.SpatialTrackBlock.getAnchor(level, posC);
        beA.replaceLanes(Map.of(TrackLane.from(TrackShape.XO.getAxes().getFirst()), mat));
        beB.replaceLanes(Map.of(TrackLane.from(TrackShape.ZO.getAxes().getFirst()), mat));
        beC.replaceLanes(Map.of(TrackLane.from(TrackShape.XO.getAxes().getFirst()), mat));

        Vec3 endA = anchorBlock.getCurveStart(level, posA, stateA, new Vec3(1, 0, 0));
        Vec3 endBDown = anchorBlock.getCurveStart(level, posB, stateB, new Vec3(0, -1, 0));
        Vec3 endBUp = anchorBlock.getCurveStart(level, posB, stateB, new Vec3(0, 1, 0));
        Vec3 endC = anchorBlock.getCurveStart(level, posC, stateC, new Vec3(1, 0, 0));
        var ab =
            new BezierConnection(
                net.createmod.catnip.data.Couple.create(posA, posB),
                net.createmod.catnip.data.Couple.create(endA, endBDown),
                net.createmod.catnip.data.Couple.create(new Vec3(1, 0, 0), new Vec3(0, -1, 0)),
                net.createmod.catnip.data.Couple.create(new Vec3(0, 1, 0), new Vec3(-1, 0, 0)),
                true,
                false,
                mat);
        var bc =
            new BezierConnection(
                net.createmod.catnip.data.Couple.create(posB, posC),
                net.createmod.catnip.data.Couple.create(endBUp, endC),
                net.createmod.catnip.data.Couple.create(new Vec3(0, 1, 0), new Vec3(1, 0, 0)),
                net.createmod.catnip.data.Couple.create(new Vec3(-1, 0, 0), new Vec3(0, -1, 0)),
                true,
                false,
                mat);
        beA.addConnection(ab);
        beB.addConnection(ab.secondary());
        beB.addConnection(bc);
        beC.addConnection(bc.secondary());
        com.damoc.morerailangle.track.spatial.SpatialTrackSmoothing.tryApplySmoothing(beB);
        h.assertTrue(
            com.damoc.morerailangle.track.spatial.SpatialTrackSmoothing.isCenterSmoothed(beB),
            "Intermediate spatial anchor was not center-smoothed for " + mat.id);
        TrackPropagator.onRailAdded(level, posA, level.getBlockState(posA));
        TrackPropagator.onRailAdded(level, posB, level.getBlockState(posB));
        TrackPropagator.onRailAdded(level, posC, level.getBlockState(posC));

        var midLoc =
            com.damoc.morerailangle.track.spatial.SpatialPlane.nodeLocation(
                    com.damoc.morerailangle.track.spatial.SpatialPlane.faceCenter(
                        posB, Direction.WEST))
                .in(level);
        var graph = com.simibubi.create.Create.RAILWAYS.getGraph(level, midLoc);
        h.assertTrue(
            graph != null, "Smoothed spatial style chain missing from TrackGraph: " + mat.id);
        var midNode = graph.locateNode(midLoc);
        h.assertTrue(midNode != null, "Smoothed spatial middle node missing: " + mat.id);
        var conns = graph.getConnectionsFrom(midNode);
        h.assertTrue(
            conns.size() == 2, "Expected 2 smoothed edges at middle node: " + conns.size());
        for (var edgeEntry : conns.entrySet()) {
          var edge = edgeEntry.getValue();
          h.assertTrue(
              edge.getTrackMaterial() == mat,
              "Smoothed edge lost TrackMaterial: expected="
                  + mat.id
                  + " got="
                  + edge.getTrackMaterial().id);
          var point =
              new com.simibubi.create.content.trains.entity.TravellingPoint(
                  midNode, edgeEntry.getKey(), edge, edge.getLength() * 0.1, true);
          double dist = edge.getLength() * 0.8;
          double travelled = point.travel(graph, dist, point.random());
          h.assertTrue(
              Math.abs(travelled - dist) < 1e-4 && !point.blocked,
              "Hanging monorail/spatial TravellingPoint blocked on " + mat.id);
          double t = point.position / edge.getLength();
          Vec3 expectedHanging = edge.getPosition(graph, t).subtract(edge.getNormal(graph, t));
          h.assertTrue(
              point.getPosition(graph).distanceTo(expectedHanging) < 1e-5,
              "Upside-down TravellingPoint position offset mismatch on " + mat.id);
        }
      }

      // 6. Unsynced carrier BEs must report !hasRestoredTrackData() until update tag arrives.
      var rationalBlock = com.damoc.morerailangle.registry.MRAContent.RATIONAL_TRACK_ANCHOR.get();
      BlockPos syncRationalPos = smoothOrigin.offset(0, 0, 20);
      BlockPos syncSpatialPos = smoothOrigin.offset(1, 0, 20);
      placedPositions.add(syncRationalPos);
      placedPositions.add(syncSpatialPos);
      level.setBlock(syncRationalPos, rationalBlock.defaultBlockState(), 3);
      level.setBlock(syncSpatialPos, anchorBlock.defaultBlockState(), 3);
      var srcRational =
          com.damoc.morerailangle.track.RationalTrackBlock.getAnchor(level, syncRationalPos);
      var srcSpatial =
          com.damoc.morerailangle.track.spatial.SpatialTrackBlock.getAnchor(level, syncSpatialPos);
      srcRational.setBaseMaterial(wideMat);
      srcSpatial.setBaseMaterial(wideMat);

      var freshRational =
          new com.damoc.morerailangle.track.RationalTrackBlockEntity(
              syncRationalPos, rationalBlock.defaultBlockState());
      var freshSpatial =
          new com.damoc.morerailangle.track.spatial.SpatialTrackBlockEntity(
              syncSpatialPos, anchorBlock.defaultBlockState());
      h.assertTrue(
          !freshRational.hasRestoredTrackData(),
          "Fresh unsynced RationalTrackBlockEntity must report !hasRestoredTrackData()");
      h.assertTrue(
          !freshSpatial.hasRestoredTrackData(),
          "Fresh unsynced SpatialTrackBlockEntity must report !hasRestoredTrackData()");

      freshRational.handleUpdateTag(
          srcRational.getUpdateTag(level.registryAccess()), level.registryAccess());
      freshSpatial.handleUpdateTag(
          srcSpatial.getUpdateTag(level.registryAccess()), level.registryAccess());
      h.assertTrue(
          freshRational.hasRestoredTrackData() && freshRational.getBaseMaterial() == wideMat,
          "RationalTrackBlockEntity update tag did not restore non-Andesite material");
      h.assertTrue(
          freshSpatial.hasRestoredTrackData() && freshSpatial.getBaseMaterial() == wideMat,
          "SpatialTrackBlockEntity update tag did not restore non-Andesite material");
    } finally {
      for (BlockPos pos : placedPositions) {
        if (level.getBlockState(pos).getBlock() instanceof TrackBlock) {
          TrackPropagator.onRailRemoved(level, pos, level.getBlockState(pos));
        }
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
      }
      for (TrackMaterial syn : syntheticMaterials) {
        TrackMaterial.ALL.remove(syn.id);
        TrackStyle.evict(syn);
      }
    }
    h.succeed();
  }

  private static TrackMaterial syntheticMaterial(
      String id, String typeId, List<TrackMaterial> created) {
    TrackMaterial.TrackType type =
        new TrackMaterial.TrackType(
            net.minecraft.resources.ResourceLocation.parse(typeId), TrackBlock::new);
    TrackMaterial mat =
        TrackMaterialFactory.make(net.minecraft.resources.ResourceLocation.parse(id))
            .lang(id)
            .block(() -> com.simibubi.create.AllBlocks.TRACK)
            .particle(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                    "create", "block/palettes/stone_types/polished/andesite_cut_polished"))
            .trackType(type)
            .defaultModels()
            .build();
    created.add(mat);
    return mat;
  }

  private static PlacementInfoAccessor trySpatialCurve(
      net.minecraft.server.level.ServerLevel level,
      net.minecraft.world.entity.player.Player player,
      BlockPos pos1,
      int dx,
      int dy,
      TrackMaterial mat,
      boolean girder,
      List<BlockPos> placed) {
    var anchorBlock = com.damoc.morerailangle.registry.MRAContent.SPATIAL_TRACK_ANCHOR.get();
    BlockPos pos2 = pos1.offset(dx, dy, 0);
    placed.add(pos1);
    placed.add(pos2);
    BlockState state1 =
        anchorBlock
            .defaultBlockState()
            .setValue(com.damoc.morerailangle.track.spatial.SpatialTrackBlock.NORMAL, Direction.UP)
            .setValue(TrackBlock.SHAPE, TrackShape.XO)
            .setValue(com.damoc.morerailangle.track.spatial.SpatialTrackBlock.RATIONAL_LANE, 0)
            .setValue(TrackBlock.HAS_BE, true);
    BlockState state2 =
        anchorBlock
            .defaultBlockState()
            .setValue(
                com.damoc.morerailangle.track.spatial.SpatialTrackBlock.NORMAL, Direction.WEST)
            .setValue(TrackBlock.SHAPE, TrackShape.ZO)
            .setValue(com.damoc.morerailangle.track.spatial.SpatialTrackBlock.RATIONAL_LANE, 0)
            .setValue(TrackBlock.HAS_BE, true);
    level.setBlock(pos1, state1, 3);
    level.setBlock(pos2, state2, 3);
    com.damoc.morerailangle.track.spatial.SpatialTrackBlock.getAnchor(level, pos1)
        .replaceLanes(Map.of(TrackLane.from(TrackShape.XO.getAxes().getFirst()), mat));
    com.damoc.morerailangle.track.spatial.SpatialTrackBlock.getAnchor(level, pos2)
        .replaceLanes(Map.of(TrackLane.from(TrackShape.ZO.getAxes().getFirst()), mat));
    ItemStack stack = mat.asStack();
    TrackBlockItem.select(level, pos1, new Vec3(1, 0, 0), stack);
    return (PlacementInfoAccessor)
        (Object)
            com.damoc.morerailangle.track.spatial.SpatialTrackPlacement.tryConnect(
                level, player, pos2, state2, stack, mat, girder, true);
  }
}
