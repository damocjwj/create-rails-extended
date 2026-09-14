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
import com.damoc.morerailangle.client.RationalTrackModel;
import com.damoc.morerailangle.gametest.TrackStyleGameTests;
import com.damoc.morerailangle.mixin.PlacementInfoAccessor;
import com.damoc.morerailangle.track.*;
import com.simibubi.create.content.trains.track.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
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
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Opt-in, excluded from JAR: rendered material matrix in a new isolated client world. */
@EventBusSubscriber(modid = "morerailangle_development", value = Dist.CLIENT)
public final class TrackStyleVisualCheck {
  private static int stage, ticks, row;
  private static int hudCase;
  private static long builds;
  private static List<TrackMaterial> materials;
  private static CompletableFuture<?> pending;

  private static BlockPos turnOrigin(int row) {
    return new BlockPos(0, 81, 120 + row * 40);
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

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post event) {
    if (!Boolean.getBoolean("morerailangle.trackStyleCheck") || stage < 0) return;
    var mc = Minecraft.getInstance();
    try {
      ClientValidationResult.checkInjectedFailure();
      if (stage == 0) {
        if (!(mc.screen instanceof TitleScreen)) return;
        if (mc.getOverlay() != null) return;
        String language =
            System.getProperty("morerailangle.visualLanguage", mc.options.languageCode);
        if (!mc.getLanguageManager().getSelected().equals(language)) {
          mc.options.languageCode = language;
          mc.getLanguageManager().setSelected(language);
          mc.reloadResourcePacks();
          return;
        }
        stage = 1;
        mc.options.pauseOnLostFocus = false;
        mc.options.guiScale().set(2);
        org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1280, 800);
        String name = "MRA-styles-" + System.currentTimeMillis();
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
      if (mc.level == null
          || mc.player == null
          || mc.getSingleplayerServer() == null
          || mc.getOverlay() != null) return;
      if (pending != null) {
        if (!pending.isDone()) return;
        pending.join();
        pending = null;
      }
      if (++ticks < 40) return;
      ticks = 0;
      switch (stage) {
        case 1 -> {
          materials = TrackStyleGameTests.materials();
          stage = 2;
          server(
              mc,
              p -> {
                var level = p.serverLevel();
                level.setDayTime(6000);
                for (BlockPos pos :
                    BlockPos.betweenClosed(-8, 80, -8, 32, 80, materials.size() * 10 + 12))
                  level.setBlockAndUpdate(pos, Blocks.SMOOTH_STONE.defaultBlockState());
                for (int j = 0; j < materials.size(); j++) {
                  var material = materials.get(j);
                  var origin = new BlockPos(0, 81, j * 10);
                  for (int i = 0; i < 5; i++) {
                    var pos = RationalAxis.X2_Z1.offset(origin, i, 81);
                    TrackOverlay.add(
                        level, pos, List.of(TrackLane.of(RationalAxis.X2_Z1)), material);
                    if (i > 0)
                      RationalStraightLinks.connect(
                          level, RationalAxis.X2_Z1.offset(origin, i - 1, 81), pos, material);
                  }
                  // Longer primitive, isolated core and stock reference beside each row.
                  var far = origin.offset(12, 0, 0);
                  for (int i = 0; i < 2; i++) {
                    var pos = RationalAxis.X6_Z1.offset(far, i, 81);
                    TrackOverlay.add(
                        level, pos, List.of(TrackLane.of(RationalAxis.X6_Z1)), material);
                  }
                  RationalStraightLinks.connect(
                      level, far, RationalAxis.X6_Z1.offset(far, 1, 81), material);
                  TrackOverlay.add(
                      level,
                      origin.offset(9, 0, -2),
                      List.of(TrackLane.of(RationalAxis.X2_Z1)),
                      material);
                  level.setBlockAndUpdate(
                      origin.offset(4, 0, -3),
                      material
                          .getBlock()
                          .defaultBlockState()
                          .setValue(TrackBlock.SHAPE, TrackShape.XO));
                  var turn = turnOrigin(j);
                  for (BlockPos pos :
                      BlockPos.betweenClosed(turn.offset(-12, -1, -10), turn.offset(22, -1, 27)))
                    level.setBlockAndUpdate(pos, Blocks.SMOOTH_STONE.defaultBlockState());
                  TrackOverlay.add(
                      level, turn, List.of(TrackLane.of(RationalAxis.X2_Z1)), material);
                  var turnStack = material.asStack();
                  TrackBlockItem.select(level, turn, RationalAxis.X2_Z1.unit(1), turnStack);
                  var info =
                      (PlacementInfoAccessor)
                          (Object)
                              TrackPlacement.tryConnect(
                                  level,
                                  p,
                                  turn.offset(10, 0, 20),
                                  material
                                      .getBlock()
                                      .defaultBlockState()
                                      .setValue(TrackBlock.SHAPE, TrackShape.ZO),
                                  turnStack,
                                  false,
                                  true);
                  if (!info.morerailangle$isValid())
                    throw new IllegalStateException(
                        "Visual turn failed: " + info.morerailangle$getMessage());
                }
              });
        }
        case 2 -> {
          mc.setScreen(null);
          stage = 3;
          server(
              mc,
              p -> {
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                p.teleportTo(8, 88, row * 10 - 5);
                p.setItemInHand(InteractionHand.MAIN_HAND, materials.get(row).asStack());
              });
          mc.player.setYRot(0);
          mc.player.setXRot(48);
        }
        case 3 -> {
          screenshot(mc, "revealed");
          builds = RationalTrackModel.buildCount();
          stage = 4;
        }
        case 4 -> {
          if (RationalTrackModel.buildCount() != builds)
            throw new IllegalStateException("Stable scene rebuilt models");
          MoreRailAngle.LOGGER.info(
              "TRACK STYLE VISUAL {} stableCacheBuilds={}", materials.get(row).id, builds);
          server(mc, p -> p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY));
          stage = 5;
        }
        case 5 -> {
          screenshot(mc, "empty-hand");
          row++;
          if (row < materials.size()) stage = 2;
          else if (Boolean.getBoolean("morerailangle.skipStyleReload")) {
            row = 0;
            stage = 7;
          } else {
            stage = 6;
            pending = mc.reloadResourcePacks();
          }
        }
        case 6 -> {
          screenshot(mc, "reloaded");
          row = 0;
          stage = 7;
        }
        case 7 -> {
          var origin = turnOrigin(row);
          stage = 8;
          server(
              mc,
              p -> {
                p.teleportTo(5, 96, origin.getZ() - 3);
                p.setItemInHand(InteractionHand.MAIN_HAND, materials.get(row).asStack());
              });
          mc.player.setYRot(0);
          mc.player.setXRot(48);
        }
        case 8 -> {
          screenshot(mc, "curve");
          stage = 9;
          var origin = turnOrigin(row);
          server(mc, p -> p.teleportTo(origin.getX() + .5, 84.2, origin.getZ() - 1));
          mc.player.setYRot(0);
          mc.player.setXRot(72);
        }
        case 9 -> {
          // Real camera ray + normal use-item request, not a fabricated target coordinate.
          var origin = turnOrigin(row);
          if (!(mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit)
              || !hit.getBlockPos().equals(origin))
            throw new IllegalStateException("Ray missed style core: " + mc.hitResult);
          screenshot(mc, "outline");
          mc.gameMode.useItemOn(
              mc.player,
              InteractionHand.MAIN_HAND,
              (net.minecraft.world.phys.BlockHitResult) mc.hitResult);
          stage = 10;
        }
        case 10 -> {
          var selected =
              mc.player
                  .getMainHandItem()
                  .get(com.simibubi.create.AllDataComponents.TRACK_CONNECTING_FROM);
          if (selected == null || !selected.pos().equals(turnOrigin(row)))
            throw new IllegalStateException("Style core not selected");
          MoreRailAngle.LOGGER.info(
              "TRACK STYLE VISUAL actual selection {} {}", materials.get(row).id, selected);
          // Aim away from the existing curve, whose red curve hit correctly suppresses native
          // previews.
          var target = turnOrigin(row).offset(-6, 0, -3);
          var unit = RationalAxis.X2_Z1.unit(-1);
          server(
              mc,
              p ->
                  p.teleportTo(
                      target.getX() + .5 - unit.x * 1.5, 83.2, target.getZ() + .5 - unit.z * 1.5));
          mc.player.setYRot((float) -Math.toDegrees(Math.atan2(unit.x, unit.z)));
          mc.player.setXRot(
              (float) Math.toDegrees(Math.atan2(83.2 + mc.player.getEyeHeight() - 81, 1.5)));
          stage = 11;
        }
        case 11 -> {
          var preview = com.damoc.morerailangle.client.RationalTrackPreview.snapshot();
          screenshot(mc, "preview");
          if (preview == null || preview.placement() == null)
            throw new IllegalStateException(
                "No style connection preview: hit="
                    + mc.hitResult
                    + " eye="
                    + mc.player.getEyePosition()
                    + " direction="
                    + mc.player.getLookAngle()
                    + " snapshot="
                    + preview);
          row++;
          if (row < materials.size()) {
            stage = 7;
            return;
          }
          MoreRailAngle.LOGGER.info(
              "TRACK STYLE VISUAL COMPLETE: {} material rows, resourceReload={}, curve screenshots, real selection and preview",
              materials.size(),
              !Boolean.getBoolean("morerailangle.skipStyleReload"));
          MoreRailAngle.LOGGER.info(
              "TRACK STYLE VISUAL RENDER CPU {}", RationalTrackModel.renderStatistics());
          stage = 12;
        }
        case 12 -> {
          if (hudCase > 0) screenshot(mc, "hud-scale-" + hudCase);
          if (hudCase == 5) {
            MoreRailAngle.LOGGER.info(
                "TRACK STYLE HUD MATRIX COMPLETE language={} scales=1,2,3,auto,narrow",
                mc.options.languageCode);
            stage = -1;
            ClientValidationResult.finish(
                mc,
                "PASS: track style assertions; resourceReload="
                    + !Boolean.getBoolean("morerailangle.skipStyleReload")
                    + "; screenshots require separate inspection");
            break;
          }
          int[] scales = {1, 2, 3, 0, 2};
          mc.options.guiScale().set(scales[hudCase]);
          if (hudCase == 4)
            org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 640, 480);
          mc.resizeDisplay();
          hudCase++;
        }
      }
    } catch (Throwable failure) {
      stage = -1;
      MoreRailAngle.LOGGER.error("TRACK STYLE VISUAL FAILED", failure);
      ClientValidationResult.finish(mc, "FAIL: " + failure);
    }
  }

  private static void screenshot(Minecraft mc, String phase) {
    net.minecraft.client.Screenshot.grab(
        mc.gameDirectory,
        "mra-style-" + Math.min(row, materials.size() - 1) + "-" + phase + ".png",
        mc.getMainRenderTarget(),
        c -> {});
  }
}
