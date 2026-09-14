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
import com.simibubi.create.content.trains.track.TrackMaterial;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Actual Jade collection and screen captures, isolated from the production JAR. */
@EventBusSubscriber(modid = "morerailangle_development", value = Dist.CLIENT)
public final class BlueprintJadeCheck {
  private static int stage, ticks, row;
  private static List<TrackMaterial> materials;
  private static CompletableFuture<?> pending;
  private static final BlockPos COPY = new BlockPos(6, 81, -12);
  private static com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity cannon;
  private static boolean previewCaptured;

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post event) {
    if (!Boolean.getBoolean("morerailangle.blueprintCheck") || stage < 0) return;
    var mc = Minecraft.getInstance();
    try {
      if (stage == 0) {
        if (!(mc.screen instanceof TitleScreen) || mc.getOverlay() != null) return;
        String language = System.getProperty("morerailangle.visualLanguage", "zh_cn");
        if (!mc.getLanguageManager().getSelected().equals(language)) {
          mc.options.languageCode = language;
          mc.getLanguageManager().setSelected(language);
          mc.reloadResourcePacks();
          return;
        }
        mc.options.pauseOnLostFocus = false;
        mc.options.guiScale().set(2);
        org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1280, 800);
        String name = "MRA-blueprint-jade-" + System.currentTimeMillis();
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
      if (stage == 3) {
        mc.player.setYRot(0);
        mc.player.setXRot(90);
      }
      if (stage >= 5) {
        mc.player.getAbilities().flying = true;
        mc.player.setYRot(180);
        mc.player.setXRot(32);
      }
      if (++ticks < 50) return;
      ticks = 0;
      if (stage == 1) {
        materials = TrackStyleGameTests.materials();
        pending =
            mc.getSingleplayerServer()
                .submit(
                    () -> {
                      var level = mc.getSingleplayerServer().overworld();
                      for (int i = 0; i <= materials.size(); i++) {
                        var pos = new BlockPos(0, 81, i * 8);
                        for (var p :
                            BlockPos.betweenClosed(pos.offset(-5, -1, -5), pos.offset(5, -1, 5)))
                          level.setBlockAndUpdate(p, Blocks.SMOOTH_STONE.defaultBlockState());
                        level.setBlockAndUpdate(
                            pos,
                            MRAContent.RATIONAL_TRACK_ANCHOR
                                .get()
                                .defaultBlockState()
                                .setValue(RationalTrackBlock.AXIS, RationalAxis.X2_Z1));
                        var be = RationalTrackBlock.getAnchor(level, pos);
                        be.setBaseMaterial(materials.get(Math.min(i, materials.size() - 1)));
                        if (i == materials.size())
                          be.addLane(TrackLane.of(RationalAxis.X1_Z2), TrackMaterial.ANDESITE);
                      }
                    });
        stage = 2;
      } else if (stage == 2) {
        if (net.neoforged.fml.ModList.get().isLoaded("jade")) JadeProbePlugin.message = "";
        pending =
            mc.getSingleplayerServer()
                .submit(
                    () -> {
                      var p =
                          mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                      p.teleportTo(.5, 83, row * 8 + .5);
                      p.setYRot(0);
                      p.setXRot(90);
                    });
        stage = 3;
      } else if (stage == 3) {
        String expected =
            row < materials.size()
                ? materials.get(row).getBlock().getName().getString()
                : materials.size() > 1
                    ? Component.translatable("block.morerailangle.generic_crossing").getString()
                    : TrackMaterial.ANDESITE.getBlock().getName().getString();
        if (net.neoforged.fml.ModList.get().isLoaded("jade")) {
          if (!JadeProbePlugin.message.contains(expected))
            throw new AssertionError(
                "Actual Jade tooltip missing " + expected + ": " + JadeProbePlugin.message);
          MoreRailAngle.LOGGER.info(
              "BLUEPRINT JADE ACTUAL TOOLTIP row={} text={}", row, JadeProbePlugin.message);
        }
        net.minecraft.client.Screenshot.grab(
            mc.gameDirectory,
            "mra-0.1.13-jade-" + mc.options.languageCode + "-" + row + ".png",
            mc.getMainRenderTarget(),
            c -> {});
        if (++row > materials.size()) {
          stage = 4;
          return;
        }
        stage = 2;
      } else if (stage == 4) {
        pending =
            mc.getSingleplayerServer()
                .submit(
                    () -> {
                      var level = mc.getSingleplayerServer().overworld();
                      var axis = RationalAxis.X6_Z1;
                      var a = new BlockPos(-12, 81, -12);
                      var b = axis.offset(a, 1, a.getY());
                      for (var p :
                          BlockPos.betweenClosed(
                              new BlockPos(-16, 80, -16), new BlockPos(20, 80, -4)))
                        level.setBlockAndUpdate(p, Blocks.SMOOTH_STONE.defaultBlockState());
                      for (var p : List.of(a, b))
                        level.setBlockAndUpdate(
                            p,
                            MRAContent.RATIONAL_TRACK_ANCHOR
                                .get()
                                .defaultBlockState()
                                .setValue(RationalTrackBlock.AXIS, axis));
                      RationalStraightLinks.connect(level, a, b, TrackMaterial.ANDESITE);
                      String fixtureName = "mra_check_" + System.currentTimeMillis();
                      var saved =
                          com.simibubi.create.content.schematics.SchematicExport.saveSchematic(
                              com.simibubi.create.foundation.utility.CreatePaths
                                  .UPLOADED_SCHEMATICS_DIR
                                  .resolve("client_check"),
                              fixtureName,
                              false,
                              level,
                              a,
                              b);
                      if (saved == null)
                        throw new AssertionError("Client-world blueprint export failed");
                      com.simibubi.create.content.schematics.SchematicExport.saveSchematic(
                          com.simibubi.create.foundation.utility.CreatePaths.SCHEMATICS_DIR,
                          fixtureName,
                          false,
                          level,
                          a,
                          b);
                      var stack =
                          com.simibubi.create.content.schematics.SchematicItem.create(
                              level, fixtureName + ".nbt", "client_check");
                      stack.set(
                          com.simibubi.create.AllDataComponents.SCHEMATIC_OWNER, "client_check");
                      stack.set(
                          com.simibubi.create.AllDataComponents.SCHEMATIC_FILE,
                          fixtureName + ".nbt");
                      stack.set(com.simibubi.create.AllDataComponents.SCHEMATIC_DEPLOYED, true);
                      stack.set(com.simibubi.create.AllDataComponents.SCHEMATIC_ANCHOR, COPY);
                      var cannonPos = COPY.offset(-3, 0, 4);
                      level.setBlockAndUpdate(
                          cannonPos,
                          com.simibubi.create.AllBlocks.SCHEMATICANNON.getDefaultState());
                      level.setBlockAndUpdate(cannonPos.east(), Blocks.BARREL.defaultBlockState());
                      var barrel =
                          (net.minecraft.world.level.block.entity.BarrelBlockEntity)
                              level.getBlockEntity(cannonPos.east());
                      barrel.setItem(0, TrackMaterial.ANDESITE.asStack().copyWithCount(7));
                      cannon =
                          (com.simibubi.create.content.schematics.cannon.SchematicannonBlockEntity)
                              level.getBlockEntity(cannonPos);
                      cannon.inventory.setStackInSlot(0, stack);
                      cannon.remainingFuel = 100;
                      cannon.replaceBlockEntities = true;
                      var p =
                          mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                      p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack.copy());
                      p.getAbilities().flying = true;
                      p.onUpdateAbilities();
                      p.teleportTo(9.5, 85, -5);
                      p.setYRot(180);
                      p.setXRot(32);
                    });
        stage = 5;
      } else if (stage == 5) {
        if (!previewCaptured) {
          var handler = com.simibubi.create.CreateClient.SCHEMATIC_HANDLER;
          if (!handler.isActive() || !handler.isDeployed())
            throw new AssertionError("Actual client schematic preview did not activate");
          net.minecraft.client.Screenshot.grab(
              mc.gameDirectory,
              "mra-0.1.13-blueprint-preview-" + mc.options.languageCode + ".png",
              mc.getMainRenderTarget(),
              c -> {});
          previewCaptured = true;
        }
        if (cannon != null)
          pending =
              mc.getSingleplayerServer()
                  .submit(
                      () -> {
                        if (cannon.statusMsg.equals("ready"))
                          cannon.state =
                              com.simibubi.create.content.schematics.cannon
                                  .SchematicannonBlockEntity.State.RUNNING;
                      });
        var first = RationalTrackBlock.getAnchor(mc.level, COPY);
        var second = RationalTrackBlock.getAnchor(mc.level, COPY.offset(6, 0, 1));
        if (first == null || second == null) {
          if (++row > materials.size() + 20)
            throw new AssertionError("Actual client cannon did not complete");
          return;
        }
        if (!first.straightLinks().containsKey(second.getBlockPos())
            || !second.straightLinks().containsKey(COPY))
          throw new AssertionError("Client never received symmetric copied links");
        pending =
            mc.getSingleplayerServer()
                .submit(
                    () -> {
                      var barrel =
                          (net.minecraft.world.level.block.entity.BarrelBlockEntity)
                              cannon.getLevel().getBlockEntity(cannon.getBlockPos().east());
                      if (!barrel.getItem(0).isEmpty())
                        throw new AssertionError(
                            "Actual cannon did not consume exactly seven tracks");
                      mc.getSingleplayerServer()
                          .getPlayerList()
                          .getPlayer(mc.player.getUUID())
                          .setItemInHand(
                              net.minecraft.world.InteractionHand.MAIN_HAND,
                              net.minecraft.world.item.ItemStack.EMPTY);
                    });
        stage = 6;
      } else if (stage == 6) {
        net.minecraft.client.Screenshot.grab(
            mc.gameDirectory,
            "mra-0.1.13-cannon-" + mc.options.languageCode + ".png",
            mc.getMainRenderTarget(),
            c -> {});
        pending =
            mc.getSingleplayerServer()
                .submit(
                    () -> {
                      var level = mc.getSingleplayerServer().overworld();
                      var a = new BlockPos(-12, 81, -12);
                      var b = RationalAxis.X6_Z1.offset(a, 1, a.getY());
                      String name = "mra_creative_" + System.currentTimeMillis();
                      for (var folder :
                          List.of(
                              com.simibubi.create.foundation.utility.CreatePaths.SCHEMATICS_DIR,
                              com.simibubi.create.foundation.utility.CreatePaths
                                  .UPLOADED_SCHEMATICS_DIR
                                  .resolve("client_check")))
                        com.simibubi.create.content.schematics.SchematicExport.saveSchematic(
                            folder, name, false, level, a, b);
                      var stack =
                          com.simibubi.create.content.schematics.SchematicItem.create(
                              level, name + ".nbt", "client_check");
                      stack.set(
                          com.simibubi.create.AllDataComponents.SCHEMATIC_OWNER, "client_check");
                      stack.set(
                          com.simibubi.create.AllDataComponents.SCHEMATIC_FILE, name + ".nbt");
                      stack.set(com.simibubi.create.AllDataComponents.SCHEMATIC_DEPLOYED, true);
                      stack.set(
                          com.simibubi.create.AllDataComponents.SCHEMATIC_ANCHOR,
                          COPY.offset(0, 0, 12));
                      for (var p :
                          BlockPos.betweenClosed(COPY.offset(-3, -1, 8), COPY.offset(9, -1, 17)))
                        level.setBlockAndUpdate(p, Blocks.SMOOTH_STONE.defaultBlockState());
                      var player =
                          mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                      player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
                      player.getAbilities().flying = true;
                      player.onUpdateAbilities();
                      player.teleportTo(9.5, 85, 7);
                    });
        stage = 7;
      } else if (stage == 7) {
        var handler = com.simibubi.create.CreateClient.SCHEMATIC_HANDLER;
        if (!handler.isActive() || !handler.isDeployed())
          throw new AssertionError("Creative blueprint was not active");
        handler.printInstantly();
        stage = 8;
      } else if (stage == 8) {
        var origin = COPY.offset(0, 0, 12);
        var first = RationalTrackBlock.getAnchor(mc.level, origin);
        var second = RationalTrackBlock.getAnchor(mc.level, origin.offset(6, 0, 1));
        if (first == null
            || second == null
            || !first.straightLinks().containsKey(second.getBlockPos())
            || !second.straightLinks().containsKey(origin))
          throw new AssertionError(
              "Native creative print packet did not produce synchronized links");
        pending =
            mc.getSingleplayerServer()
                .submit(
                    () ->
                        mc.getSingleplayerServer()
                            .getPlayerList()
                            .getPlayer(mc.player.getUUID())
                            .setItemInHand(
                                net.minecraft.world.InteractionHand.MAIN_HAND,
                                net.minecraft.world.item.ItemStack.EMPTY));
        stage = 9;
      } else if (stage == 9) {
        net.minecraft.client.Screenshot.grab(
            mc.gameDirectory,
            "mra-0.1.13-creative-" + mc.options.languageCode + ".png",
            mc.getMainRenderTarget(),
            c -> {});
        finish(
            mc,
            "PASS: "
                + (net.neoforged.fml.ModList.get().isLoaded("jade")
                    ? "actual Jade tooltips"
                    : "client without Jade")
                + "; schematic preview; native creative print packet; integrated cannon, seven-item consumption and synchronized links; screenshots");
      }
    } catch (Throwable failure) {
      MoreRailAngle.LOGGER.error("BLUEPRINT JADE CHECK FAILED", failure);
      finish(mc, "FAIL: " + failure);
    }
  }

  private static void finish(Minecraft mc, String result) {
    stage = -1;
    try {
      var path = java.nio.file.Path.of(System.getProperty("morerailangle.blueprintCheckResult"));
      java.nio.file.Files.createDirectories(path.getParent());
      java.nio.file.Files.writeString(path, result);
    } catch (java.io.IOException e) {
      throw new IllegalStateException(e);
    }
    if (mc.level != null) mc.level.disconnect();
    mc.disconnect();
    mc.stop();
  }
}
