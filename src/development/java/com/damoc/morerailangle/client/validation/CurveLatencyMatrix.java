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
import com.damoc.morerailangle.development.trace.AppearanceProbe;
import com.damoc.morerailangle.track.*;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.trains.track.*;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Real click packets in forty fresh placement areas; never removes visuals artificially. */
@EventBusSubscriber(modid = "morerailangle_development", value = Dist.CLIENT)
public final class CurveLatencyMatrix {
  private static int stage, ticks, trial;
  private static long clicked, dataAt;
  private static BezierConnection curve;
  private static CompletableFuture<?> pending;
  private static BlockPos p, q;
  private static Vec3 sourceAxis, targetAxis;
  private static String worldName;
  private static boolean reloading;
  private static int reloadCase;

  private static void require(boolean value, String message) {
    if (!value) throw new IllegalStateException(message);
  }

  private static void server(
      Minecraft mc, java.util.function.Consumer<net.minecraft.server.level.ServerPlayer> action) {
    pending =
        mc.getSingleplayerServer()
            .submit(
                () ->
                    action.accept(
                        mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID())));
  }

  private static void camera(Minecraft mc, BlockPos pos, Vec3 direction) {
    var unit = direction.normalize();
    server(
        mc,
        player -> {
          player.getAbilities().flying = true;
          player.onUpdateAbilities();
          player.teleportTo(pos.getX() + .5 - unit.x * 1.5, 83.2, pos.getZ() + .5 - unit.z * 1.5);
        });
    mc.player.setYRot((float) -Math.toDegrees(Math.atan2(unit.x, unit.z)));
    mc.player.setXRot(
        (float) Math.toDegrees(Math.atan2(83.2 + mc.player.getEyeHeight() - 81, 1.5)));
  }

  private static void click(Minecraft mc, BlockPos expected) {
    require(
        mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(expected),
        "Ray missed " + expected + ": " + mc.hitResult);
    mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, (BlockHitResult) mc.hitResult);
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post event) {
    if (!Boolean.getBoolean("morerailangle.latencyMatrix") || stage < 0) return;
    var mc = Minecraft.getInstance();
    try {
      ClientValidationResult.checkInjectedFailure();
      if (stage == 0) {
        if (!(mc.screen instanceof TitleScreen)) return;
        if (mc.getOverlay() != null) return;
        stage = 1;
        mc.options.pauseOnLostFocus = false;
        String existing = System.getProperty("morerailangle.latencyReloadWorld");
        if (existing != null) {
          worldName = existing;
          reloading = true;
          stage = 10;
          mc.createWorldOpenFlows().openWorld(worldName, () -> mc.setScreen(new TitleScreen()));
          return;
        }
        String name = "MRA-latency-matrix-" + System.currentTimeMillis();
        worldName = name;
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
                r ->
                    r.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT)
                        .value()
                        .createWorldDimensions(),
                mc.screen);
        return;
      }
      if (stage == 9 && mc.screen instanceof TitleScreen) {
        stage = 10;
        reloading = true;
        mc.createWorldOpenFlows().openWorld(worldName, () -> mc.setScreen(new TitleScreen()));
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
      if (stage == 7) {
        if (++ticks > 400)
          throw new IllegalStateException(
              "Curve appearance timed out trial=" + trial + " data=" + (dataAt != 0));
        if (curve == null)
          for (BlockPos pos :
              BlockPos.betweenClosed(
                  Math.min(p.getX(), q.getX()),
                  81,
                  Math.min(p.getZ(), q.getZ()),
                  Math.max(p.getX(), q.getX()),
                  81,
                  Math.max(p.getZ(), q.getZ()))) {
            if (mc.level.getBlockEntity(pos) instanceof TrackBlockEntity be)
              for (var candidate : be.getConnections().values())
                if (candidate.isPrimary()) {
                  curve = candidate;
                  dataAt = System.nanoTime();
                  break;
                }
            if (curve != null) break;
          }
        if (curve != null && AppearanceProbe.time(curve) != null) {
          long appearance = AppearanceProbe.time(curve);
          MoreRailAngle.LOGGER.info(
              "LATENCY MATRIX trial={} case={} reload={} clickNs={} dataMs={} renderOrVisualMs={}",
              trial,
              trial / 10,
              reloading,
              clicked,
              (dataAt - clicked) / 1e6,
              (appearance - clicked) / 1e6);
          stage = 8;
          ticks = 0;
        }
        return;
      }
      if (++ticks < 8) return;
      ticks = 0;
      switch (stage++) {
        case 1 -> {
          int kind = trial / 10;
          p = new BlockPos(trial * 64, 81, 0);
          q = p.offset(12, 0, kind == 0 ? 12 : 24);
          sourceAxis =
              kind == 0 ? new Vec3(1, 0, 0) : kind == 1 ? new Vec3(1, 0, 1) : new Vec3(2, 0, 1);
          targetAxis = new Vec3(0, 0, -1);
          server(
              mc,
              player -> {
                var level = player.serverLevel();
                level.setDayTime(6000);
                for (BlockPos pos :
                    BlockPos.betweenClosed(p.offset(-4, -1, -4), q.offset(4, -1, 4)))
                  level.setBlockAndUpdate(pos, Blocks.SMOOTH_STONE.defaultBlockState());
                if (kind >= 2)
                  TrackOverlay.add(
                      level, p, List.of(TrackLane.of(RationalAxis.X2_Z1)), TrackMaterial.ANDESITE);
                else
                  level.setBlockAndUpdate(
                      p,
                      AllBlocks.TRACK
                          .getDefaultState()
                          .setValue(TrackBlock.SHAPE, kind == 0 ? TrackShape.XO : TrackShape.PD));
                level.setBlockAndUpdate(
                    q, AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, TrackShape.ZO));
                player.setItemInHand(InteractionHand.MAIN_HAND, TrackMaterial.ANDESITE.asStack());
              });
        }
        case 2 -> {
          if (trial / 10 == 3) {
            var swap = p;
            p = q;
            q = swap;
            var direction = sourceAxis;
            sourceAxis = targetAxis;
            targetAxis = direction;
          }
          mc.setScreen(null);
          camera(mc, p, sourceAxis);
        }
        case 3 -> click(mc, p);
        case 4 -> {
          require(
              mc.player.getMainHandItem().has(AllDataComponents.TRACK_CONNECTING_FROM),
              "Source was not selected");
          camera(mc, q, targetAxis);
        }
        case 5 -> {}
        case 6 -> {
          var preview = com.damoc.morerailangle.client.RationalTrackPreview.snapshot();
          require(preview != null && preview.placement() != null, "Missing preview");
          var info =
              (com.damoc.morerailangle.mixin.PlacementInfoAccessor) (Object) preview.placement();
          require(
              info.morerailangle$isValid(), "Invalid fixture: " + info.morerailangle$getMessage());
          clicked = System.nanoTime();
          dataAt = 0;
          curve = null;
          click(mc, q);
        }
        case 8 -> {
          if (reloading) {
            net.minecraft.client.Screenshot.grab(
                mc.gameDirectory,
                "mra-012-reload-" + reloadCase + ".png",
                mc.getMainRenderTarget(),
                c -> {});
            if (++reloadCase == 4) {
              MoreRailAngle.LOGGER.info("LATENCY MATRIX RELOAD COMPLETE cases=4");
              stage = -1;
              ClientValidationResult.finish(
                  mc,
                  "PASS: latency matrix reload assertions; timing conclusions require trace review");
            } else stage = 10;
            break;
          }
          if (trial % 10 == 0 || trial % 10 == 9)
            net.minecraft.client.Screenshot.grab(
                mc.gameDirectory,
                "mra-012-latency-" + trial + ".png",
                mc.getMainRenderTarget(),
                c -> {});
          if (++trial == 40) {
            MoreRailAngle.LOGGER.info("LATENCY MATRIX COMPLETE trials=40 world={}", worldName);
            stage = 9;
            mc.level.disconnect();
            mc.disconnect();
            mc.setScreen(new TitleScreen());
          } else stage = 1;
        }
        case 10 -> {
          trial = reloadCase * 10 + 9;
          p = new BlockPos(trial * 64, 81, 0);
          q = p.offset(12, 0, reloadCase == 0 ? 12 : 24);
          clicked = System.nanoTime();
          dataAt = 0;
          curve = null;
          camera(mc, q, new Vec3(0, 0, -1));
        }
        case 11 -> {
          stage = 7;
        }
      }
    } catch (Throwable failure) {
      stage = -1;
      MoreRailAngle.LOGGER.error("LATENCY MATRIX FAILED", failure);
      ClientValidationResult.finish(mc, "FAIL: " + failure);
    }
  }
}
