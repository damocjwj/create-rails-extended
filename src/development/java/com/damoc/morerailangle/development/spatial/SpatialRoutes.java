/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.spatial;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.trains.track.*;
import java.util.*;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Fixed isolated fixture coordinates also identify analytic curves after NBT/client reconstruction.
 */
public final class SpatialRoutes {
  public static final int HEIGHT = 80;
  public static final int ROLL_Z = 160;
  public static final double RADIUS = 16;
  public static final double QUARTER_HANDLE = 4d / 3 * Math.tan(Math.PI / 8) * RADIUS;

  private SpatialRoutes() {}

  public record Site(BlockPos owner, Vec3 center, Direction tangent, Direction normal) {
    public Vec3 port(int direction) {
      return center.add(vector(tangent).scale(direction * .5));
    }
  }

  public record Fixture(List<Site> nodes, List<BezierConnection> curves) {}

  public static Fixture build(ServerLevel level, boolean roll) {
    if (!SpatialTrackContent.enabled()) throw new IllegalStateException("Use -PspatialTrackCheck");
    int z = roll ? ROLL_Z : 0;
    // Only these new-world arenas are edited, never an arbitrary user's selected area.
    for (int x = -16; x <= 248; x += 16)
      for (int dz = -16; dz <= 16; dz += 16) level.setChunkForced(x >> 4, (z + dz) >> 4, true);
    for (int x = -16; x <= 63; x++) {
      level.setBlockAndUpdate(
          new BlockPos(x, HEIGHT - 1, z), Blocks.SMOOTH_STONE.defaultBlockState());
      level.setBlockAndUpdate(
          new BlockPos(x, HEIGHT, z),
          AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, TrackShape.XO));
    }
    var nodes = new ArrayList<Site>();
    var curves = new ArrayList<BezierConnection>();
    Site start =
        new Site(
            new BlockPos(63, HEIGHT, z),
            new Vec3(63.5, HEIGHT, z + .5),
            Direction.EAST,
            Direction.UP);
    nodes.add(start);
    if (roll) {
      Site previous = start;
      for (int i = 0; i < 4; i++) {
        Direction normal =
            new Direction[] {Direction.NORTH, Direction.DOWN, Direction.SOUTH, Direction.UP}[i];
        int x = 96 + 33 * i;
        Site site =
            new Site(
                new BlockPos(x, HEIGHT, z),
                new Vec3(x + .5, HEIGHT, z + .5),
                Direction.EAST,
                normal);
        place(level, site);
        nodes.add(site);
        curves.add(connect(level, previous, 1, site, -1));
        previous = site;
      }
      for (int x = 196; x <= 240; x++) {
        level.setBlockAndUpdate(
            new BlockPos(x, HEIGHT, z),
            AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, TrackShape.XO));
      }
    } else {
      for (int y = 96; y <= 111; y++) {
        Site site =
            new Site(
                new BlockPos(79, y, z), new Vec3(80, y + .5, z + .5), Direction.UP, Direction.WEST);
        place(level, site);
        nodes.add(site);
      }
      curves.add(connect(level, start, 1, nodes.get(1), -1));
      Site lastWall = nodes.getLast();
      for (int x = 63; x >= 0; x--) {
        Site site =
            new Site(
                new BlockPos(x, 128, z),
                new Vec3(x + .5, 128, z + .5),
                Direction.WEST,
                Direction.DOWN);
        place(level, site);
        nodes.add(site);
      }
      curves.add(connect(level, lastWall, 1, nodes.get(17), -1));
    }
    for (Site site : nodes)
      TrackPropagator.onRailAdded(level, site.owner, level.getBlockState(site.owner));
    return new Fixture(List.copyOf(nodes), List.copyOf(curves));
  }

  private static void place(ServerLevel level, Site site) {
    level.setBlockAndUpdate(
        site.owner,
        SpatialTrackContent.TRACK
            .get()
            .defaultBlockState()
            .setValue(SpatialTrackBlock.TANGENT, site.tangent)
            .setValue(SpatialTrackBlock.NORMAL, site.normal));
    ((SpatialTrackEntity) level.getBlockEntity(site.owner)).setCenter(site.center);
  }

  private static BezierConnection connect(ServerLevel level, Site a, int signA, Site b, int signB) {
    for (var site : List.of(a, b)) {
      var state = level.getBlockState(site.owner);
      if (!state.getValue(TrackBlock.HAS_BE))
        level.setBlockAndUpdate(site.owner, state.setValue(TrackBlock.HAS_BE, true));
    }
    var curve =
        new BezierConnection(
            Couple.create(a.owner, b.owner),
            Couple.create(a.port(signA), b.port(signB)),
            Couple.create(vector(a.tangent).scale(signA), vector(b.tangent).scale(signB)),
            Couple.create(vector(a.normal), vector(b.normal)),
            true,
            false,
            TrackMaterial.ANDESITE);
    ((TrackBlockEntity) level.getBlockEntity(a.owner)).addConnection(curve);
    ((TrackBlockEntity) level.getBlockEntity(b.owner)).addConnection(curve.secondary());
    return curve;
  }

  public static boolean analyticQuarter(Vec3 start, Vec3 end, Vec3 axis1, Vec3 axis2) {
    if (!SpatialTrackContent.enabled()) return false;
    Vec3[][] pairs = {
      {new Vec3(64, 80, .5), new Vec3(80, 96, .5), new Vec3(1, 0, 0), new Vec3(0, -1, 0)},
      {new Vec3(80, 112, .5), new Vec3(64, 128, .5), new Vec3(0, 1, 0), new Vec3(1, 0, 0)}
    };
    for (Vec3[] pair : pairs) {
      if (close(start, pair[0])
          && close(end, pair[1])
          && close(axis1, pair[2])
          && close(axis2, pair[3])) return true;
      if (close(start, pair[1])
          && close(end, pair[0])
          && close(axis1, pair[3])
          && close(axis2, pair[2])) return true;
    }
    return false;
  }

  private static boolean close(Vec3 a, Vec3 b) {
    return a.distanceToSqr(b) < 1e-12;
  }

  private static Vec3 vector(Direction d) {
    return Vec3.atLowerCornerOf(d.getNormal());
  }
}
