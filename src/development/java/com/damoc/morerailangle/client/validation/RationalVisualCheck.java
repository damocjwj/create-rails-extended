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
import com.damoc.morerailangle.mixin.PlacementInfoAccessor;
import com.damoc.morerailangle.track.*;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.trains.track.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Opt-in development client check; excluded from the installable jar. Uses real ray hits and
 * packets.
 */
@EventBusSubscriber(modid = "morerailangle_development", value = Dist.CLIENT)
public final class RationalVisualCheck {
  private static int stage, ticks;
  private static String worldName;
  private static TrackPlacement.PlacementInfo previousPreview;
  private static int stablePreviewTicks;
  private static CompletableFuture<Void> pending;
  private static final BlockPos START = new BlockPos(0, 81, 0);
  private static final BlockPos PAD = new BlockPos(18, 81, -8);
  private static final java.util.List<java.util.function.Consumer<Minecraft>> matrix =
      new java.util.ArrayList<>();
  private static int matrixIndex;
  private static TrackPlacement.PlacementInfo matrixInfo;
  private static final boolean LOCALE_ONLY = "1".equals(System.getenv("MRA_VISUAL_LOCALE_ONLY"));
  private static final boolean SKIP_LOCK = "1".equals(System.getenv("MRA_VISUAL_SKIP_LOCK"));
  private static final boolean CONTEXT_ONLY = "1".equals(System.getenv("MRA_VISUAL_CONTEXT_ONLY"));
  private static final boolean CROSSING_ONLY =
      "1".equals(System.getenv("MRA_VISUAL_CROSSING_ONLY"));
  private static boolean reopenCrossing;

  private static void require(boolean condition, String message) {
    if (!condition) throw new IllegalStateException("VISUAL CHECK: " + message);
  }

