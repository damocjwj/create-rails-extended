/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.spatial;

import com.damoc.morerailangle.registry.MRAContent;
import com.damoc.morerailangle.track.spatial.SpatialPlane;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlock;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlockEntity;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackPropagator;
import com.simibubi.create.content.trains.track.TrackShape;
import java.util.ArrayList;
import java.util.List;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Builds isolated climb and barrel-roll test arenas using real production SpatialTrackBlocks. */
public final class SpatialRoutes {
  public static final int HEIGHT = 80;
  public static final int ROLL_Z = 160;
  public static final double RADIUS = 16;

  private SpatialRoutes() {}

  public record Site(BlockPos owner, Vec3 center, Vec3 tangent, Direction normal) {
    public Vec3 port(int direction) {
      return center.add(tangent.normalize().scale(direction * 0.5));
    }
  }

  public record Fixture(List<Site> nodes, List<BezierConnection> curves) {}

  public static Fixture build(ServerLevel level, boolean roll) {
    return build(level, roll, BlockPos.ZERO);
  }

  public static Fixture build(ServerLevel level, boolean roll, BlockPos origin) {
    int ox = origin.getX();
    int oy = origin.getY();
    int z = origin.getZ() + (roll ? ROLL_Z : 0);
    int baseHeight = oy + HEIGHT;
    for (int cx = (ox - 16) >> 4; cx <= (ox + 248) >> 4; cx++) {
      for (int cz = (z - 16) >> 4; cz <= (z + 16) >> 4; cz++) {
        level.setChunkForced(cx, cz, true);
      }
    }
    for (int x = ox - 16; x <= ox + 63; x++) {
      level.setBlockAndUpdate(
          new BlockPos(x, baseHeight - 1, z), Blocks.SMOOTH_STONE.defaultBlockState());
      level.setBlockAndUpdate(
          new BlockPos(x, baseHeight, z),
          AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, TrackShape.XO));
    }
    var nodes = new ArrayList<Site>();
    var curves = new ArrayList<BezierConnection>();
    BlockPos startPos = new BlockPos(ox + 63, baseHeight, z);
    Site start =
        new Site(
            startPos,
            SpatialPlane.faceCenter(startPos, Direction.UP),
            new Vec3(1, 0, 0),
            Direction.UP);
    nodes.add(start);
    if (roll) {
      Site previous = start;
      Direction[] normals = {Direction.NORTH, Direction.DOWN, Direction.SOUTH, Direction.UP};
      for (int i = 0; i < 4; i++) {
        Direction normal = normals[i];
        int x = ox + 96 + 33 * i;
        BlockPos pos = new BlockPos(x, baseHeight, z);
        if (normal == Direction.UP) {
          for (int rx = x; rx <= ox + 240; rx++) {
            level.setBlockAndUpdate(
                new BlockPos(rx, baseHeight - 1, z), Blocks.SMOOTH_STONE.defaultBlockState());
            level.setBlockAndUpdate(
                new BlockPos(rx, baseHeight, z),
                AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, TrackShape.XO));
          }
          Site site =
              new Site(
                  pos, SpatialPlane.faceCenter(pos, Direction.UP), new Vec3(1, 0, 0), Direction.UP);
          nodes.add(site);
          curves.add(connect(level, previous, 1, site, -1));
          previous = site;
        } else {
          BlockPos support = pos.relative(normal.getOpposite());
          level.setBlockAndUpdate(support, Blocks.SMOOTH_STONE.defaultBlockState());
          Site site =
              new Site(
                  pos,
                  SpatialPlane.faceCenter(pos, normal),
                  SpatialPlane.toWorldVector(normal, TrackShape.XO.getAxes().getFirst()),
                  normal);
          place(level, site, TrackShape.XO);
          nodes.add(site);
          curves.add(connect(level, previous, 1, site, -1));
          previous = site;
        }
      }
    } else {
      for (int y = oy + 96; y <= oy + 111; y++) {
        BlockPos pos = new BlockPos(ox + 79, y, z);
        level.setBlockAndUpdate(pos.east(), Blocks.SMOOTH_STONE.defaultBlockState());
        Site site =
            new Site(
                pos,
                SpatialPlane.faceCenter(pos, Direction.WEST),
                new Vec3(0, 1, 0),
                Direction.WEST);
        place(level, site, TrackShape.ZO);
        nodes.add(site);
      }
      curves.add(connect(level, start, 1, nodes.get(1), -1));
      Site lastWall = nodes.getLast();
      for (int x = ox + 63; x >= ox; x--) {
        BlockPos pos = new BlockPos(x, oy + 127, z);
        level.setBlockAndUpdate(pos.above(), Blocks.SMOOTH_STONE.defaultBlockState());
        Site site =
            new Site(
                pos,
                SpatialPlane.faceCenter(pos, Direction.DOWN),
                new Vec3(-1, 0, 0),
                Direction.DOWN);
        place(level, site, TrackShape.XO);
        nodes.add(site);
      }
      curves.add(connect(level, lastWall, 1, nodes.get(17), -1));
    }
    for (Site site : nodes) {
      TrackPropagator.onRailAdded(level, site.owner, level.getBlockState(site.owner));
    }
    return new Fixture(List.copyOf(nodes), List.copyOf(curves));
  }

  private static void place(ServerLevel level, Site site, TrackShape shape) {
    level.setBlockAndUpdate(
        site.owner,
        MRAContent.SPATIAL_TRACK_ANCHOR
            .get()
            .defaultBlockState()
            .setValue(SpatialTrackBlock.NORMAL, site.normal)
            .setValue(TrackBlock.SHAPE, shape)
            .setValue(TrackBlock.HAS_BE, true));
    if (level.getBlockEntity(site.owner) instanceof SpatialTrackBlockEntity sbe) {
      sbe.setBaseMaterial(TrackMaterial.ANDESITE);
    }
  }

  private static BezierConnection connect(ServerLevel level, Site a, int signA, Site b, int signB) {
    for (var site : List.of(a, b)) {
      var state = level.getBlockState(site.owner);
      if (!state.getValue(TrackBlock.HAS_BE)) {
        level.setBlockAndUpdate(site.owner, state.setValue(TrackBlock.HAS_BE, true));
      }
    }
    var curve =
        new BezierConnection(
            Couple.create(a.owner, b.owner),
            Couple.create(a.port(signA), b.port(signB)),
            Couple.create(a.tangent.scale(signA), b.tangent.scale(signB)),
            Couple.create(
                Vec3.atLowerCornerOf(a.normal.getNormal()),
                Vec3.atLowerCornerOf(b.normal.getNormal())),
            true,
            false,
            TrackMaterial.ANDESITE);
    ((TrackBlockEntity) level.getBlockEntity(a.owner)).addConnection(curve);
    ((TrackBlockEntity) level.getBlockEntity(b.owner)).addConnection(curve.secondary());
    return curve;
  }
}
