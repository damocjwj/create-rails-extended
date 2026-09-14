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
import com.damoc.morerailangle.registry.MRAContent;
import com.damoc.morerailangle.schematic.TrackSchematicData;
import com.damoc.morerailangle.track.*;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.schematics.SchematicExport;
import com.simibubi.create.content.schematics.SchematicPrinter;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import com.simibubi.create.content.trains.track.*;
import com.simibubi.create.foundation.utility.BlockHelper;
import com.simibubi.create.foundation.utility.CreatePaths;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MoreRailAngle.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SchematicTrackGameTests {
  private static final String TEMPLATE = "bastion/mobs/empty";

  @GameTest(
      templateNamespace = "minecraft",
      template = TEMPLATE,
      batch = "schematic10",
      timeoutTicks = 120)
  public static void exportedNonNodeCrossingRestoresSignalIntersections(GameTestHelper h) {
    var origin = new BlockPos(35000, 80, 35000);
    var source = List.of(origin, origin.offset(6, 0, 1), origin.south(), origin.east(6));
    var axes = List.of(RationalAxis.X6_Z1, RationalAxis.XN6_Z1);
    for (int i = 0; i < source.size(); i++) node(h, source.get(i), axes.get(i / 2));
    RationalStraightLinks.connect(
        h.getLevel(), source.get(0), source.get(1), TrackMaterial.ANDESITE);
    RationalStraightLinks.connect(
        h.getLevel(), source.get(2), source.get(3), TrackMaterial.ANDESITE);
    var target = origin.south(64);
    for (int x = target.getX() >> 4; x <= (target.getX() + 6) >> 4; x++)
      for (int z = target.getZ() >> 4; z <= (target.getZ() + 1) >> 4; z++)
        h.getLevel().setChunkForced(x, z, true);
    var blueprint = export(h, "signal_crossing", origin, origin.offset(6, 0, 1), target);
    h.assertTrue(print(h, blueprint) == 14, "Crossing blueprint price differs from two lines");
    var destinations = source.stream().map(p -> p.south(64)).toList();
    for (var pos : destinations)
      TrackPropagator.onRailAdded(h.getLevel(), pos, h.getLevel().getBlockState(pos));
    h.runAfterDelay(
        20,
        () -> {
          var manager = com.simibubi.create.Create.RAILWAYS.sided(h.getLevel());
          var edges = new ArrayList<com.simibubi.create.content.trains.graph.TrackEdge>();
          var graphs = new ArrayList<com.simibubi.create.content.trains.graph.TrackGraph>();
          for (int line = 0; line < 2; line++) {
            var lane = TrackLane.of(axes.get(line));
            var addresses =
                new ArrayList<com.simibubi.create.content.trains.graph.TrackNodeLocation>();
            for (int end = 0; end < 2; end++)
              addresses.add(
                  LaneLocation.tag(
                      new com.simibubi.create.content.trains.graph.TrackNodeLocation(
                              net.minecraft.world.phys.Vec3.atBottomCenterOf(
                                  destinations.get(line * 2 + end)))
                          .in(h.getLevel()),
                      lane));
            var graph = manager.getGraph(h.getLevel(), addresses.getFirst());
            h.assertTrue(graph != null, "Copied crossing has no track graph");
            var edge =
                graph
                    .getConnectionsFrom(graph.locateNode(addresses.getFirst()))
                    .get(graph.locateNode(addresses.getLast()));
            h.assertTrue(
                edge != null && !edge.getEdgeData().getIntersections().isEmpty(),
                "Copied non-node crossing lost its real signal intersection");
            graphs.add(graph);
            edges.add(edge);
          }
          h.assertTrue(
              graphs.getFirst() != graphs.getLast(), "Copied crossing incorrectly merged routes");
          var hit = edges.getFirst().getEdgeData().getIntersections().getFirst();
          var first =
              manager.signalEdgeGroups.get(
                  edges
                      .getFirst()
                      .getEdgeData()
                      .getGroupAtPosition(graphs.getFirst(), hit.location));
          var second =
              manager.signalEdgeGroups.get(
                  edges
                      .getLast()
                      .getEdgeData()
                      .getGroupAtPosition(graphs.getLast(), hit.targetLocation));
          h.assertTrue(
              first != null && second != null && first.intersecting.containsValue(second.id),
              "Copied crossing signal groups are not associated");
          h.assertTrue(h.getLevel().isEmptyBlock(target.east(3)), "Copy invented a crossing node");
          for (int x = target.getX() >> 4; x <= (target.getX() + 6) >> 4; x++)
            for (int z = target.getZ() >> 4; z <= (target.getZ() + 1) >> 4; z++)
              h.getLevel().setChunkForced(x, z, false);
          h.succeed();
        });
  }

  static RationalTrackBlockEntity node(GameTestHelper h, BlockPos pos, RationalAxis axis) {
    h.getLevel().getChunkAt(pos);
    h.getLevel().removeBlock(pos, false);
    h.getLevel()
        .setBlockAndUpdate(
            pos,
            MRAContent.RATIONAL_TRACK_ANCHOR
                .get()
                .defaultBlockState()
                .setValue(RationalTrackBlock.AXIS, axis));
    return RationalTrackBlock.getAnchor(h.getLevel(), pos);
  }

  static ItemStack export(GameTestHelper h, String name, BlockPos a, BlockPos b, BlockPos target) {
    for (var p : BlockPos.betweenClosed(target.offset(-8, 0, -8), target.offset(8, 0, 8))) {
      h.getLevel().getChunkAt(p);
      h.getLevel().removeBlock(p, false);
    }
    var saved =
        SchematicExport.saveSchematic(
            CreatePaths.UPLOADED_SCHEMATICS_DIR.resolve("mra_tests"),
            name,
            true,
            h.getLevel(),
            a,
            b);
    h.assertTrue(saved != null, "Actual blueprint export failed");
    var stack =
        com.simibubi.create.content.schematics.SchematicItem.create(
            h.getLevel(), name + ".nbt", "mra_tests");
    stack.set(AllDataComponents.SCHEMATIC_OWNER, "mra_tests");
    stack.set(AllDataComponents.SCHEMATIC_FILE, name + ".nbt");
    stack.set(AllDataComponents.SCHEMATIC_ANCHOR, target);
    stack.set(AllDataComponents.SCHEMATIC_DEPLOYED, true);
    return stack;
  }

  static int print(GameTestHelper h, ItemStack stack) {
    var printer = new SchematicPrinter();
    printer.loadSchematic(stack, h.getLevel(), false);
    h.assertTrue(printer.isLoaded() && !printer.isErrored(), "Actual blueprint load failed");
    int total = 0;
    while (printer.advanceCurrentPos()) {
      h.getLevel().getChunkAt(printer.getCurrentTarget());
      if (!printer.shouldPlaceCurrent(h.getLevel())) continue;
      var requirement = printer.getCurrentRequirement();
      // Native cannons skip no-item blocks (including Create's regenerated fake curve tracks).
      if (requirement.isInvalid()) continue;
      total += count(requirement);
      printer.handleCurrentTarget(
          (pos, state, be) -> {
            var data = BlockHelper.prepareBlockEntityData(h.getLevel(), state, be);
            BlockHelper.placeSchematicBlock(
                h.getLevel(), state, pos, TrackMaterial.ANDESITE.asStack(), data);
          },
          (pos, entity) -> {});
    }
    printer.sendBlockUpdates(h.getLevel());
    return total;
  }

  static int count(ItemRequirement requirement) {
    return requirement.getRequiredItems().stream().mapToInt(r -> r.stack.getCount()).sum();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = TEMPLATE,
      batch = "schematic1",
      timeoutTicks = 300)
  public static void realExportPrintAllAxesAndRepeat(GameTestHelper h) {
    int i = 0;
    for (var axis : RationalAxis.values()) {
      BlockPos a = new BlockPos(20000 + i * 96, 80, 20000), b = axis.offset(a, 1, a.getY());
      node(h, a, axis);
      node(h, b, axis);
      RationalStraightLinks.connect(h.getLevel(), a, b, TrackMaterial.ANDESITE);
      var minimum = new BlockPos(Math.min(a.getX(), b.getX()), 80, Math.min(a.getZ(), b.getZ()));
      var target = minimum.offset(0, 0, 40);
      var stack = export(h, "axes_" + i, a, b, target);
      h.assertTrue(print(h, stack) == axis.cost() + 1, "Node/link cost mismatch " + axis);
      var copy = RationalTrackBlock.getAnchor(h.getLevel(), a.offset(0, 0, 40));
      h.assertTrue(
          copy != null
              && copy.hasAxis(axis)
              && copy.straightLinks().containsKey(b.offset(0, 0, 40)),
          "Straight links lost by safe NBT " + axis);
      h.assertTrue(print(h, stack) == 0, "Repeat print charged unchanged tracks " + axis);
      i++;
    }
    h.succeed();
  }

  @GameTest(templateNamespace = "minecraft", template = TEMPLATE, batch = "schematic2")
  public static void boundaryDoesNotCopyExternalLinks(GameTestHelper h) {
    var a = new BlockPos(22000, 80, 22000);
    var axis = RationalAxis.X2_Z1;
    var b = axis.offset(a, 1, a.getY());
    var first = node(h, a, axis);
    node(h, b, axis);
    RationalStraightLinks.connect(h.getLevel(), a, b, TrackMaterial.ANDESITE);
    var destination = a.offset(0, 0, 32);
    h.assertTrue(print(h, export(h, "boundary", a, a, destination)) == 1, "Clipped link charged");
    h.assertTrue(
        RationalTrackBlock.getAnchor(h.getLevel(), destination).straightLinks().isEmpty(),
        "External link retained");
    h.assertTrue(first.straightLinks().containsKey(b), "Export changed the source world");
    h.succeed();
  }

  @GameTest(templateNamespace = "minecraft", template = TEMPLATE, batch = "schematic3")
  public static void safeDataAndMirrorRoundTrip(GameTestHelper h) {
    var axis = RationalAxis.X2_Z1;
    var a = new BlockPos(23000, 80, 23000);
    var first = node(h, a, axis);
    var second = axis.offset(a, 1, a.getY());
    node(h, second, axis);
    RationalStraightLinks.connect(h.getLevel(), a, second, TrackMaterial.ANDESITE);
    var alternate =
        TrackMaterial.ALL.values().stream()
            .filter(m -> m != TrackMaterial.ANDESITE)
            .findFirst()
            .orElse(TrackMaterial.ANDESITE);
    first.addLane(TrackLane.of(RationalAxis.X1_Z3), alternate);
    var safe = BlockHelper.prepareBlockEntityData(h.getLevel(), first.getBlockState(), first);
    h.assertTrue(
        safe.contains("Lanes") && safe.contains("StraightLinks") && !safe.contains("BoundLocation"),
        "Incomplete/unsafe schematic data");
    var moved =
        (RationalTrackBlockEntity)
            BlockEntity.loadStatic(
                a.offset(-32, 0, -32),
                first.getBlockState(),
                first.saveWithFullMetadata(h.getLevel().registryAccess()),
                h.getLevel().registryAccess());
    var transform =
        new com.simibubi.create.content.contraptions.StructureTransform(
            BlockPos.ZERO, null, Rotation.NONE, Mirror.FRONT_BACK);
    moved.setBlockState(transform.apply(moved.getBlockState()));
    transform.apply(moved);
    var reflected = axis.mirror(Mirror.FRONT_BACK);
    h.assertTrue(moved.hasAxis(reflected), "Mirror skipped entity axes");
    h.assertTrue(
        moved.straightLinks().keySet().stream()
            .allMatch(
                p ->
                    RationalTrackGeometry.primitiveCount(moved.getBlockPos(), p, reflected)
                        != null),
        "Mirror skipped links");
    h.succeed();
  }

  @GameTest(templateNamespace = "minecraft", template = TEMPLATE, batch = "schematicMirror")
  public static void pureMirrorAxisMarkersKeepAllNodeDataTogether(GameTestHelper h) {
    var position = new BlockPos(-36000, 80, -36000);
    var markers =
        Arrays.asList(
            null,
            net.minecraft.core.Direction.Axis.X,
            net.minecraft.core.Direction.Axis.Y,
            net.minecraft.core.Direction.Axis.Z);
    for (var axis : RationalAxis.values()) {
      var original = node(h, position, axis);
      var peer = axis.offset(position, 1, position.getY());
      node(h, peer, axis);
      RationalStraightLinks.connect(h.getLevel(), position, peer, TrackMaterial.ANDESITE);
      var stockLane = new TrackLane(1, 0);
      var alternate = TrackStyleGameTests.materials().getLast();
      original.addLane(stockLane, alternate);
      var saved = original.saveWithFullMetadata(h.getLevel().registryAccess());
      for (var marker : markers)
        for (var mirror : List.of(Mirror.FRONT_BACK, Mirror.LEFT_RIGHT)) {
          var copy =
              (RationalTrackBlockEntity)
                  BlockEntity.loadStatic(
                      position,
                      original.getBlockState(),
                      saved.copy(),
                      h.getLevel().registryAccess());
          var curvePeer = position.offset(12, 0, 24);
          var start = RationalTrackGeometry.corePort(position, axis.unit(1));
          var stockDirection = new net.minecraft.world.phys.Vec3(0, 0, -1);
          var end = RationalTrackGeometry.corePort(curvePeer, stockDirection);
          var curve =
              new BezierConnection(
                  net.createmod.catnip.data.Couple.create(position, curvePeer),
                  net.createmod.catnip.data.Couple.create(start, end),
                  net.createmod.catnip.data.Couple.create(axis.unit(1), stockDirection),
                  net.createmod.catnip.data.Couple.create(
                      new net.minecraft.world.phys.Vec3(0, 1, 0),
                      new net.minecraft.world.phys.Vec3(0, 1, 0)),
                  true,
                  false,
                  TrackMaterial.ANDESITE);
          copy.getConnections().put(curvePeer, curve);
          // Exercise the native entity on the other end as well, not only our subclass.
          var stock =
              new TrackBlockEntity(
                  com.simibubi.create.AllBlockEntityTypes.TRACK.get(),
                  curvePeer,
                  com.simibubi.create.AllBlocks.TRACK
                      .getDefaultState()
                      .setValue(TrackBlock.HAS_BE, true));
          stock.getConnections().put(position, curve.secondary());
          var transform =
              new com.simibubi.create.content.contraptions.StructureTransform(
                  BlockPos.ZERO, marker, Rotation.NONE, mirror);
          copy.setBlockState(transform.apply(copy.getBlockState()));
          transform.apply(copy);
          stock.setBlockState(transform.apply(stock.getBlockState()));
          transform.apply(stock);
          var expected = axis.mirror(mirror);
          String context = axis + "/" + marker + "/" + mirror;
          h.assertTrue(
              copy.getBlockState().getValue(RationalTrackBlock.AXIS) == expected
                  && copy.lanes().keySet().equals(Set.of(TrackLane.of(expected), stockLane))
                  && copy.material(stockLane) == alternate,
              "Mirror lane/state/material mismatch: " + context);
          var delta = peer.subtract(position);
          var mirroredPeer =
              position.offset(
                  mirror == Mirror.FRONT_BACK ? -delta.getX() : delta.getX(),
                  0,
                  mirror == Mirror.LEFT_RIGHT ? -delta.getZ() : delta.getZ());
          h.assertTrue(
              copy.straightLinks().size() == 1
                  && copy.straightLinks().get(mirroredPeer) == TrackMaterial.ANDESITE,
              "Mirror skipped or duplicated straight link: " + context);
          var pivot = net.minecraft.world.phys.Vec3.atCenterOf(position);
          var startOffset = start.subtract(pivot);
          var expectedStart =
              pivot.add(
                  mirror == Mirror.FRONT_BACK ? -startOffset.x : startOffset.x,
                  startOffset.y,
                  mirror == Mirror.LEFT_RIGHT ? -startOffset.z : startOffset.z);
          var transformedCurve = copy.getConnections().values().iterator().next();
          h.assertTrue(
              transformedCurve.starts.getFirst().distanceToSqr(expectedStart) < 1e-10,
              "Mirror skipped/rounded short curve port: " + context);
          var stockPivot = net.minecraft.world.phys.Vec3.atCenterOf(curvePeer);
          var stockOffset = end.subtract(stockPivot);
          var expectedStockStart =
              stockPivot.add(
                  mirror == Mirror.FRONT_BACK ? -stockOffset.x : stockOffset.x,
                  stockOffset.y,
                  mirror == Mirror.LEFT_RIGHT ? -stockOffset.z : stockOffset.z);
          h.assertTrue(
              stock
                      .getConnections()
                      .values()
                      .iterator()
                      .next()
                      .starts
                      .getFirst()
                      .distanceToSqr(expectedStockStart)
                  < 1e-10,
              "Stock end of mixed curve did not mirror: " + context);
          copy.setBlockState(transform.apply(copy.getBlockState()));
          transform.apply(copy);
          h.assertTrue(
              copy.lanes().equals(original.lanes())
                  && copy.straightLinks().equals(original.straightLinks())
                  && copy.getConnections().get(curvePeer).starts.getFirst().distanceToSqr(start)
                      < 1e-10,
              "Double mirror did not restore data: " + context);
          var restored =
              (RationalTrackBlockEntity)
                  BlockEntity.loadStatic(
                      position,
                      copy.getBlockState(),
                      copy.saveWithFullMetadata(h.getLevel().registryAccess()),
                      h.getLevel().registryAccess());
          h.assertTrue(
              restored.lanes().equals(copy.lanes())
                  && restored.straightLinks().equals(copy.straightLinks()),
              "Mirror data diverged after NBT reload: " + context);
        }
      h.getLevel().removeBlock(peer, false);
    }
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = TEMPLATE,
      batch = "schematic4",
      timeoutTicks = 300)
  public static void realBlueprintRotationsAndMirrors(GameTestHelper h) {
    int n = 0;
    for (var rotation : Rotation.values())
      for (var mirror : Mirror.values()) {
        var a = new BlockPos(-24000 - n * 48, 80, 24000);
        var axis = RationalAxis.X3_Z4;
        var b = axis.offset(a, 1, a.getY());
        node(h, a, axis);
        node(h, b, axis);
        RationalStraightLinks.connect(h.getLevel(), a, b, TrackMaterial.ANDESITE);
        var target = a.offset(0, 0, 24);
        var stack = export(h, "transform_" + n, a, b, target);
        stack.set(AllDataComponents.SCHEMATIC_ROTATION, rotation);
        stack.set(AllDataComponents.SCHEMATIC_MIRROR, mirror);
        h.assertTrue(print(h, stack) == 6, "Transformed link cost changed");
        var copy = RationalTrackBlock.getAnchor(h.getLevel(), target);
        h.assertTrue(
            copy != null && copy.hasAxis(axis.mirror(mirror).rotate(rotation)),
            "Blueprint transformed block but not entity");
        h.assertTrue(copy.straightLinks().size() == 1, "Transformed link disappeared");
        n++;
      }
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = TEMPLATE,
      batch = "schematic5",
      timeoutTicks = 400)
  public static void realCannonPausesAndResumesWithoutDuplicateCharge(GameTestHelper h) {
    var a = new BlockPos(26000, 80, 26000);
    var axis = RationalAxis.X6_Z1;
    var b = axis.offset(a, 1, a.getY());
    node(h, a, axis);
    node(h, b, axis);
    RationalStraightLinks.connect(h.getLevel(), a, b, TrackMaterial.ANDESITE);
    var target = a.offset(0, 0, 32);
    var stack = export(h, "cannon_resume", a, b, target);
    var cannonPos = target.offset(-4, 0, -4);
    h.getLevel().getChunkAt(target);
    h.getLevel().getChunkAt(target.offset(6, 0, 1));
    h.getLevel()
        .setBlockAndUpdate(
            cannonPos, com.simibubi.create.AllBlocks.SCHEMATICANNON.getDefaultState());
    h.getLevel()
        .setBlockAndUpdate(
            cannonPos.east(), net.minecraft.world.level.block.Blocks.BARREL.defaultBlockState());
    var barrel =
        (net.minecraft.world.level.block.entity.BarrelBlockEntity)
            h.getLevel().getBlockEntity(cannonPos.east());
    barrel.setItem(0, TrackMaterial.ANDESITE.asStack().copyWithCount(2));
    h.getLevel()
        .setBlockAndUpdate(
            cannonPos.west(), net.minecraft.world.level.block.Blocks.BARREL.defaultBlockState());
    var otherBarrel =
        (net.minecraft.world.level.block.entity.BarrelBlockEntity)
            h.getLevel().getBlockEntity(cannonPos.west());
    otherBarrel.setItem(0, TrackMaterial.ANDESITE.asStack().copyWithCount(4));
    var cannon =
        (com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity)
            h.getLevel().getBlockEntity(cannonPos);
    cannon.inventory.setStackInSlot(0, stack);
    cannon.remainingFuel = 100;
    cannon.replaceBlockEntities = true;
    for (int tick = 1; tick < 300; tick++)
      h.runAtTickTime(
          tick,
          () -> {
            cannon.tick();
            if (cannon.statusMsg.equals("ready"))
              cannon.state =
                  com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity.State
                      .RUNNING;
          });
    h.runAtTickTime(
        120,
        () -> {
          h.assertTrue(
              cannon.statusMsg.equals("missingBlock"),
              "Cannon did not pause for the last item: " + cannon.statusMsg);
          h.assertTrue(barrel.getItem(0).isEmpty(), "Cannon first-shot consumption was not 6");
          h.assertTrue(
              otherBarrel.getItem(0).isEmpty(),
              "Cannon did not extract the remainder from the second inventory");
          var copy = RationalTrackBlock.getAnchor(h.getLevel(), target);
          h.assertTrue(
              copy != null && copy.straightLinks().size() == 1,
              "Pending link disappeared during missing-material pause");
          // Exercise native printer persistence while paused, not a custom queue or price marker.
          var saved = cannon.saveWithFullMetadata(h.getLevel().registryAccess());
          cannon.loadWithComponents(saved, h.getLevel().registryAccess());
          var liveBarrel =
              (net.minecraft.world.level.block.entity.BarrelBlockEntity)
                  h.getLevel().getBlockEntity(cannonPos.east());
          liveBarrel.setItem(0, TrackMaterial.ANDESITE.asStack().copyWithCount(1));
          liveBarrel.setChanged();
          cannon.findInventories();
          cannon.state =
              com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity.State.RUNNING;
        });
    h.runAtTickTime(
        300,
        () -> {
          var copy = RationalTrackBlock.getAnchor(h.getLevel(), target);
          var peer = RationalTrackBlock.getAnchor(h.getLevel(), target.offset(6, 0, 1));
          h.assertTrue(
              copy != null && peer != null && peer.straightLinks().containsKey(target),
              "Cannon did not resume into a symmetric link: "
                  + cannon.statusMsg
                  + " missing="
                  + cannon.missingItem
                  + " stock="
                  + barrel.getItem(0)
                  + " target="
                  + cannon.printer.getCurrentTarget()
                  + " copy="
                  + (copy == null ? "null" : copy.straightLinks()));
          h.assertTrue(
              ((net.minecraft.world.level.block.entity.BarrelBlockEntity)
                      h.getLevel().getBlockEntity(cannonPos.east()))
                  .getItem(0)
                  .isEmpty(),
              "Cannon total cost was not 7");
          h.succeed();
        });
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = TEMPLATE,
      batch = "schematic6",
      timeoutTicks = 200)
  public static void mixedCurveBlueprintPreservesPortsAndMaterials(GameTestHelper h) {
    var a = new BlockPos(28000, 80, 28000);
    var target = a.offset(10, 0, 20);
    var axis = RationalAxis.X2_Z1;
    node(h, a, axis);
    var stack = TrackMaterial.ANDESITE.asStack();
    TrackBlockItem.select(h.getLevel(), a, axis.unit(1), stack);
    var player = h.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);
    var info =
        TrackPlacement.tryConnect(
            h.getLevel(),
            player,
            target,
            com.simibubi.create.AllBlocks.TRACK
                .getDefaultState()
                .setValue(TrackBlock.SHAPE, TrackShape.ZO),
            stack,
            false,
            false);
    var access = (com.damoc.morerailangle.mixin.PlacementInfoAccessor) (Object) info;
    h.assertTrue(access.morerailangle$isValid(), "Curve fixture invalid");
    var curve = access.morerailangle$getCurve();
    var owner = RationalTrackBlock.getAnchor(h.getLevel(), curve.bePositions.getFirst());
    var alternate = TrackStyleGameTests.materials().getLast();
    owner.addLane(TrackLane.of(RationalAxis.X1_Z3), alternate);
    var move = new BlockPos(0, 0, 64);
    var blueprint =
        export(
            h,
            "mixed_curve",
            a.offset(-4, 0, -4),
            target.offset(4, 0, 4),
            a.offset(-4, 0, -4).offset(move));
    h.assertTrue(print(h, blueprint) > 0, "Curve blueprint required no material");
    var copied = RationalTrackBlock.getAnchor(h.getLevel(), owner.getBlockPos().offset(move));
    h.assertTrue(
        copied != null && copied.material(TrackLane.of(RationalAxis.X1_Z3)) == alternate,
        "Safe print lost mixed material");
    var copiedCurve = copied.getConnections().get(curve.getKey().offset(move));
    h.assertTrue(
        copiedCurve != null
            && copiedCurve
                    .starts
                    .getFirst()
                    .distanceToSqr(
                        curve
                            .starts
                            .getFirst()
                            .add(net.minecraft.world.phys.Vec3.atLowerCornerOf(move)))
                < 1e-10,
        "Blueprint rounded the short curve port");
    h.runAfterDelay(
        20,
        () -> {
          var peer = (TrackBlockEntity) h.getLevel().getBlockEntity(copiedCurve.getKey());
          h.assertTrue(
              peer != null && peer.getConnections().containsKey(copied.getBlockPos()),
              "Blueprint lost secondary curve after ticks");
          h.succeed();
        });
  }

  @GameTest(templateNamespace = "minecraft", template = TEMPLATE, batch = "schematic7")
  public static void aggregatedRequirementsAndExistingLinkOwnership(GameTestHelper h) {
    var a = new BlockPos(30000, 80, 30000);
    var axis = RationalAxis.X6_Z1;
    var first = node(h, a, axis);
    var b = axis.offset(a, 1, a.getY());
    var second = node(h, b, axis);
    RationalStraightLinks.connect(h.getLevel(), a, b, TrackMaterial.ANDESITE);
    h.assertTrue(
        count(TrackSchematicData.requirement(first, null))
                + count(TrackSchematicData.requirement(second, null))
            == 7,
        "Double-charged a symmetric connection");
    h.assertTrue(
        count(TrackSchematicData.requirement(first, h.getLevel())) == 0, "Existing owner charged");
    var up = new net.minecraft.world.phys.Vec3(0, 1, 0);
    var far = a.offset(120, 0, 20);
    var curve =
        new BezierConnection(
            net.createmod.catnip.data.Couple.create(a, far),
            net.createmod.catnip.data.Couple.create(
                RationalTrackGeometry.corePort(a, axis.unit(1)),
                net.minecraft.world.phys.Vec3.atBottomCenterOf(far)),
            net.createmod.catnip.data.Couple.create(axis.unit(1), axis.unit(-1)),
            net.createmod.catnip.data.Couple.create(up, up),
            true,
            false,
            TrackMaterial.ANDESITE);
    first.getConnections().put(far, curve);
    var requirement = TrackSchematicData.requirement(first, null);
    h.assertTrue(
        count(requirement) > 64
            && requirement.getRequiredItems().stream()
                .allMatch(r -> r.stack.getCount() <= r.stack.getMaxStackSize()),
        "Large requirement contains an illegal display/projectile stack");
    h.assertTrue(
        count(requirement) == 6 + curve.getTrackItemCost(), "Curve cost not obtained from Create");
    h.succeed();
  }

  @GameTest(templateNamespace = "minecraft", template = TEMPLATE, batch = "schematic8")
  public static void partialNodesTransferLinkCostAndBlockedPeerIsSkipped(GameTestHelper h) {
    var a = new BlockPos(31000, 80, 31000);
    var axis = RationalAxis.X6_Z1;
    var b = axis.offset(a, 1, a.getY());
    node(h, a, axis);
    node(h, b, axis);
    RationalStraightLinks.connect(h.getLevel(), a, b, TrackMaterial.ANDESITE);
    for (int existingEnd = 0; existingEnd < 2; existingEnd++) {
      var target = a.offset(0, 0, 32 + existingEnd * 32);
      var stack = export(h, "partial_" + existingEnd, a, b, target);
      var reused = node(h, existingEnd == 0 ? target : axis.offset(target, 1, target.getY()), axis);
      var savedMaterial = TrackStyleGameTests.materials().getLast();
      reused.setBaseMaterial(savedMaterial);
      var printer = new SchematicPrinter();
      printer.loadSchematic(stack, h.getLevel(), false);
      var checklist = new com.simibubi.create.content.schematics.cannon.MaterialChecklist();
      printer.markAllBlockRequirements(
          checklist, h.getLevel(), (p, s, be, current, above, solid) -> true);
      h.assertTrue(
          checklist.getRequiredAmount(TrackMaterial.ANDESITE.asStack().getItem()) == 6,
          "Checklist and partial print requirement differ");
      h.assertTrue(
          print(h, stack) == 6,
          "One existing endpoint must cost one node plus five connection items");
      h.assertTrue(
          RationalTrackBlock.getAnchor(h.getLevel(), reused.getBlockPos()).getBaseMaterial()
              == savedMaterial,
          "Representative item overwrote an existing node material; end="
              + existingEnd
              + " expected="
              + savedMaterial.id
              + " actual="
              + RationalTrackBlock.getAnchor(h.getLevel(), reused.getBlockPos()).lanes()
              + " beforeReference="
              + reused.lanes()
              + " sameEntity="
              + (reused == RationalTrackBlock.getAnchor(h.getLevel(), reused.getBlockPos()))
              + " state="
              + h.getLevel().getBlockState(reused.getBlockPos()));
      var first = RationalTrackBlock.getAnchor(h.getLevel(), target);
      var second =
          RationalTrackBlock.getAnchor(h.getLevel(), axis.offset(target, 1, target.getY()));
      h.assertTrue(
          first.straightLinks().containsKey(second.getBlockPos())
              && second.straightLinks().containsKey(target),
          "Free reuse half was not restored after paid owner landed");
      h.assertTrue(print(h, stack) == 0, "Repeated partial blueprint charged twice");
    }
    var target = a.offset(0, 0, 96);
    var stack = export(h, "blocked_peer", a, b, target);
    var blocked = axis.offset(target, 1, target.getY());
    h.getLevel()
        .setBlockAndUpdate(
            blocked, net.minecraft.world.level.block.Blocks.BEDROCK.defaultBlockState());
    h.assertTrue(
        print(h, stack) == 0 && RationalTrackBlock.getAnchor(h.getLevel(), target) == null,
        "Skipped incompatible endpoint became a successful link");
    h.succeed();
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = TEMPLATE,
      batch = "schematic9",
      timeoutTicks = 500)
  public static void cannonLargeCurveRequirementIsAtomic(GameTestHelper h) {
    var a = new BlockPos(33000, 80, 33000);
    var axis = RationalAxis.X6_Z1;
    var b = a.offset(120, 0, 20);
    var first = node(h, a, axis);
    var second = node(h, b, axis);
    var up = new net.minecraft.world.phys.Vec3(0, 1, 0);
    var curve =
        new BezierConnection(
            net.createmod.catnip.data.Couple.create(a, b),
            net.createmod.catnip.data.Couple.create(
                RationalTrackGeometry.corePort(a, axis.unit(1)),
                RationalTrackGeometry.corePort(b, axis.unit(-1))),
            net.createmod.catnip.data.Couple.create(axis.unit(1), axis.unit(-1)),
            net.createmod.catnip.data.Couple.create(up, up),
            true,
            false,
            TrackMaterial.ANDESITE);
    first.addConnection(curve);
    second.addConnection(curve.secondary());
    int shotCost = count(TrackSchematicData.requirement(first, null));
    h.assertTrue(shotCost > 64, "Curve fixture does not test multi-stack extraction");
    var target = a.offset(0, 0, 64);
    var stack = export(h, "large_curve", a, b, target);
    for (int x = (target.getX() - 16) >> 4; x <= (target.getX() + 136) >> 4; x++)
      for (int z = (target.getZ() - 16) >> 4; z <= (target.getZ() + 36) >> 4; z++)
        h.getLevel().setChunkForced(x, z, true);
    for (var p : BlockPos.betweenClosed(target, target.offset(120, 0, 20)))
      h.getLevel().getChunkAt(p);
    var cannonPos = target.offset(-4, 0, -4);
    h.getLevel()
        .setBlockAndUpdate(
            cannonPos, com.simibubi.create.AllBlocks.SCHEMATICANNON.getDefaultState());
    h.getLevel()
        .setBlockAndUpdate(
            cannonPos.east(), net.minecraft.world.level.block.Blocks.BARREL.defaultBlockState());
    var barrel =
        (net.minecraft.world.level.block.entity.BarrelBlockEntity)
            h.getLevel().getBlockEntity(cannonPos.east());
    for (int left = shotCost - 1, slot = 0; left > 0; slot++) {
      int amount = Math.min(64, left);
      barrel.setItem(slot, TrackMaterial.ANDESITE.asStack().copyWithCount(amount));
      left -= amount;
    }
    var cannon =
        (com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity)
            h.getLevel().getBlockEntity(cannonPos);
    cannon.inventory.setStackInSlot(0, stack);
    cannon.remainingFuel = 100;
    cannon.replaceBlockEntities = true;
    for (int tick = 1; tick < 400; tick++)
      h.runAtTickTime(
          tick,
          () -> {
            cannon.tick();
            if (cannon.statusMsg.equals("ready"))
              cannon.state =
                  com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity.State
                      .RUNNING;
          });
    h.runAtTickTime(
        120,
        () -> {
          h.assertTrue(
              cannon.statusMsg.equals("missingBlock"), "Large shot must reject one-item shortage");
          h.assertTrue(
              RationalTrackBlock.getAnchor(h.getLevel(), target) == null,
              "Insufficient stock fired a partial curve");
          var live =
              (net.minecraft.world.level.block.entity.BarrelBlockEntity)
                  h.getLevel().getBlockEntity(cannonPos.east());
          int amount = 0;
          for (int i = 0; i < live.getContainerSize(); i++) amount += live.getItem(i).getCount();
          h.assertTrue(amount == shotCost - 1, "Simulated extraction consumed stock");
          live.setItem(26, TrackMaterial.ANDESITE.asStack().copyWithCount(2));
          live.setChanged();
          cannon.findInventories();
          cannon.state =
              com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity.State.RUNNING;
        });
    h.runAtTickTime(
        400,
        () -> {
          var copy = RationalTrackBlock.getAnchor(h.getLevel(), target);
          var peer = RationalTrackBlock.getAnchor(h.getLevel(), target.offset(120, 0, 20));
          h.assertTrue(
              copy != null
                  && peer != null
                  && copy.getConnections().containsKey(peer.getBlockPos())
                  && peer.getConnections().containsKey(target),
              "Delayed cannon lost curve endpoints: " + cannon.statusMsg);
          var live =
              (net.minecraft.world.level.block.entity.BarrelBlockEntity)
                  h.getLevel().getBlockEntity(cannonPos.east());
          h.assertTrue(
              live.isEmpty(), "Large curve and two node costs did not match actual consumption");
          for (int x = (target.getX() - 16) >> 4; x <= (target.getX() + 136) >> 4; x++)
            for (int z = (target.getZ() - 16) >> 4; z <= (target.getZ() + 36) >> 4; z++)
              h.getLevel().setChunkForced(x, z, false);
          h.succeed();
        });
  }
}