  private static void shot(Minecraft mc, String name) {
    Screenshot.grab(
        mc.gameDirectory,
        "mra-0110-" + name + ".png",
        mc.getMainRenderTarget(),
        message -> MoreRailAngle.LOGGER.info("VISUAL CHECK screenshot: {}", message.getString()));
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

  private static void camera(Minecraft mc, BlockPos target) {
    camera(mc, target, RationalAxis.X2_Z1.unit(1));
  }

  private static void camera(Minecraft mc, BlockPos target, Vec3 axis) {
    Vec3 unit = axis.normalize();
    server(
        mc,
        p -> {
          p.getAbilities().flying = true;
          p.onUpdateAbilities();
          p.teleportTo(target.getX() + .5 - unit.x * 1.5, 83.2, target.getZ() + .5 - unit.z * 1.5);
        });
    mc.player.setYRot((float) -Math.toDegrees(Math.atan2(unit.x, unit.z)));
    mc.player.setXRot(
        (float) Math.toDegrees(Math.atan2(83.2 + mc.player.getEyeHeight() - 81, 1.5)));
  }

  private static void useHit(Minecraft mc) {
    require(
        mc.hitResult instanceof BlockHitResult && mc.hitResult.getType() == HitResult.Type.BLOCK,
        "No actual block ray hit");
    MoreRailAngle.LOGGER.info(
        "VISUAL CHECK use actual hit {} at {}",
        ((BlockHitResult) mc.hitResult).getBlockPos(),
        mc.hitResult.getLocation());
    mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, (BlockHitResult) mc.hitResult);
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post event) {
    if (!Boolean.getBoolean("morerailangle.visualCheck") || stage < 0) return;
    Minecraft mc = Minecraft.getInstance();
    try {
      ClientValidationResult.checkInjectedFailure();
      if (stage == 0) {
        if (!(mc.screen instanceof TitleScreen)) return;
        stage = 1;
        mc.options.pauseOnLostFocus = false;
        mc.options.guiScale().set(2);
        org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1280, 800);
        org.lwjgl.glfw.GLFW.glfwFocusWindow(mc.getWindow().getWindow());
        String name = worldName = "MRA-0110-visual-" + System.currentTimeMillis();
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
      if (stage == 16 && mc.screen instanceof TitleScreen) {
        require(
            RationalTrackPreview.snapshot() == null && RationalPreviewCache.main == null,
            "World exit retained preview");
        stage = 17;
        mc.createWorldOpenFlows().openWorld(worldName, () -> mc.setScreen(new TitleScreen()));
        return;
      }
      if (reopenCrossing && mc.screen instanceof TitleScreen) {
        reopenCrossing = false;
        mc.createWorldOpenFlows().openWorld(worldName, () -> mc.setScreen(new TitleScreen()));
        return;
      }
      if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) return;
      if (RationalPreviewCache.main != null && RationalPreviewCache.main == previousPreview)
        stablePreviewTicks++;
      else stablePreviewTicks = 0;
      previousPreview = RationalPreviewCache.main;
      if (pending != null && !pending.isDone()) return;
      if (pending != null) {
        pending.join();
        pending = null;
      }
      if (mc.getOverlay() != null)
        return; // Resource reload completion precedes the loading-overlay fade.
      if (++ticks < 40) return;
      ticks = 0;
      if (stage == 19) {
        if (matrixIndex < matrix.size()) {
          MoreRailAngle.LOGGER.info("VISUAL MATRIX step {}/{}", matrixIndex + 1, matrix.size());
          matrix.get(matrixIndex++).accept(mc);
        } else {
          if (SKIP_LOCK) {
            MoreRailAngle.LOGGER.warn("VISUAL MATRIX PARTIAL: Alt input checks explicitly skipped");
          }
          MoreRailAngle.LOGGER.info(
              LOCALE_ONLY
                  ? "VISUAL LOCALE CHECK PASSED: Chinese locale assertions (inspect screenshot separately)"
                  : CONTEXT_ONLY
                      ? "VISUAL CONTEXT CHECK PASSED: lifecycle, stock cache bypass, Ctrl and failure (not the full matrix)"
                      : "VISUAL MATRIX PASSED: actual axes, stock slopes, GUI 1/2/3/auto/narrow, lifecycle, vanilla cache bypass, Ctrl and failure");
          stage = -1;
          ClientValidationResult.finish(
              mc,
              "PASS: visual assertions; localeOnly="
                  + LOCALE_ONLY
                  + "; contextOnly="
                  + CONTEXT_ONLY
                  + "; crossingOnly="
                  + CROSSING_ONLY
                  + "; skippedAlt="
                  + SKIP_LOCK
                  + "; screenshots require separate inspection");
        }
        return;
      }
      switch (stage++) {
        case 1 -> {
          server(
              mc,
              p -> {
                for (BlockPos pos : BlockPos.betweenClosed(-28, 80, -14, 30, 80, 30))
                  p.serverLevel().setBlockAndUpdate(pos, Blocks.SMOOTH_STONE.defaultBlockState());
                p.setGameMode(GameType.CREATIVE);
                p.setItemInHand(InteractionHand.MAIN_HAND, TrackMaterial.ANDESITE.asStack());
                p.serverLevel().setDayTime(6000);
              });
        }
        case 2 -> {
          mc.setScreen(null);
          camera(mc, START);
          if (LOCALE_ONLY) {
            buildLocaleMatrix();
            stage = 19;
          } else if (CONTEXT_ONLY) {
            camera(mc, PAD);
            addContextMatrix();
            stage = 19;
          }
        }
        case 3 -> {
          shot(mc, "01-standalone-preview");
          useHit(mc);
        }
        case 4 -> {
          require(
              mc.level.getBlockEntity(START) instanceof RationalTrackBlockEntity,
              "Standalone packet did not place node");
          require(
              !mc.player.getMainHandItem().has(AllDataComponents.TRACK_CONNECTING_FROM),
              "Standalone auto-selected");
          require(
              RationalTrackGeometry.span(mc.level, START, RationalAxis.X2_Z1).length() == 1,
              "Isolated client model span not one");
          shot(mc, "02-node-white-outline");
          useHit(mc);
        }
        case 5 -> {
          require(
              mc.player.getMainHandItem().has(AllDataComponents.TRACK_CONNECTING_FROM),
              "Actual ray cannot select node");
          camera(mc, START.offset(2, 0, 1));
        }
        case 6 -> {
          require(stablePreviewTicks >= 10, "Stable rational preview was repeatedly recalculated");
          shot(mc, "03-one-unit-preview");
          useHit(mc);
        }
        case 7 -> {
          require(
              mc.level.getBlockEntity(START.offset(2, 0, 1)) instanceof RationalTrackBlockEntity,
              "One-unit packet failed");
          require(
              RationalTrackBlock.getAnchor(mc.level, START).getConnections().isEmpty(),
              "Straight created Bezier");
          require(
              RationalStraightLinks.mask(mc.level, START) == 2
                  && RationalStraightLinks.mask(mc.level, START.offset(2, 0, 1)) == 1,
              "Client did not receive symmetric links");
          shot(mc, "04-two-nodes");
          useHit(mc);
        }
        case 8 -> {
          camera(mc, START.offset(8, 0, 4));
        }
        case 9 -> {
          shot(mc, "05-multiple-preview");
          useHit(mc);
        }
        case 10 -> {
          require(
              mc.level.getBlockEntity(START.offset(8, 0, 4)) instanceof RationalTrackBlockEntity,
              "Multi-unit packet failed");
          server(mc, p -> p.teleportTo(4.5, 84, -2.8));
          mc.player.setYRot(0);
          mc.player.setXRot(48);
        }
        case 11 -> {
          shot(mc, "06-chain-side");
          server(
              mc,
              p -> {
                var level = p.serverLevel();
                var stockStart = START.offset(-24, 0, -8);
                level.setBlockAndUpdate(
                    stockStart,
                    com.simibubi.create.AllBlocks.TRACK
                        .getDefaultState()
                        .setValue(TrackBlock.SHAPE, TrackShape.XO));
                turn(p, stockStart, START, level.getBlockState(START), new Vec3(1, 0, 0));
                turn(
                    p,
                    START.offset(8, 0, 4),
                    START.offset(18, 0, 24),
                    com.simibubi.create.AllBlocks.TRACK
                        .getDefaultState()
                        .setValue(TrackBlock.SHAPE, TrackShape.ZO),
                    RationalAxis.X2_Z1.unit(1));
              });
        }
        case 12 -> {
          server(mc, p -> p.teleportTo(10, 85, -1));
          mc.player.setYRot(-18);
          mc.player.setXRot(37);
        }
        case 13 -> {
          shot(mc, "07-outgoing-joint");
          server(mc, p -> p.teleportTo(-3, 85, -5));
          mc.player.setYRot(-35);
          mc.player.setXRot(39);
        }
        case 14 -> {
          shot(mc, "08-incoming-joint");
          MoreRailAngle.LOGGER.info(
              "VISUAL CHECK PASSED: standalone, real ray selection, packet one-unit and multi-unit placement; mixed transitions rendered");
        }
        case 15 -> {
          mc.level.disconnect();
          mc.disconnect();
          mc.setScreen(new TitleScreen());
        }
        case 17 -> {
          for (int i = 0; i <= 4; i++)
            require(
                mc.level.getBlockEntity(START.offset(2 * i, 0, i))
                    instanceof RationalTrackBlockEntity,
                "Saved physical node missing after world reopen: " + i);
          require(
              RationalStraightLinks.mask(mc.level, START.offset(4, 0, 2)) == 3,
              "World reload lost straight links");
          shot(mc, "09-world-reopened");
          MoreRailAngle.LOGGER.info(
              "VISUAL CHECK PASSED: actual world close and reopen preserved physical chain");
        }
        case 18 -> {
          buildCrossingMatrix();
          if (!CROSSING_ONLY) {
            buildShortNodeMatrix();
            buildMatrix();
          }
        }
      }
    } catch (Throwable failure) {
      stage = -1;
      MoreRailAngle.LOGGER.error("VISUAL CHECK FAILED", failure);
      ClientValidationResult.finish(mc, "FAIL: " + failure);
    }
  }

  private static void buildCrossingMatrix() {
    BlockPos center = new BlockPos(12, 81, 20);
    var lanes =
        java.util.List.of(
            new TrackLane(1, 0),
            TrackLane.of(RationalAxis.X6_Z1),
            TrackLane.of(RationalAxis.XN2_Z1));
    matrix.add(
        mc ->
            server(
                mc,
                p -> {
                  p.setItemInHand(InteractionHand.MAIN_HAND, TrackMaterial.ANDESITE.asStack());
                  for (var lane : lanes) {
                    var delta = new BlockPos(lane.dx(), 0, lane.dz());
                    var start = center.subtract(delta);
                    var end = center.offset(delta);
                    var state =
                        lane.rational() == null
                            ? TrackMaterial.ANDESITE
                                .getBlock()
                                .defaultBlockState()
                                .setValue(TrackBlock.SHAPE, lane.stockShape())
                            : com.damoc.morerailangle.registry.MRAContent.RATIONAL_TRACK_ANCHOR
                                .get()
                                .defaultBlockState()
                                .setValue(RationalTrackBlock.AXIS, lane.rational());
                    p.serverLevel().setBlockAndUpdate(start, state);
                    turn(p, start, end, state, lane.vector());
                  }
                }));
    for (var lane : lanes) {
      matrix.add(
          mc -> {
            freshTrack(mc);
            camera(mc, center, lane.vector());
          });
      matrix.add(
          mc -> {
            var be = RationalTrackBlock.getAnchor(mc.level, center);
            require(be != null && be.lanes().size() == 3, "Client lost crossing lane data");
            expect(PreviewSnapshot.Mode.EXISTING, TrackAngleDisplay.of(lane.vector()).angle());
            require(
                mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(center),
                "Crossing ray chose wrong owner");
            shot(mc, "40-crossing-axis-" + lane.id());
            useHit(mc);
          });
      matrix.add(
          mc -> {
            var selection =
                mc.player.getMainHandItem().get(AllDataComponents.TRACK_CONNECTING_FROM);
            require(selection == null, "Crossing click bypassed Create's junction-start guard");
            var address =
                LaneLocation.tag(
                    new com.simibubi.create.content.trains.graph.TrackNodeLocation(
                            Vec3.atBottomCenterOf(center))
                        .in(mc.level),
                    lane);
            require(
                com.simibubi.create.Create.RAILWAYS.sided(mc.level).getGraph(mc.level, address)
                    != null,
                "Client graph synchronization lost crossing lane");
          });
    }
    matrix.add(
        mc -> {
          freshTrack(mc);
          server(mc, p -> p.teleportTo(12, 88, 16));
          mc.player.setYRot(0);
          mc.player.setXRot(60);
        });
    matrix.add(mc -> shot(mc, "41-three-axis-crossing"));
    matrix.add(
        mc -> {
          reopenCrossing = true;
          mc.level.disconnect();
          mc.disconnect();
          mc.setScreen(new TitleScreen());
        });
    matrix.add(
        mc -> {
          var be = RationalTrackBlock.getAnchor(mc.level, center);
          require(
              be != null && be.lanes().keySet().equals(new java.util.HashSet<>(lanes)),
              "World reload lost crossing lanes");
          for (var lane : lanes) {
            var address =
                LaneLocation.tag(
                    new com.simibubi.create.content.trains.graph.TrackNodeLocation(
                            Vec3.atBottomCenterOf(center))
                        .in(mc.level),
                    lane);
            require(
                com.simibubi.create.Create.RAILWAYS.sided(mc.level).getGraph(mc.level, address)
                    != null,
                "Reloaded client graph lost crossing lane");
          }
          shot(mc, "42-crossing-reloaded");
        });
  }

  private static void buildShortNodeMatrix() {
    BlockPos a = new BlockPos(-22, 81, 12);
    var axis = RationalAxis.X6_Z1;
    matrix.add(
        mc -> {
          freshTrack(mc);
          server(
              mc,
              p ->
                  p.serverLevel()
                      .setBlockAndUpdate(
                          a,
                          com.damoc.morerailangle.registry.MRAContent.RATIONAL_TRACK_ANCHOR
                              .get()
                              .defaultBlockState()
                              .setValue(RationalTrackBlock.AXIS, axis)));
          camera(mc, a, axis.unit(1));
        });
    matrix.add(
        mc -> {
          require(
              RationalTrackGeometry.span(mc.level, a, axis).length() == 1,
              "Long-axis isolated node is not short");
          shot(mc, "30-short-1to6");
          server(
              mc,
              p ->
                  turn(
                      p, a, axis.offset(a, 3, 81), p.serverLevel().getBlockState(a), axis.unit(1)));
        });
    matrix.add(
        mc -> {
          require(
              RationalStraightLinks.mask(mc.level, axis.offset(a, 1, 81)) == 3,
              "Long chain missing client link state");
          server(mc, p -> p.teleportTo(-13, 87, 8));
          mc.player.setYRot(0);
          mc.player.setXRot(48);
        });
    matrix.add(
        mc -> {
          shot(mc, "31-expanded-1to6-chain");
          server(mc, p -> p.serverLevel().destroyBlock(axis.offset(a, 1, 81), false));
        });
    matrix.add(
        mc -> {
          require(
              RationalTrackGeometry.span(mc.level, a, axis).length() == 1,
              "Removed neighbor did not retract client model");
          require(
              RationalStraightLinks.mask(mc.level, axis.offset(a, 2, 81)) == 2,
              "Removal changed wrong side");
          shot(mc, "32-retracted-1to6");
        });
  }

  private static PreviewSnapshot expect(PreviewSnapshot.Mode mode, String angle) {
    var snapshot = RationalTrackPreview.snapshot();
    require(snapshot != null, "HUD snapshot missing");
    require(snapshot.mode() == mode, "Wrong preview mode: " + snapshot.mode());
    require(
        TrackAngleDisplay.of(snapshot.axis()).angle().equals(angle),
        "Wrong actual axis: " + snapshot.axis());
    return snapshot;
  }

  private static void buildLocaleMatrix() {
    matrix.add(
        mc -> {
          server(
              mc,
              p ->
                  p.serverLevel()
                      .setBlockAndUpdate(
                          PAD,
                          com.damoc.morerailangle.registry.MRAContent.RATIONAL_TRACK_ANCHOR
                              .get()
                              .defaultBlockState()
                              .setValue(RationalTrackBlock.AXIS, RationalAxis.X2_Z1)));
          camera(mc, PAD);
        });
    matrix.add(
        mc -> {
          if (!mc.getLanguageManager().getSelected().equals("zh_cn")) {
            mc.getLanguageManager().setSelected("zh_cn");
            mc.options.languageCode = "zh_cn";
            pending = mc.reloadResourcePacks();
          }
        });
    matrix.add(
        mc -> {
          mc.options.guiScale().set(2);
          mc.resizeDisplay();
        });
    matrix.add(
        mc -> {
          expect(PreviewSnapshot.Mode.EXISTING, "26.565°");
          require(
              net.minecraft.network.chat.Component.translatable(
                      "message.morerailangle.horizontal_angle")
                  .getString()
                  .equals("水平角度"),
              "Chinese label not loaded");
          shot(mc, "22-chinese-hud-clean");
        });
    matrix.add(
        mc -> {
          mc.getLanguageManager().setSelected("en_us");
          mc.options.languageCode = "en_us";
          pending = mc.reloadResourcePacks();
        });
  }

  private static void freshTrack(Minecraft mc) {
    server(
        mc,
        p -> {
          p.setItemInHand(InteractionHand.MAIN_HAND, TrackMaterial.ANDESITE.asStack());
          p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        });
  }

  private static void selectSource(Minecraft mc, boolean rational) {
    server(
        mc,
        p -> {
          var state =
              rational
                  ? com.damoc.morerailangle.registry.MRAContent.RATIONAL_TRACK_ANCHOR
                      .get()
                      .defaultBlockState()
                      .setValue(RationalTrackBlock.AXIS, RationalAxis.X2_Z1)
                  : com.simibubi.create.AllBlocks.TRACK
                      .getDefaultState()
                      .setValue(TrackBlock.SHAPE, TrackShape.XO);
          p.serverLevel().setBlockAndUpdate(PAD, state);
          var stack = TrackMaterial.ANDESITE.asStack();
          require(
              TrackBlockItem.select(
                  p.serverLevel(),
                  PAD,
                  rational ? RationalAxis.X2_Z1.unit(1) : new Vec3(1, 0, 0),
                  stack),
              "Matrix source selection");
          p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        });
  }

  private static void buildMatrix() {
    matrix.add(
        mc -> {
          freshTrack(mc);
          camera(mc, PAD);
        });
    var axes =
        new Vec3[] {
          new Vec3(1, 0, 0),
          new Vec3(0, 0, 1),
          new Vec3(1, 0, 1),
          new Vec3(2, 0, 1),
          new Vec3(1, 0, 2),
          new Vec3(-1, 0, 2),
          new Vec3(-2, 0, 1),
          new Vec3(3, 0, 1),
          new Vec3(4, 0, 3),
          new Vec3(6, 0, 1),
          new Vec3(1, 0, 6)
        };
    for (int i = 0; i < axes.length; i++) {
      final int id = i;
      final Vec3 axis = axes[i];
      matrix.add(mc -> camera(mc, PAD, axis));
      matrix.add(
          mc -> {
            expect(PreviewSnapshot.Mode.STANDALONE, TrackAngleDisplay.of(axis).angle());
            shot(mc, "10-axis-" + id);
          });
    }
    if (!SKIP_LOCK) addLockMatrix();
    // The placement state's automatic terrain slope, not the raw horizontal view, drives the HUD.
    matrix.add(
        mc -> {
          server(
              mc,
              p -> p.serverLevel().setBlockAndUpdate(PAD.east(), Blocks.STONE.defaultBlockState()));
          camera(mc, PAD, new Vec3(1, 0, 0));
        });
    matrix.add(
        mc -> {
          var snapshot = expect(PreviewSnapshot.Mode.STANDALONE, "0°");
          require(snapshot.axis().y != 0, "Native automatic slope not captured");
          shot(mc, "11-stock-slope-placement");
          server(
              mc,
              p -> p.serverLevel().setBlockAndUpdate(PAD.east(), Blocks.AIR.defaultBlockState()));
        });
    for (var shape :
        new TrackShape[] {TrackShape.XO, TrackShape.PD, TrackShape.AE, TrackShape.AS}) {
      matrix.add(
          mc -> {
            server(
                mc,
                p ->
                    p.serverLevel()
                        .setBlockAndUpdate(
                            PAD,
                            com.simibubi.create.AllBlocks.TRACK
                                .getDefaultState()
                                .setValue(TrackBlock.SHAPE, shape)));
            camera(mc, PAD, new Vec3(1, 0, 1));
          });
      matrix.add(
          mc -> {
            expect(
                PreviewSnapshot.Mode.EXISTING,
                TrackAngleDisplay.of(shape.getAxes().getFirst()).angle());
            shot(mc, "12-existing-" + shape);
          });
    }
    for (var axis : RationalAxis.values()) {
      matrix.add(
          mc -> {
            server(
                mc,
                p -> {
                  p.serverLevel()
                      .removeBlock(
                          PAD,
                          false); // Fresh fixture; lane data now belongs to the BE, not AXIS alone.
                  p.serverLevel()
                      .setBlockAndUpdate(
                          PAD,
                          com.damoc.morerailangle.registry.MRAContent.RATIONAL_TRACK_ANCHOR
                              .get()
                              .defaultBlockState()
                              .setValue(RationalTrackBlock.AXIS, axis));
                });
            camera(mc, PAD, new Vec3(1, 0, 1));
          });
      matrix.add(
          mc -> {
            expect(PreviewSnapshot.Mode.EXISTING, TrackAngleDisplay.of(axis.vector()).angle());
            shot(mc, "13-existing-" + axis);
          });
    }
    for (int scale : new int[] {1, 2, 3, 0}) {
      matrix.add(
          mc -> {
            mc.options.guiScale().set(scale);
            mc.resizeDisplay();
          });
      matrix.add(
          mc -> {
            require(RationalTrackPreview.snapshot() != null, "Scale hid HUD");
            shot(mc, "14-gui-" + scale);
          });
    }
    matrix.add(
        mc -> {
          mc.options.guiScale().set(1);
          org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 120, 240);
          mc.resizeDisplay();
        });
    matrix.add(
        mc -> {
          shot(mc, "15-narrow-wrapped");
          org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1280, 800);
          mc.options.guiScale().set(2);
          mc.resizeDisplay();
        });
    addContextMatrix();
  }

  private static void addContextMatrix() {
    matrix.add(
        mc -> {
          mc.options.hideGui = true;
          require(RationalTrackPreview.snapshot() == null, "F1 retained HUD");
        });
    matrix.add(
        mc -> {
          mc.options.hideGui = false;
          mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
          require(RationalTrackPreview.snapshot() == null, "Inventory retained HUD");
        });
    matrix.add(
        mc -> {
          mc.setScreen(null);
          server(mc, p -> p.setGameMode(GameType.SPECTATOR));
        });
    matrix.add(
        mc -> {
          require(RationalTrackPreview.snapshot() == null, "Spectator retained HUD");
          server(mc, p -> p.setGameMode(GameType.CREATIVE));
        });
    matrix.add(
        mc -> {
          freshTrack(mc);
          camera(mc, PAD);
        });
    matrix.add(
        mc -> {
          require(RationalTrackPreview.snapshot() != null, "HUD did not recover");
          mc.player.setXRot(-90);
        });
    matrix.add(
        mc -> {
          require(RationalTrackPreview.snapshot() == null, "Miss retained HUD");
          camera(mc, PAD);
        });
    matrix.add(
        mc ->
            server(
                mc,
                p -> {
                  // Offhand uses BlockItem placement, not main-hand selection of this node.
                  // Remove the previous axis fixture so the new placement context is valid.
                  p.serverLevel().removeBlock(PAD, false);
                  p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blocks.STONE));
                  p.setItemInHand(InteractionHand.OFF_HAND, TrackMaterial.ANDESITE.asStack());
                }));
    matrix.add(
        mc -> {
          require(
              RationalTrackPreview.snapshot() != null
                  && RationalTrackPreview.snapshot().hand() == InteractionHand.OFF_HAND,
              "Native offhand preview fallback lost");
          server(
              mc,
              p -> p.setItemInHand(InteractionHand.MAIN_HAND, TrackMaterial.ANDESITE.asStack()));
        });
    matrix.add(
        mc -> {
          require(
              RationalTrackPreview.snapshot() != null
                  && RationalTrackPreview.snapshot().hand() == InteractionHand.MAIN_HAND,
              "Main hand not preferred");
          server(
              mc,
              p -> {
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
              });
        });
    matrix.add(
        mc -> {
          require(RationalTrackPreview.snapshot() == null, "Unequipped HUD retained");
          freshTrack(mc);
        });
    matrix.add(
        mc -> {
          selectSource(mc, false);
          camera(mc, PAD.offset(8, 0, 8), new Vec3(0, 0, 1));
        });
    matrix.add(
        mc -> {
          matrixInfo = expect(PreviewSnapshot.Mode.CONNECTING, "90°").placement();
          require(
              ((PlacementInfoAccessor) (Object) matrixInfo).morerailangle$isValid(),
              "Stock preview invalid");
          require(stablePreviewTicks >= 10, "Stock fixed target recalculated");
          shot(mc, "16-stock-connection");
          RationalPreviewCache.worldRevision++;
        });
    matrix.add(
        mc -> {
          require(
              RationalTrackPreview.snapshot().placement() == matrixInfo,
              "Rational world revision invalidated pure stock preview");
          selectSource(mc, true);
          camera(mc, PAD.offset(10, 0, 20), new Vec3(0, 0, 1));
        });
    matrix.add(
        mc -> {
          matrixInfo = expect(PreviewSnapshot.Mode.CONNECTING, "90°").placement();
          require(
              ((PlacementInfoAccessor) (Object) matrixInfo).morerailangle$isValid(),
              "Mixed preview invalid");
          shot(mc, "17-default-radius");
          mc.options.keySprint.setDown(true);
        });
    matrix.add(
        mc -> {
          var current =
              (PlacementInfoAccessor)
                  (Object) expect(PreviewSnapshot.Mode.CONNECTING, "90°").placement();
          var previous = (PlacementInfoAccessor) (Object) matrixInfo;
          require(
              current.morerailangle$isValid()
                  && current.morerailangle$getEnd1Extent() < previous.morerailangle$getEnd1Extent(),
              "Ctrl did not shorten straight prefix");
          require(
              current.morerailangle$getCurve().getRadius()
                  > previous.morerailangle$getCurve().getRadius(),
              "Ctrl radius did not grow");
          shot(mc, "18-ctrl-radius");
          mc.options.keySprint.setDown(false);
        });
    matrix.add(
        mc -> {
          var current =
              (PlacementInfoAccessor) (Object) RationalTrackPreview.snapshot().placement();
          require(
              current.morerailangle$getEnd1Extent()
                  == ((PlacementInfoAccessor) (Object) matrixInfo).morerailangle$getEnd1Extent(),
              "Ctrl release retained stale plan");
          camera(mc, PAD.offset(-4, 0, -2));
        });
    matrix.add(
        mc -> {
          var snapshot = expect(PreviewSnapshot.Mode.CONNECTING, "26.565°");
          require(
              TrackAngleDisplay.of(snapshot.axis()).ratio().equals("ΔX:ΔZ = -2:-1"),
              "Reverse direction follows view not displacement");
          shot(mc, "19-reverse");
          camera(mc, PAD);
        });
    matrix.add(
        mc -> {
          var snapshot = expect(PreviewSnapshot.Mode.CONNECTING, "26.565°");
          require(
              !((PlacementInfoAccessor) (Object) snapshot.placement()).morerailangle$isValid(),
              "Zero length unexpectedly valid");
          shot(mc, "20-invalid-angle");
        });
    matrix.add(
        mc -> {
          mc.player.input.shiftKeyDown = true;
          mc.player.setShiftKeyDown(true);
          mc.player.connection.send(
              new net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket(
                  mc.player,
                  net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action
                      .PRESS_SHIFT_KEY));
          useHit(mc);
          mc.player.connection.send(
              new net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket(
                  mc.player,
                  net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action
                      .RELEASE_SHIFT_KEY));
          mc.player.input.shiftKeyDown = false;
          mc.player.setShiftKeyDown(false);
        });
    matrix.add(
        mc -> {
          require(
              !mc.player.getMainHandItem().has(AllDataComponents.TRACK_CONNECTING_FROM),
              "Sneak clear did not clear selection");
          mc.player.setShiftKeyDown(false);
          expect(PreviewSnapshot.Mode.EXISTING, "26.565°");
          shot(mc, "21-selection-cleared");
        });
    matrix.add(
        mc -> {
          mc.getLanguageManager().setSelected("zh_cn");
          mc.options.languageCode = "zh_cn";
          pending = mc.reloadResourcePacks();
        });
    matrix.add(
        mc -> {
          expect(PreviewSnapshot.Mode.EXISTING, "26.565°");
          require(
              net.minecraft.network.chat.Component.translatable(
                      "message.morerailangle.horizontal_angle")
                  .getString()
                  .equals("水平角度"),
              "Chinese label not loaded");
          shot(mc, "22-chinese-hud");
          mc.getLanguageManager().setSelected("en_us");
          mc.options.languageCode = "en_us";
          pending = mc.reloadResourcePacks();
        });
  }

  private static int lockIndex, hotbar;

  private static void addLockMatrix() {
    matrix.add(
        mc -> {
          org.lwjgl.glfw.GLFW.glfwFocusWindow(mc.getWindow().getWindow());
          PreciseAngleControl.KEY.setDown(false);
          camera(mc, PAD, RationalAxis.X4_Z3.unit(1));
        });
    matrix.add(
        mc -> {
          expect(PreviewSnapshot.Mode.STANDALONE, "36.870°");
          require(mc.isWindowActive(), "Alt fixture needs a focused client window");
          hotbar = mc.player.getInventory().selected;
          PreciseAngleControl.KEY.setDown(true);
        });
    matrix.add(
        mc -> {
          var lock = AngleLockState.get(mc.player);
          require(
              lock != null
                  && lock.axis() == TrackAngleResolver.indexOf(RationalAxis.X4_Z3.vector())
                  && lock.confirmed(),
              "Alt did not lock/ack actual candidate: focus="
                  + mc.isWindowActive()
                  + ", key="
                  + PreciseAngleControl.KEY.isDown()
                  + ", state="
                  + lock);
          lockIndex = lock.axis();
          camera(mc, PAD, new Vec3(0, 0, 1));
        });
    matrix.add(
        mc -> {
          expect(PreviewSnapshot.Mode.STANDALONE, "36.870°");
          for (int i = 0; i < 13; i++) {
            var event =
                new net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent(
                    0, 1, false, false, false, 200, 200);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
            require(event.isCanceled(), "Alt did not consume native scrolling event");
          }
          lockIndex = Math.floorMod(lockIndex + 13, 20);
          require(AngleLockState.pending(mc.player), "New sequence was not pending");
          require(
              mc.gameMode.useItemOn(
                      mc.player, InteractionHand.MAIN_HAND, (BlockHitResult) mc.hitResult)
                  == net.minecraft.world.InteractionResult.FAIL,
              "Unconfirmed placement was sent");
        });
    matrix.add(
        mc -> {
          require(mc.level.isEmptyBlock(PAD), "Pending click was queued or placed");
          require(mc.player.getInventory().selected == hotbar, "Scroll changed hotbar");
          var lock = AngleLockState.get(mc.player);
          require(lock.confirmed() && lock.axis() == lockIndex, "Latest sequence not acknowledged");
          var c = TrackAngleResolver.candidates().get(lockIndex);
          expect(
              PreviewSnapshot.Mode.STANDALONE,
              TrackAngleDisplay.of(new Vec3(c.stepX(), 0, c.stepZ())).angle());
          shot(mc, "23-locked-angle");
          useHit(mc);
        });
    matrix.add(
        mc -> {
          var state = mc.level.getBlockState(PAD);
          require(state.getBlock() instanceof ITrackBlock, "Confirmed click did not place");
          var axis = ((ITrackBlock) state.getBlock()).getTrackAxes(mc.level, PAD, state).getFirst();
          require(TrackAngleResolver.indexOf(axis) == lockIndex, "Server placed a different axis");
          PreciseAngleControl.KEY.setDown(false);
          server(mc, p -> p.serverLevel().removeBlock(PAD, false));
        });
    matrix.add(
        mc -> {
          require(
              AngleLockState.get(mc.player).axis() == -1 && !AngleLockState.pending(mc.player),
              "Release not synchronized");
          expect(PreviewSnapshot.Mode.STANDALONE, "90°");
          PreciseAngleControl.KEY.setDown(true);
        });
    matrix.add(
        mc -> {
          mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
        });
    matrix.add(
        mc -> {
          require(AngleLockState.get(mc.player).axis() == -1, "Screen retained lock");
          mc.setScreen(null);
        });
    matrix.add(
        mc -> {
          PreciseAngleControl.KEY.setDown(false);
        });
  }

  private static void turn(
      net.minecraft.server.level.ServerPlayer player,
      BlockPos start,
      BlockPos target,
      net.minecraft.world.level.block.state.BlockState state,
      Vec3 axis) {
    ItemStack stack = TrackMaterial.ANDESITE.asStack();
    require(
        TrackBlockItem.select(player.serverLevel(), start, axis, stack),
        "Cannot select transition source");
    var info =
        TrackPlacement.tryConnect(player.serverLevel(), player, target, state, stack, false, false);
    var access = (com.damoc.morerailangle.mixin.PlacementInfoAccessor) (Object) info;
    require(
        access.morerailangle$isValid(),
        "Mixed visual transition: " + access.morerailangle$getMessage());
  }
}
