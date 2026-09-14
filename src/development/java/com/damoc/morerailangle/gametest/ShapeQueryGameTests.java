/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.gametest;

import com.damoc.morerailangle.development.performance.BaselineBodyShapes;
import com.damoc.morerailangle.registry.MRAContent;
import com.damoc.morerailangle.track.*;
import com.simibubi.create.content.trains.track.TrackMaterial;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("morerailangle")
@PrefixGameTestTemplate(false)
public final class ShapeQueryGameTests {
  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "shapeParity",
      timeoutTicks = 2000)
  public static void shapeQueriesMatchBaselineAndLiveChanges(GameTestHelper h) {
    var level = h.getLevel();
    var materials = TrackStyleGameTests.materials();
    var player = h.makeMockPlayer(GameType.CREATIVE);
    int index = 0;
    for (var material : materials)
      for (var axis : RationalAxis.values()) {
        var pos = h.absolutePos(new BlockPos(-80 - index++ * 16, 80, -40));
        var state =
            MRAContent.RATIONAL_TRACK_ANCHOR
                .get()
                .defaultBlockState()
                .setValue(RationalTrackBlock.AXIS, axis);
        level.setBlockAndUpdate(pos, state);
        var be = RationalTrackBlock.getAnchor(level, pos);
        be.setBaseMaterial(material);
        compare(h, pos, CollisionContext.empty());
        var isolated = state.getShape(level, pos);
        h.assertTrue(isolated == state.getShape(level, pos), "Single shape was reconstructed");
        for (int sign : new int[] {-1, 1}) {
          var peer = axis.offset(pos, sign, pos.getY());
          level.setBlockAndUpdate(peer, state);
          RationalTrackBlock.getAnchor(level, peer).setBaseMaterial(material);
          RationalStraightLinks.connect(level, pos, peer, material);
          compare(h, pos, CollisionContext.empty());
        }
        var extended = state.getShape(level, pos);
        h.assertTrue(
            Shapes.joinIsNotEmpty(isolated, extended, BooleanOp.NOT_SAME),
            "Extension did not update shape");
        be.addLane(new TrackLane(1, 0), materials.getLast());
        be.addLane(
            TrackLane.of(axis == RationalAxis.X1_Z3 ? RationalAxis.X2_Z1 : RationalAxis.X1_Z3),
            materials.getLast());
        compare(h, pos, CollisionContext.empty());
        player.setPos(pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5);
        player.setShiftKeyDown(false);
        compare(h, pos, CollisionContext.of(player));
        player.setShiftKeyDown(true);
        compare(h, pos, CollisionContext.of(player));
        var mixed = state.getShape(level, pos);
        h.assertTrue(
            mixed == state.getShape(level, pos), "Union cache did not reuse current components");
        var saved = be.saveWithoutMetadata(level.registryAccess());
        be.loadWithComponents(saved, level.registryAccess());
        compare(h, pos, CollisionContext.empty());
        RationalStraightLinks.removeAll(level, be);
        compare(h, pos, CollisionContext.empty());
        be.setBaseMaterial(TrackMaterial.ANDESITE);
        compare(h, pos, CollisionContext.empty());
        for (var transform :
            List.of(
                new com.simibubi.create.content.contraptions.StructureTransform(
                    BlockPos.ZERO,
                    null,
                    net.minecraft.world.level.block.Rotation.NONE,
                    net.minecraft.world.level.block.Mirror.FRONT_BACK),
                new com.simibubi.create.content.contraptions.StructureTransform(
                    BlockPos.ZERO,
                    net.minecraft.core.Direction.Axis.Y,
                    net.minecraft.world.level.block.Rotation.CLOCKWISE_90,
                    net.minecraft.world.level.block.Mirror.NONE))) {
          var transformed = transform.apply(be.getBlockState());
          be.setBlockState(transformed);
          transform.apply(be);
          level.setBlockAndUpdate(pos, transformed);
          compare(h, pos, CollisionContext.empty());
        }
      }
    h.succeed();
  }

  private static void compare(GameTestHelper h, BlockPos pos, CollisionContext context) {
    var level = h.getLevel();
    var state = level.getBlockState(pos);
    for (boolean collision : new boolean[] {false, true}) {
      var expected = BaselineBodyShapes.bodyShape(level, pos, state, context, collision);
      var actual =
          collision
              ? state.getCollisionShape(level, pos, context)
              : state.getShape(level, pos, context);
      h.assertTrue(
          !Shapes.joinIsNotEmpty(expected, actual, BooleanOp.NOT_SAME),
          "Voxel occupancy changed at " + pos);
      h.assertTrue(
          expected.toAabbs().equals(actual.toAabbs()),
          "Box decomposition/particle sampling changed");
      if (!collision) {
        h.assertTrue(actual == state.getInteractionShape(level, pos), "Interaction path differs");
        h.assertTrue(actual == state.getVisualShape(level, pos, context), "Visual path differs");
      }
      for (int i = -6; i <= 6; i++)
        for (var delta : List.of(new Vec3(4, 0, 0), new Vec3(0, 0, 4), new Vec3(0, 2, 0))) {
          var center = Vec3.atBottomCenterOf(pos).add(i * .21, .125, i * .17);
          var a = center.subtract(delta);
          var b = center.add(delta);
          var oldHit = expected.clip(a, b, pos);
          var hit = actual.clip(a, b, pos);
          h.assertTrue((oldHit == null) == (hit == null), "Ray hit presence changed");
          if (hit != null)
            h.assertTrue(
                oldHit.getBlockPos().equals(hit.getBlockPos())
                    && oldHit.getDirection() == hit.getDirection()
                    && oldHit.getLocation().distanceToSqr(hit.getLocation()) < 1e-16
                    && oldHit.isInside() == hit.isInside(),
                "Ray hit changed");
        }
    }
  }
}
