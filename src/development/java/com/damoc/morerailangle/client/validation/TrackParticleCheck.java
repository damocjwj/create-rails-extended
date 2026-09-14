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
import com.damoc.morerailangle.gametest.TrackStyleGameTests;
import com.damoc.morerailangle.registry.MRAContent;
import com.damoc.morerailangle.track.*;
import com.simibubi.create.content.trains.track.*;
import java.util.Queue;
import net.createmod.catnip.data.Couple;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions;

/** Counts actual upstream particle-engine emissions in a disposable client world. */
@EventBusSubscriber(modid = "morerailangle_development", value = Dist.CLIENT)
public final class TrackParticleCheck {
  private static int stage, ticks, cases;
  private static final int REPEATS = 128;

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post event) {
    if (!Boolean.getBoolean("morerailangle.particleCheck") || stage < 0) return;
    Minecraft mc = Minecraft.getInstance();
    try {
      ClientValidationResult.checkInjectedFailure();
      if (stage == 0) {
        if (!(mc.screen instanceof TitleScreen)) return;
        stage = 1;
        mc.options.pauseOnLostFocus = false;
        String name = "MRA-particles-" + System.currentTimeMillis();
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
                new WorldOptions(16, false, false),
                registry ->
                    registry
                        .registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT)
                        .value()
                        .createWorldDimensions(),
                mc.screen);
        return;
      }
      if (mc.level == null || mc.player == null || mc.getOverlay() != null || ++ticks < 60) return;
      var extension = IClientBlockExtensions.of(MRAContent.RATIONAL_TRACK_ANCHOR.get());
      require(
          extension.getClass() == TrackBlock.RenderProperties.class,
          "Not native TrackBlock extensions");
      // Reflection is confined to this development fixture; production uses only the public event.
      var field = ParticleEngine.class.getDeclaredField("particlesToAdd");
      field.setAccessible(true);
      Queue<?> queue = (Queue<?>) field.get(mc.particleEngine);
      BlockPos base = mc.player.blockPosition().above(8);
      int materialIndex = 0;
      for (var material : TrackStyleGameTests.materials()) {
        BlockPos materialBase = base.offset(materialIndex++ * 16, 0, 0);
        int index = 0;
        for (var shape : new TrackShape[] {TrackShape.XO, TrackShape.PD}) {
          var state = material.getBlock().defaultBlockState().setValue(TrackBlock.SHAPE, shape);
          BlockPos pos = materialBase.above(index++ * 2);
          mc.level.setBlock(pos, state, 3);
          measure(mc, queue, pos, state, "stock/" + material.id + "/" + shape);
        }
        for (var axis : RationalAxis.values()) {
          BlockPos pos = materialBase.above(index++ * 2);
          var state =
              MRAContent.RATIONAL_TRACK_ANCHOR
                  .get()
                  .defaultBlockState()
                  .setValue(RationalTrackBlock.AXIS, axis)
                  .setValue(TrackBlock.HAS_BE, true);
          mc.level.setBlock(pos, state, 3);
          var anchor = RationalTrackBlock.getAnchor(mc.level, pos);
          require(anchor != null, "Missing fixture anchor");
          anchor.setBaseMaterial(material);
          measure(mc, queue, pos, state, material.id + "/" + axis + "/isolated");
          for (int sign : new int[] {-1, 1}) {
            BlockPos peer = axis.offset(pos, sign, pos.getY());
            mc.level.setBlock(peer, state, 3);
            RationalTrackBlock.getAnchor(mc.level, peer).setBaseMaterial(material);
            RationalStraightLinks.connect(mc.level, pos, peer, material);
            measure(mc, queue, pos, state, material.id + "/" + axis + "/extended-" + sign);
          }
          anchor.addLane(
              TrackLane.of(axis == RationalAxis.X2_Z1 ? RationalAxis.X1_Z2 : RationalAxis.X2_Z1),
              material);
          measure(mc, queue, pos, state, material.id + "/" + axis + "/crossing");
          Vec3 along = axis.unit(1);
          Vec3 across = new Vec3(-along.z, 0, along.x);
          BlockPos curvePeer = pos.offset(12, 0, 12);
          var curve =
              new BezierConnection(
                  Couple.create(pos, curvePeer),
                  Couple.create(
                      Vec3.atBottomCenterOf(pos).add(along.scale(.5)),
                      Vec3.atBottomCenterOf(curvePeer).add(across.scale(.5))),
                  Couple.create(along, across),
                  Couple.create(new Vec3(0, 1, 0), new Vec3(0, 1, 0)),
                  true,
                  false,
                  material);
          anchor.getConnections().put(curvePeer, curve);
          require(
              ((TrackBlock.RenderProperties) extension)
                  .getExtraPositions(mc.level, pos, state, 5)
                  .contains(curvePeer),
              "Native curve breaking overlay missing");
          measure(mc, queue, pos, state, material.id + "/" + axis + "/with-curve");
          // Test the packet ordering where the owner/BE has already been removed.
          anchor.getConnections().clear();
          mc.level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
          measure(mc, queue, pos, state, material.id + "/" + axis + "/after-removal");
        }
      }
      stage = -1;
      ClientValidationResult.finish(
          mc, "PASS: particle emissions: " + cases + " cases x " + REPEATS);
    } catch (Throwable error) {
      stage = -1;
      MoreRailAngle.LOGGER.error("PARTICLE CHECK failed", error);
      ClientValidationResult.finish(mc, "FAIL " + error);
    }
  }

  private static void measure(
      Minecraft mc, Queue<?> queue, BlockPos pos, BlockState state, String label) {
    int[] geometry = new int[2];
    state
        .getShape(mc.level, pos)
        .forAllBoxes(
            (x0, y0, z0, x1, y1, z1) -> {
              geometry[0]++;
              geometry[1] += samples(x1 - x0) * samples(y1 - y0) * samples(z1 - z0);
            });
    require(geometry[0] > 0, "Empty shape: " + label);
    var extension = IClientBlockExtensions.of(state);
    int total = 0;
    for (int i = 0; i < REPEATS; i++) {
      long seed = 8917L + i;
      queue.clear();
      mc.level.random.setSeed(seed);
      boolean handled = extension.addDestroyEffects(state, mc.level, pos, mc.particleEngine);
      require(handled, "Default particles not suppressed: " + label);
      int direct = queue.size();
      queue.clear();
      mc.level.random.setSeed(seed);
      mc.particleEngine.destroy(pos, state);
      require(queue.size() == direct, "Engine adds a second particle pass: " + label);
      total += queue.size();
    }
    queue.clear();
    double expected = (double) geometry[1] / geometry[0];
    double average = (double) total / REPEATS;
    if (extension instanceof com.simibubi.create.foundation.block.render.ReducedDestroyEffects) {
      require(
          Math.abs(average - expected) < Math.max(3, expected * .25), "Unexpected count: " + label);
    } else {
      // Railways owns FullShapeDestroyEffects for its native tracks. Do not impose Create's
      // random reduction formula on that separate upstream implementation.
      require(label.startsWith("stock/"), "Custom nodes did not use Create's reduction");
      MoreRailAngle.LOGGER.info(
          "PARTICLE CHECK native extension: {}", extension.getClass().getName());
    }
    MoreRailAngle.LOGGER.info(
        "PARTICLE CHECK {} boxes={} vanilla={} upstreamExpected={} actualMean={}",
        label,
        geometry[0],
        geometry[1],
        expected,
        average);
    cases++;
  }

  private static int samples(double length) {
    return Math.max(2, Mth.ceil(Math.min(1, length) * 4));
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new AssertionError(message);
  }
}
