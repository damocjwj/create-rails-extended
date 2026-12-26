/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

import com.damoc.morerailangle.track.RationalAxis;
import com.damoc.morerailangle.track.RationalStraightLinks;
import com.damoc.morerailangle.track.RationalTrackGeometry;
import com.damoc.morerailangle.track.SleeperLayout;
import com.damoc.morerailangle.track.TrackStyle;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import com.simibubi.create.content.trains.track.TrackMaterial;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import java.util.*;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Cached native model parts for an actual finite node, not a synthetic graph connection. */
public final class RationalTrackModel {
  private record Key(
      RationalAxis axis,
      TrackMaterial material,
      TrackStyle style,
      double start,
      double end,
      boolean connected) {}

  private record Part(PartialModel model, PoseStack.Pose pose, double along) {}

  private static final Map<Key, List<Part>> CACHE = new HashMap<>();
  private static final boolean PROFILE = Boolean.getBoolean("morerailangle.trackStyleCheck");
  private static long builds;
  private static long renderCalls, renderNanos;

  private RationalTrackModel() {}

  public static void clear() {
    CACHE.clear();
    builds = 0;
  }

  public static long buildCount() {
    return builds;
  }

  public static String renderStatistics() {
    return "rangeCalls="
        + renderCalls
        + ", meanRangeMicros="
        + (renderCalls == 0 ? 0 : renderNanos / renderCalls / 1000.0);
  }

  public static void registerModels(
      net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional event) {
    TrackModelParts.register(event);
  }

  /** One per rendered owner, shared by all material ranges and axes, never cached across frames. */
  public static final class Lighting {
    private final Map<net.minecraft.core.BlockPos, Integer> values = new HashMap<>();

    int at(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, int fallback) {
      return level == null
          ? fallback
          : values.computeIfAbsent(
              pos, p -> net.minecraft.client.renderer.LevelRenderer.getLightColor(level, p));
    }
  }

  public static void render(
      RationalAxis axis,
      TrackMaterial material,
      PoseStack pose,
      VertexConsumer buffer,
      int light,
      int alpha,
      net.minecraft.world.level.Level level,
      net.minecraft.core.BlockPos owner) {
    renderRange(
        axis,
        material,
        pose,
        buffer,
        light,
        alpha,
        level,
        owner,
        -RationalTrackGeometry.CORE_HALF_LENGTH,
        RationalTrackGeometry.CORE_HALF_LENGTH);
  }

  public static void renderRange(
      RationalAxis axis,
      TrackMaterial material,
      PoseStack pose,
      VertexConsumer buffer,
      int light,
      int alpha,
      net.minecraft.world.level.Level level,
      net.minecraft.core.BlockPos owner,
      double start,
      double end) {
    renderRange(
        axis, material, pose, buffer, light, alpha, level, owner, start, end, new Lighting());
  }

  public static void renderRange(
      RationalAxis axis,
      TrackMaterial material,
      PoseStack pose,
      VertexConsumer buffer,
      int light,
      int alpha,
      net.minecraft.world.level.Level level,
      net.minecraft.core.BlockPos owner,
      double start,
      double end,
      Lighting lighting) {
    long started = PROFILE ? System.nanoTime() : 0;
    boolean connected = level != null && RationalStraightLinks.mask(level, owner, axis) != 0;
    for (Part part :
        CACHE.computeIfAbsent(
            new Key(axis, material, TrackStyle.of(material), start, end, connected),
            RationalTrackModel::bake)) {
      var rendered =
          CachedBuffers.partial(part.model(), Blocks.AIR.defaultBlockState())
              .mulPose(part.pose().pose())
              .mulNormal(part.pose().normal());
      int localLight =
          lighting.at(
              level,
              net.minecraft.core.BlockPos.containing(
                  Vec3.atBottomCenterOf(owner).add(axis.unit(1).scale(part.along()))),
              light);
      rendered.color(255, 255, 255, alpha).light(localLight).renderInto(pose, buffer);
    }
    if (PROFILE) {
      renderCalls++;
      renderNanos += System.nanoTime() - started;
    }
  }

