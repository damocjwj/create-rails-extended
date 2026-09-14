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
import com.damoc.morerailangle.development.performance.*;
import com.damoc.morerailangle.gametest.TrackStyleGameTests;
import com.damoc.morerailangle.registry.MRAContent;
import com.damoc.morerailangle.track.*;
import com.simibubi.create.content.trains.track.TrackMaterial;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import jdk.jfr.Recording;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

/** Real camera/ray/frame workload; no repeated synthetic shape queries inside measured frames. */
@EventBusSubscriber(modid = "morerailangle_development", value = Dist.CLIENT)
public final class ShapeSweepCheck {
  private static final String[] SCENES = {"empty", "isolated", "extended", "mixed"};
  private static final BlockPos CENTER = new BlockPos(0, 81, 1);
  private static int stage, ticks, scene, hand, round, frame, hits;
  private static long lastFrame, lastCalls, lastNanos, lastBuilds, lastMerges;
  private static CompletableFuture<?> pending;
  private static Recording recording;
  private static final List<String> rows = new ArrayList<>();
  private static final List<Long> frameTimes = new ArrayList<>(), queryTimes = new ArrayList<>();
  private static long calls, builds, merges;

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post event) {
    if (!Boolean.getBoolean("morerailangle.shapeCheck") || stage < 0) return;
    var mc = Minecraft.getInstance();
    try {
      ClientValidationResult.checkInjectedFailure();
      if (stage == 0) {
        if (!(mc.screen instanceof TitleScreen) || mc.getOverlay() != null) return;
        mc.options.pauseOnLostFocus = false;
        mc.options.enableVsync().set(false);
        mc.options.framerateLimit().set(120);
        mc.options.guiScale().set(2);
        mc.options.renderDistance().set(2);
        mc.options.simulationDistance().set(2);
        mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
        org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1280, 720);
        String name = "MRA-shape-sweep-" + System.currentTimeMillis();
        stage = 1;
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
        rows.add(
            "scene,hand,round,phase,frames,hits,frameMedianNs,frameP95Ns,shapeFrameMedianNs,shapeFrameP95Ns,queries,builds,merges");
        return;
      }
      if (mc.level == null || mc.player == null || mc.getOverlay() != null || stage == 3) return;
      if (pending != null) {
        if (!pending.isDone()) return;
        pending.join();
        pending = null;
      }
      if (++ticks < 30) return;
      ticks = 0;
      if (stage == 1) {
        pending = mc.getSingleplayerServer().submit(() -> setup(mc));
        stage = 2;
      } else if (stage == 2) {
        if (scene > 0 && !(mc.level.getBlockEntity(CENTER) instanceof RationalTrackBlockEntity))
          throw new AssertionError("Scene did not reach client");
        if (scene == 3) {
          var be = RationalTrackBlock.getAnchor(mc.level, CENTER);
          if (be.lanes().size() != 3) throw new AssertionError("Mixed lanes not synchronized");
        }
        if ((hand == 0) != mc.player.getMainHandItem().isEmpty())
          throw new AssertionError("Hand not synchronized");
        if (recording == null) {
          recording = new Recording();
          recording.enable("jdk.ObjectAllocationSample").withStackTrace();
          recording.enable("jdk.ExecutionSample").withPeriod(java.time.Duration.ofMillis(10));
          recording.start();
        }
        round = 0;
        beginRound();
      } else if (stage == 4) {
        var output = System.getProperty("morerailangle.shapeOutput");
        recording.stop();
        recording.dump(Path.of(output + ".jfr"));
        recording.close();
        recording = null;
        Files.write(Path.of(output + ".csv"), rows);
        stage = -1;
        ClientValidationResult.finish(
            mc,
            "PASS: shape sweep 4 scenes x 2 hands x 3 rounds; baseline="
                + Boolean.getBoolean("morerailangle.shapeBaseline"));
      }
    } catch (Throwable e) {
      fail(mc, e);
    }
  }

  private static void setup(Minecraft mc) {
    var world = mc.getSingleplayerServer().overworld();
    world.getGameRules().getRule(GameRules.RULE_DOBLOCKDROPS).set(false, world.getServer());
    for (var pos : BlockPos.betweenClosed(-10, 81, -8, 10, 83, 10)) world.removeBlock(pos, false);
    for (var pos : BlockPos.betweenClosed(-10, 80, -8, 10, 80, 10))
      world.setBlockAndUpdate(pos, Blocks.SMOOTH_STONE.defaultBlockState());
    if (scene > 0) {
      var axis = scene == 1 ? RationalAxis.X2_Z1 : RationalAxis.X4_Z3;
      var state =
          MRAContent.RATIONAL_TRACK_ANCHOR
              .get()
              .defaultBlockState()
              .setValue(RationalTrackBlock.AXIS, axis);
      world.setBlockAndUpdate(CENTER, state);
      var be = RationalTrackBlock.getAnchor(world, CENTER);
      be.setBaseMaterial(TrackMaterial.ANDESITE);
      if (scene > 1)
        for (int sign : new int[] {-1, 1}) {
          var pos = axis.offset(CENTER, sign, CENTER.getY());
          world.setBlockAndUpdate(pos, state);
          RationalStraightLinks.connect(world, CENTER, pos, TrackMaterial.ANDESITE);
        }
      if (scene == 3) {
        var materials = TrackStyleGameTests.materials();
        var material = materials.size() > 1 ? materials.get(1) : TrackMaterial.ANDESITE;
        be.addLane(TrackLane.of(RationalAxis.X1_Z6), material);
        be.addLane(new TrackLane(1, 0), TrackMaterial.ANDESITE);
      }
    }
    var player = world.getPlayerByUUID(mc.player.getUUID());
    player.getAbilities().flying = true;
    player.onUpdateAbilities();
    player.teleportTo(.5, 82, -1.5);
    player.setItemInHand(
        InteractionHand.MAIN_HAND, hand == 0 ? ItemStack.EMPTY : TrackMaterial.ANDESITE.asStack());
    player.getInventory().setChanged();
    player.containerMenu.broadcastChanges();
  }

  private static void beginRound() throws Exception {
    ShapeQueryMetrics.owner = null;
    clearCache(RationalTrackBlock.class, "INTERACTION_SHAPES");
    clearCache(BaselineBodyShapes.class, "INTERACTION_SHAPES");
    clearCache(Class.forName("com.damoc.morerailangle.track.TrackShapeUnion"), "CACHE");
    ShapeQueryMetrics.reset();
    lastCalls = lastNanos = lastBuilds = lastMerges = 0;
    frame = 0;
    lastFrame = 0;
    resetSamples();
    ShapeQueryMetrics.owner = Thread.currentThread();
    stage = 3;
  }

  private static void clearCache(Class<?> type, String name) throws Exception {
    var field = type.getDeclaredField(name);
    field.setAccessible(true);
    var cache = field.get(null);
    if (cache instanceof Map<?, ?> map) map.clear();
    else ((com.google.common.cache.Cache<?, ?>) cache).invalidateAll();
  }

  @SubscribeEvent
  public static void beforeFrame(RenderFrameEvent.Pre event) {
    if (stage != 3 || !Boolean.getBoolean("morerailangle.shapeCheck")) return;
    var player = Minecraft.getInstance().player;
    player.setYRot((float) (Math.sin(frame * Math.PI * 2 / 60) * 36));
    player.setXRot(49);
  }

  @SubscribeEvent
  public static void afterFrame(RenderFrameEvent.Post event) {
    if (stage != 3 || !Boolean.getBoolean("morerailangle.shapeCheck")) return;
    var mc = Minecraft.getInstance();
    try {
      long now = System.nanoTime();
      if (lastFrame != 0) frameTimes.add(now - lastFrame);
      lastFrame = now;
      queryTimes.add(ShapeQueryMetrics.nanos - lastNanos);
      calls += ShapeQueryMetrics.calls - lastCalls;
      builds += ShapeQueryMetrics.builds - lastBuilds;
      merges += ShapeQueryMetrics.merges - lastMerges;
      lastNanos = ShapeQueryMetrics.nanos;
      lastCalls = ShapeQueryMetrics.calls;
      lastBuilds = ShapeQueryMetrics.builds;
      lastMerges = ShapeQueryMetrics.merges;
      if (mc.hitResult instanceof BlockHitResult hit
          && mc.level.getBlockState(hit.getBlockPos()).getBlock() instanceof RationalTrackBlock)
        hits++;
      frame++;
      if (frame == 60) {
        saveRow("cold");
        resetSamples();
      }
      if (frame < 240) return;
      if (scene > 0 && (hits < 10 || calls == 0))
        throw new AssertionError(
            "Camera missed track workload: " + SCENES[scene] + "/" + hand + " hits=" + hits);
      saveRow("warm");
      ShapeQueryMetrics.owner = null;
      if (++round < 3) beginRound();
      else if (++hand < 2) stage = 1;
      else {
        hand = 0;
        stage = ++scene < SCENES.length ? 1 : 4;
      }
    } catch (Throwable e) {
      fail(mc, e);
    }
  }

  private static void saveRow(String phase) {
    var row =
        SCENES[scene]
            + ","
            + hand
            + ","
            + round
            + ","
            + phase
            + ","
            + queryTimes.size()
            + ","
            + hits
            + ","
            + percentile(frameTimes, .5)
            + ","
            + percentile(frameTimes, .95)
            + ","
            + percentile(queryTimes, .5)
            + ","
            + percentile(queryTimes, .95)
            + ","
            + calls
            + ","
            + builds
            + ","
            + merges;
    rows.add(row);
    MoreRailAngle.LOGGER.info("SHAPE SWEEP {}", row);
  }

  private static long percentile(List<Long> values, double p) {
    var sorted = new ArrayList<>(values);
    sorted.sort(Long::compare);
    return sorted.isEmpty()
        ? 0
        : sorted.get(Math.min(sorted.size() - 1, (int) (sorted.size() * p)));
  }

  private static void resetSamples() {
    frameTimes.clear();
    queryTimes.clear();
    hits = 0;
    calls = builds = merges = 0;
  }

  private static void fail(Minecraft mc, Throwable e) {
    stage = -1;
    ShapeQueryMetrics.owner = null;
    if (recording != null) {
      recording.close();
      recording = null;
    }
    MoreRailAngle.LOGGER.error("SHAPE SWEEP failed", e);
    ClientValidationResult.finish(mc, "FAIL: " + e);
  }
}
