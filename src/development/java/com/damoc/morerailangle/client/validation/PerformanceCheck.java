/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client.validation;

import com.damoc.morerailangle.MoreRailAngle;
import com.damoc.morerailangle.client.*;
import com.damoc.morerailangle.development.performance.*;
import com.damoc.morerailangle.gametest.TrackStyleGameTests;
import com.damoc.morerailangle.mixin.PlacementInfoAccessor;
import com.damoc.morerailangle.registry.MRAContent;
import com.damoc.morerailangle.track.*;
import com.simibubi.create.content.trains.track.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import jdk.jfr.Recording;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

/** Reproducible client workload and paired CPU counters; not an FPS benchmark. */
@EventBusSubscriber(modid = "morerailangle_development", value = Dist.CLIENT)
public final class PerformanceCheck {
  private static final String[] SCENES = {"empty", "sparse", "dense", "mixed"};
  private static int stage, ticks, scene, round, frames;
  private static CompletableFuture<?> pending;
  private static Recording recording;
  private static final List<Long> durations = new ArrayList<>();
  private static long calls, lights, builds, hits, misses, previousNanos;
  private static long reloadStarts;

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post event) {
    if (!Boolean.getBoolean("morerailangle.performanceCheck") || stage < 0) return;
    var mc = Minecraft.getInstance();
    try {
      ClientValidationResult.checkInjectedFailure();
      if (stage == 0) {
        if (!(mc.screen instanceof TitleScreen) || mc.getOverlay() != null) return;
        mc.options.pauseOnLostFocus = false;
        mc.options.guiScale().set(2);
        mc.options.enableVsync().set(false);
        mc.options.framerateLimit().set(120);
        org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1280, 720);
        recording = new Recording();
        recording.enable("jdk.ObjectAllocationSample").withStackTrace();
        recording.enable("jdk.ExecutionSample").withPeriod(java.time.Duration.ofMillis(20));
        recording.start();
        stage = 1;
        String name = "MRA-performance-" + System.currentTimeMillis();
        mc.createWorldOpenFlows()
            .createFreshLevel(
                name,
                new LevelSettings(
                    name,
                    GameType.CREATIVE,
                    false,
                    Difficulty.PEACEFUL,
                    true,
                    new GameRules(),
                    WorldDataConfiguration.DEFAULT),
                new WorldOptions(17, false, false),
                r ->
                    r.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT)
                        .value()
                        .createWorldDimensions(),
                mc.screen);
        return;
      }
      if (mc.level == null
          || mc.player == null
          || mc.getSingleplayerServer() == null
          || mc.getOverlay() != null) return;
      if (pending != null) {
        if (!pending.isDone()) return;
        pending.join();
        pending = null;
      }
      mc.player.getAbilities().flying = true;
      mc.player.setYRot(0);
      mc.player.setXRot(50);
      if (++ticks < 30) return;
      ticks = 0;
      if (stage == 1) {
        pending = mc.getSingleplayerServer().submit(() -> clearScene(mc));
        stage = 7;
      } else if (stage == 7) {
        pending = mc.getSingleplayerServer().submit(() -> setup(mc, scene));
        stage = 2;
      } else if (stage == 2) {
        pickMatrix(mc);
        round = 0;
        beginRenderRound();
        stage = 3;
      } else if (stage == 4) {
        PerformanceMetrics.rendering = false;
        if (++scene < SCENES.length) stage = 1;
        else {
          pending =
              mc.getSingleplayerServer()
                  .submit(
                      () -> {
                        plans(mc);
                        prepareAxisMatrix(mc);
                      });
          stage = 5;
        }
      } else if (stage == 5) {
        cacheMatrix(mc);
        axisMatrix(mc);
        PerformanceMetrics.save();
        recording.stop();
        recording.dump(Path.of(System.getProperty("morerailangle.performanceOutput") + ".jfr"));
        recording.close();
        recording = null;
        reloadStarts = PerformanceMetrics.modelClears;
        pending = mc.reloadResourcePacks();
        stage = 6;
      } else if (stage == 6) {
        if (PerformanceMetrics.modelClears <= reloadStarts)
          throw new AssertionError("Resource reload did not clear model cache");
        stage = -1;
        // Assert the real logout event releases cached references, not merely that clear() works.
        var sentinel = new TrackPlacement.PlacementInfo(TrackMaterial.ANDESITE);
        RationalPreviewCache.main = sentinel;
        RationalTrackPreview.CONNECTION.put(null, sentinel);
        mc.level.disconnect();
        mc.disconnect();
        if (RationalPreviewCache.main != null || RationalTrackPreview.CONNECTION.get(null) != null)
          throw new AssertionError("Logout retained preview state");
        ClientValidationResult.finish(
            mc,
            "PASS: paired picking; plan fees/spans/paving; preview invalidation; resource reload; logout; 4 scenes x 3 render rounds; JFR recorded");
      }
    } catch (Throwable error) {
      stage = -1;
      PerformanceMetrics.ACTIVE.remove();
      PerformanceMetrics.rendering = false;
      MoreRailAngle.LOGGER.error("PERFORMANCE CHECK FAILED", error);
      try {
        PerformanceMetrics.save();
      } catch (Exception ignored) {
      }
      if (recording != null) recording.close();
      ClientValidationResult.finish(mc, "FAIL: " + error);
    }
  }

  private static void clearScene(Minecraft mc) {
    var world = mc.getSingleplayerServer().overworld();
    // Scene teardown is not the workload: discarded rails must not leave hundreds of items
    // colliding with the next scene's tracks and polluting its allocation/CPU profile.
    world
        .getGameRules()
        .getRule(GameRules.RULE_DOBLOCKDROPS)
        .set(false, mc.getSingleplayerServer());
    for (var p : BlockPos.betweenClosed(-20, 81, -4, 24, 83, 36)) world.removeBlock(p, false);
  }

  private static void setup(Minecraft mc, int which) {
    var world = mc.getSingleplayerServer().overworld();
    for (var p : BlockPos.betweenClosed(-20, 80, -8, 24, 80, 36))
      world.setBlockAndUpdate(p, Blocks.SMOOTH_STONE.defaultBlockState());
    var materials = TrackStyleGameTests.materials();
    int count = which == 0 ? 0 : which == 1 ? 8 : 64;
    for (int i = 0; i < count; i++) {
      var a = new BlockPos(-12 + i % 8 * 4, 81, i / 8 * 4);
      var b = a.offset(2, 0, 1);
      var material = which == 3 ? materials.get(i % materials.size()) : TrackMaterial.ANDESITE;
      for (var pos : List.of(a, b)) {
        world.setBlockAndUpdate(
            pos,
            MRAContent.RATIONAL_TRACK_ANCHOR
                .get()
                .defaultBlockState()
                .setValue(RationalTrackBlock.AXIS, RationalAxis.X2_Z1));
        var node = RationalTrackBlock.getAnchor(world, pos);
        node.setBaseMaterial(material);
        if (which == 3) node.addLane(TrackLane.of(RationalAxis.X1_Z3), materials.getLast());
      }
      RationalStraightLinks.connect(world, a, b, material);
    }
    // A real wall for occlusion comparisons; also ensures empty-space rays have a stable stop.
    world.setBlockAndUpdate(new BlockPos(-10, 82, 0), Blocks.STONE.defaultBlockState());
    var player = world.getPlayerByUUID(mc.player.getUUID());
    var held = TrackMaterial.ANDESITE.asStack();
    if (which != 0)
      TrackBlockItem.select(world, new BlockPos(-12, 81, 0), RationalAxis.X2_Z1.unit(1), held);
    player.setItemInHand(InteractionHand.MAIN_HAND, held);
    player.getAbilities().flying = true;
    player.onUpdateAbilities();
    // Keep the floor within native block reach, so the fixed-target preview cache is exercised.
    player.teleportTo(.5, 82.8, -3.5);
  }

  private static void pickMatrix(Minecraft mc) {
    var pos = mc.player.position();
    float yaw = mc.player.getYRot(), pitch = mc.player.getXRot();
    var oldHit = mc.hitResult;
    int matched = 0;
    try {
      if (scene == 3) {
        var node = RationalTrackBlock.getAnchor(mc.level, new BlockPos(-12, 81, 0));
        if (node == null || node.lanes().size() != 2)
          throw new AssertionError("Mixed scene did not synchronize both axes");
        var other = RationalTrackBlock.getAnchor(mc.level, new BlockPos(-8, 81, 0));
        if (other == null
            || other.getBaseMaterial()
                != TrackStyleGameTests.materials().get(1 % TrackStyleGameTests.materials().size()))
          throw new AssertionError("Mixed scene did not synchronize material");
      }
      var target = new Vec3(-11.5, 81.125, .5);
      for (var axis : RationalAxis.values())
        for (int sign : new int[] {-1, 1})
          for (double offset : new double[] {.01, 1.5, 3.0}) {
            Vec3 eye = target.add(axis.unit(sign).scale(offset)).add(0, 2, 0);
            aim(mc, eye, target);
            HitResult occlusion = mc.player.pick(4.5, 1, false);
            mc.hitResult = occlusion;
            var before = BaselinePicking.pick(mc);
            mc.hitResult = occlusion;
            var after = RationalTrackPicking.pick(mc);
            equal(before, after);
            if (after != null && after.getType() == HitResult.Type.BLOCK) matched++;
            // Preserve nearer entity occlusion as well as the real wall and owner voxel hit.
            mc.hitResult = new EntityHitResult(mc.player, eye.lerp(target, .2));
            before = BaselinePicking.pick(mc);
            mc.hitResult = new EntityHitResult(mc.player, eye.lerp(target, .2));
            equal(before, RationalTrackPicking.pick(mc));
          }
      if (scene != 0 && matched == 0)
        throw new AssertionError("Picking fixture never hit its rails");
      aim(mc, target.add(0, 2, -1.5), target);
      for (int round = 0; round < 3; round++) {
        var before = new ArrayList<PerformanceMetrics.Sample>();
        var after = new ArrayList<PerformanceMetrics.Sample>();
        var hit = mc.player.pick(4.5, 1, false);
        for (int i = 0; i < 220; i++)
          for (int turn = 0; turn < 2; turn++) {
            boolean baseline = (i + turn) % 2 == 0;
            mc.hitResult = hit;
            PerformanceMetrics.start();
            if (baseline) BaselinePicking.pick(mc);
            else RationalTrackPicking.pick(mc);
            var sample = PerformanceMetrics.stop();
            if (i >= 20) (baseline ? before : after).add(sample);
          }
        PerformanceMetrics.row(SCENES[scene], "pick_baseline", round, before);
        PerformanceMetrics.row(SCENES[scene], "pick_current", round, after);
      }
      MoreRailAngle.LOGGER.info("PERFORMANCE picking {} matched={}", SCENES[scene], matched);
    } finally {
      mc.player.setPos(pos);
      mc.player.setYRot(yaw);
      mc.player.setXRot(pitch);
      mc.hitResult = oldHit;
    }
  }

  private static void aim(Minecraft mc, Vec3 eye, Vec3 target) {
    mc.player.setPos(eye.subtract(0, mc.player.getEyeHeight(), 0));
    var d = target.subtract(eye).normalize();
    mc.player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
    mc.player.setXRot((float) -Math.toDegrees(Math.asin(d.y)));
  }

  private static void cacheMatrix(Minecraft mc) {
    var axis = RationalAxis.values()[0];
    var start = axisPosition(0);
    var target = axis.offset(start, 3, start.getY());
    mc.level.setBlock(target.below(), Blocks.STONE.defaultBlockState(), 3);
    var stack = TrackMaterial.ANDESITE.asStack();
    stack.setCount(16);
    if (!TrackBlockItem.select(mc.level, start, axis.unit(1), stack))
      throw new AssertionError("Cache fixture cannot select origin");
    mc.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
    var centre = Vec3.atBottomCenterOf(target);
    aim(mc, centre.subtract(axis.unit(1).scale(2)).add(0, 2, 0), centre);
    mc.hitResult = new BlockHitResult(centre, Direction.UP, target.below(), false);
    RationalTrackPreview.clearConnection();
    TrackPlacement.clientTick();
    var first = RationalPreviewCache.main;
    if (first == null) throw new AssertionError("Cache fixture did not create preview");
    TrackPlacement.clientTick();
    if (first != RationalPreviewCache.main)
      throw new AssertionError("Fixed target rebuilt preview");
    stack.setCount(15);
    TrackPlacement.clientTick();
    if (first == RationalPreviewCache.main)
      throw new AssertionError("Inventory change reused preview");
    first = RationalPreviewCache.main;
    mc.options.keySprint.setDown(true);
    TrackPlacement.clientTick();
    if (first == RationalPreviewCache.main) throw new AssertionError("Ctrl change reused preview");
    mc.options.keySprint.setDown(false);
    TrackPlacement.clientTick();
    first = RationalPreviewCache.main;
    var peer = axis.offset(start, 1, start.getY());
    var peerState = mc.level.getBlockState(peer);
    var peerData = mc.level.getBlockEntity(peer).saveWithoutMetadata(mc.level.registryAccess());
    mc.level.removeBlock(peer, false);
    TrackPlacement.clientTick();
    if (first == RationalPreviewCache.main)
      throw new AssertionError("Neighbor removal reused preview");
    // Restore the client-only mutation before the physical-axis comparison.
    mc.level.setBlock(peer, peerState, 3);
    mc.level.getBlockEntity(peer).loadWithComponents(peerData, mc.level.registryAccess());
    TrackPlacement.clientTick();
    first = RationalPreviewCache.main;
    mc.hitResult =
        new BlockHitResult(
            centre.add(axis.vector()),
            Direction.UP,
            axis.offset(target.below(), 1, target.getY() - 1),
            false);
    TrackPlacement.clientTick();
    if (first == RationalPreviewCache.main)
      throw new AssertionError("Target change reused preview");
    stack.remove(com.simibubi.create.AllDataComponents.TRACK_CONNECTING_FROM);
    TrackPlacement.clientTick();
    if (RationalPreviewCache.main != null)
      throw new AssertionError("Cleared selection retained preview");
    MoreRailAngle.LOGGER.info("PERFORMANCE cache reuse/inventory/Ctrl/world change/clear matched");
  }

  private static BlockPos axisPosition(int i) {
    return new BlockPos(-36 + i % 4 * 12, 81, -48 + i / 4 * 12);
  }

  private static void prepareAxisMatrix(Minecraft mc) {
    var world = mc.getSingleplayerServer().overworld();
    var materials = TrackStyleGameTests.materials();
    for (int i = 0; i < RationalAxis.values().length; i++) {
      var axis = RationalAxis.values()[i];
      var a = axisPosition(i);
      var b = axis.offset(a, 1, a.getY());
      for (var p : List.of(a, b)) {
        world.setBlockAndUpdate(p.below(), Blocks.STONE.defaultBlockState());
        world.setBlockAndUpdate(
            p,
            MRAContent.RATIONAL_TRACK_ANCHOR
                .get()
                .defaultBlockState()
                .setValue(RationalTrackBlock.AXIS, axis));
        RationalTrackBlock.getAnchor(world, p).setBaseMaterial(materials.get(i % materials.size()));
      }
      RationalStraightLinks.connect(world, a, b, materials.get(i % materials.size()));
    }
    world.getPlayerByUUID(mc.player.getUUID()).teleportTo(-12, 87, -24);
  }

  private static void axisMatrix(Minecraft mc) {
    int hits = 0;
    for (int i = 0; i < RationalAxis.values().length; i++) {
      var pos = axisPosition(i);
      var axis = RationalAxis.values()[i];
      if (!(mc.level.getBlockEntity(pos) instanceof RationalTrackBlockEntity))
        throw new AssertionError("Axis matrix not synchronized: " + pos);
      for (int sign : new int[] {-1, 1})
        for (double along : new double[] {0, .49, 1, axis.length() / 2})
          for (double side : new double[] {0, .5, 1.2}) {
            var target =
                Vec3.atBottomCenterOf(pos)
                    .add(axis.unit(sign).scale(along))
                    .add(axis.unit(1).z * side, .12, -axis.unit(1).x * side);
            aim(mc, target.add(0, 2.2, -.3), target);
            var occlusion = mc.player.pick(4.5, 1, false);
            mc.hitResult = occlusion;
            var before = BaselinePicking.pick(mc);
            mc.hitResult = occlusion;
            var after = RationalTrackPicking.pick(mc);
            equal(before, after);
            if (after != null && after.getType() == HitResult.Type.BLOCK) hits++;
          }
    }
    int loaded = mc.level.getChunkSource().getLoadedChunksCount();
    var far = new Vec3(-1000000.5, 81, -1000000.5);
    aim(mc, far.add(0, 2, 0), far);
    var miss = mc.player.pick(4.5, 1, false);
    mc.hitResult = miss;
    var before = BaselinePicking.pick(mc);
    mc.hitResult = miss;
    equal(before, RationalTrackPicking.pick(mc));
    if (loaded != mc.level.getChunkSource().getLoadedChunksCount())
      throw new AssertionError("Picking loaded a chunk");
    if (hits == 0) throw new AssertionError("Axis matrix missed all nodes");
    MoreRailAngle.LOGGER.info(
        "PERFORMANCE all physical axes/styles/joints matched; valid hits={}", hits);
  }

  private static void equal(BlockHitResult a, BlockHitResult b) {
    if (a == null && b == null) return;
    if (a == null
        || b == null
        || a.getType() != b.getType()
        || !a.getBlockPos().equals(b.getBlockPos())
        || a.getDirection() != b.getDirection()
        || a.getLocation().distanceToSqr(b.getLocation()) > 1e-12)
      throw new AssertionError("Picking differs: " + describe(a) + " / " + describe(b));
  }

  private static String describe(BlockHitResult h) {
    return h == null ? "null" : h.getType() + " " + h.getBlockPos() + " " + h.getLocation();
  }

  private static void beginRenderRound() {
    frames = 0;
    durations.clear();
    RationalTrackModel.clear();
    PerformanceMetrics.rendering = true;
    previousNanos = PerformanceMetrics.rangeNanos;
    calls = PerformanceMetrics.rangeCalls;
    lights = PerformanceMetrics.lightQueries;
    builds = RationalTrackModel.buildCount();
    hits = PerformanceMetrics.cacheHits;
    misses = PerformanceMetrics.cacheMisses;
  }

  @SubscribeEvent
  public static void frame(RenderFrameEvent.Post event) {
    if (stage != 3 || !Boolean.getBoolean("morerailangle.performanceCheck")) return;
    long elapsed = PerformanceMetrics.rangeNanos - previousNanos;
    previousNanos = PerformanceMetrics.rangeNanos;
    if (++frames > 40) durations.add(elapsed);
    if (frames == 50 && round == 0) {
      var mc = Minecraft.getInstance();
      net.minecraft.client.Screenshot.grab(
          mc.gameDirectory,
          "mra-performance-" + SCENES[scene] + ".png",
          mc.getMainRenderTarget(),
          c -> {});
    }
    if (frames == 1)
      MoreRailAngle.LOGGER.info(
          "PERFORMANCE cold {} round={} rangeNs={} builds={}",
          SCENES[scene],
          round,
          elapsed,
          RationalTrackModel.buildCount());
    if (frames < 160) return;
    durations.sort(Long::compare);
    PerformanceMetrics.RENDER_ROWS.add(
        SCENES[scene]
            + ","
            + round
            + ","
            + frames
            + ","
            + durations.get(durations.size() / 2)
            + ","
            + durations.get((int) (durations.size() * .95))
            + ","
            + (PerformanceMetrics.rangeCalls - calls)
            + ","
            + (PerformanceMetrics.lightQueries - lights)
            + ","
            + (RationalTrackModel.buildCount() - builds)
            + ","
            + (PerformanceMetrics.cacheHits - hits)
            + ","
            + (PerformanceMetrics.cacheMisses - misses));
    if (++round == 3) {
      PerformanceMetrics.rendering = false;
      stage = 4;
    } else beginRenderRound();
  }

  private static void plans(Minecraft mc) {
    var world = mc.getSingleplayerServer().overworld();
    var player = world.getPlayerByUUID(mc.player.getUUID());
    int n = 0;
    for (var axis : List.of(RationalAxis.X2_Z1, RationalAxis.X1_Z6))
      for (int length : new int[] {2, 12}) {
        if (axis == RationalAxis.X1_Z6 && length == 12) continue;
        var origin = new BlockPos(4000 + n++ * 256, 81, 4000);
        var destination = axis.offset(origin, length, origin.getY());
        for (int x = (Math.min(origin.getX(), destination.getX()) - 8) >> 4;
            x <= (Math.max(origin.getX(), destination.getX()) + 8) >> 4;
            x++)
          for (int z = (Math.min(origin.getZ(), destination.getZ()) - 8) >> 4;
              z <= (Math.max(origin.getZ(), destination.getZ()) + 8) >> 4;
              z++) world.getChunk(x, z);
        world.setBlockAndUpdate(
            origin,
            MRAContent.RATIONAL_TRACK_ANCHOR
                .get()
                .defaultBlockState()
                .setValue(RationalTrackBlock.AXIS, axis));
        var stack = TrackMaterial.ANDESITE.asStack();
        if (!TrackBlockItem.select(world, origin, axis.unit(1), stack))
          throw new AssertionError("Cannot select benchmark origin " + axis);
        TrackPlacement.cached = null;
        var info =
            TrackPlacement.tryConnect(
                world,
                player,
                axis.offset(origin, length, 81),
                MRAContent.RATIONAL_TRACK_ANCHOR
                    .get()
                    .defaultBlockState()
                    .setValue(RationalTrackBlock.AXIS, axis),
                stack,
                false,
                true);
        if (!((PlacementInfoAccessor) (Object) info).morerailangle$isValid())
          throw new AssertionError(
              "Invalid benchmark straight "
                  + axis
                  + "/"
                  + length
                  + ": "
                  + ((PlacementInfoAccessor) (Object) info).morerailangle$getMessage());
        PlanComparisons.restoreStraightStart(world, info);
        PlanComparisons.measure(world, info, "straight_" + axis + "_" + length);
      }
    for (boolean smooth : new boolean[] {false, true}) {
      var origin = new BlockPos(5000 + (smooth ? 256 : 0), 81, 4000);
      for (int x = (origin.getX() - 16) >> 4; x <= (origin.getX() + 32) >> 4; x++)
        for (int z = (origin.getZ() - 16) >> 4; z <= (origin.getZ() + 32) >> 4; z++)
          world.getChunk(x, z);
      var state =
          MRAContent.RATIONAL_TRACK_ANCHOR
              .get()
              .defaultBlockState()
              .setValue(RationalTrackBlock.AXIS, RationalAxis.X2_Z1);
      world.setBlockAndUpdate(origin, state);
      var stack = TrackMaterial.ANDESITE.asStack();
      if (!TrackBlockItem.select(world, origin, RationalAxis.X2_Z1.unit(1), stack))
        throw new AssertionError("Cannot select turn benchmark");
      TrackPlacement.cached = null;
      var info =
          TrackPlacement.tryConnect(
              world,
              player,
              origin.offset(10, 0, 20),
              com.simibubi.create.AllBlocks.TRACK
                  .getDefaultState()
                  .setValue(TrackBlock.SHAPE, TrackShape.ZO),
              stack,
              false,
              smooth);
      var access = (PlacementInfoAccessor) (Object) info;
      if (!access.morerailangle$isValid() || access.morerailangle$getCurve() == null)
        throw new AssertionError("Invalid turn benchmark: " + access.morerailangle$getMessage());
      for (boolean first : new boolean[] {true, false}) {
        var pos = first ? access.morerailangle$getPos1() : access.morerailangle$getPos2();
        var direction = first ? access.morerailangle$getAxis1() : access.morerailangle$getAxis2();
        int extent =
            first ? access.morerailangle$getEnd1Extent() : access.morerailangle$getEnd2Extent();
        for (int i = 0; i <= extent; i++)
          world.removeBlock(pos.offset(BlockPos.containing(direction.scale(i))), false);
      }
      world.setBlockAndUpdate(origin, state);
      PlanComparisons.measure(world, info, "turn_smooth_" + smooth);
    }
  }
}