  public static void renderSpatialRange(
      net.minecraft.core.Direction normal,
      RationalAxis axis,
      TrackMaterial material,
      PoseStack pose,
      VertexConsumer buffer,
      int light,
      int alpha,
      net.minecraft.world.level.Level level,
      net.minecraft.core.BlockPos owner,
      double start,
      double end,
      Lighting lighting) {
    boolean connected =
        level != null
            && com.damoc.morerailangle.track.spatial.SpatialStraightLinks.mask(
                    level, owner, normal, axis)
                != 0;
    Vec3 center = com.damoc.morerailangle.track.spatial.SpatialPlane.faceCenter(owner, normal);
    Vec3 along =
        com.damoc.morerailangle.track.spatial.SpatialPlane.toWorldVector(normal, axis.unit(1));
    Vec3 out = Vec3.atLowerCornerOf(normal.getNormal()).scale(0.25);
    for (Part part :
        CACHE.computeIfAbsent(
            new Key(axis, material, TrackStyle.of(material), start, end, connected),
            RationalTrackModel::bake)) {
      var rendered =
          CachedBuffers.partial(part.model(), Blocks.AIR.defaultBlockState())
              .mulPose(part.pose().pose())
              .mulNormal(part.pose().normal());
      int localLight =
          lighting.at(
              level,
              net.minecraft.core.BlockPos.containing(
                  center.add(along.scale(part.along())).add(out)),
              light);
      rendered.color(255, 255, 255, alpha).light(localLight).renderInto(pose, buffer);
    }
  }

  private static List<Part> bake(Key key) {
    builds++;
    var parts = new ArrayList<Part>();
    var models = key.material().getModelHolder();
    int segments = (int) Math.ceil((key.end() - key.start()) / .6);
    double step = (key.end() - key.start()) / segments;
    if (!key.style().monorail())
      for (double position :
          SleeperLayout.positions(key.axis(), key.start(), key.end(), key.connected())) {
        PoseStack tie = base(key.axis());
        tie.translate(-0.5, 0, position - 0.25);
        parts.add(new Part(models.tie(), tie.last().copy(), position));
      }
    for (int i = 0; i < segments; i++) {
      if (key.style().monorail()) {
        for (var part : TrackModelParts.monorail()) {
          PoseStack beam = new PoseStack();
          beam.translate(.5, part.centerHeight(), .5);
          beam.mulPose(Axis.YP.rotation((float) Math.atan2(key.axis().dx(), key.axis().dz())));
          beam.translate(0, 0, key.start() + step * i);
          beam.scale(1, 1, (float) (step * 2));
          parts.add(new Part(part.model(), beam.last().copy(), key.start() + step * (i + .5)));
        }
        continue;
      }
      for (int side : new int[] {-1, 1}) {
        PoseStack rail = base(key.axis());
        rail.translate(side * key.style().railOffset(), 0, key.start() + step * i);
        // Create's native rail part spans exactly z=0..0.5. End faces share the graph port plane.
        rail.scale(1, 1, (float) (step * 2));
        // Create names sides by UP cross tangent: for local +Z, leftSegment belongs at +X.
        // Reversing these two models puts the polished rail-head edge on the outside.
        parts.add(
            new Part(
                side > 0 ? models.leftSegment() : models.rightSegment(),
                rail.last().copy(),
                key.start() + step * (i + .5)));
      }
    }
    return List.copyOf(parts);
  }

  private static PoseStack base(RationalAxis axis) {
    PoseStack pose = new PoseStack();
    pose.translate(0.5, 0.1875 - 0.12890625, 0.5);
    pose.mulPose(Axis.YP.rotation((float) Math.atan2(axis.dx(), axis.dz())));
    return pose;
  }
}
