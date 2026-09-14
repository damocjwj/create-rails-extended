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
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.trains.track.*;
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

/** Development-only, fresh-world stock 90-degree placement via real client use-item packets. */
@EventBusSubscriber(modid = "morerailangle_development", value = Dist.CLIENT)
public final class CurveLatencyCheck {
  private static int stage, ticks;
  private static long clicked;
  private static CompletableFuture<?> pending;
  private static TrackBlockEntity observed;
  private static net.minecraft.nbt.CompoundTag update;
  private static Object restoredVisual;
  private static final BlockPos P = new BlockPos(0, 81, 0), Q = P.offset(12, 0, 12);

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
    server(
        mc,
        p -> {
          p.getAbilities().flying = true;
          p.onUpdateAbilities();
          p.teleportTo(
              pos.getX() + .5 - direction.x * 1.5, 83.2, pos.getZ() + .5 - direction.z * 1.5);
        });
    mc.player.setYRot((float) -Math.toDegrees(Math.atan2(direction.x, direction.z)));
    mc.player.setXRot(
        (float) Math.toDegrees(Math.atan2(83.2 + mc.player.getEyeHeight() - 81, 1.5)));
  }

  private static void click(Minecraft mc, BlockPos expected) {
    require(
        mc.hitResult instanceof BlockHitResult hit
            && hit.getType() == HitResult.Type.BLOCK
            && hit.getBlockPos().equals(expected),
        "Actual ray missed " + expected + ": " + mc.hitResult);
    MoreRailAngle.LOGGER.info("LATENCY CHECK CLICK {}", expected);
    mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, (BlockHitResult) mc.hitResult);
  }

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post event) {
    if (!Boolean.getBoolean("morerailangle.curveLatencyCheck") || stage < 0) return;
    var mc = Minecraft.getInstance();
    try {
      ClientValidationResult.checkInjectedFailure();
      if (stage == 0) {
        if (!(mc.screen instanceof TitleScreen)) return;
        stage = 1;
        mc.options.pauseOnLostFocus = false;
        String name = "MRA-curve-latency-" + System.currentTimeMillis();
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
      if (stage == 7) {
        if (++ticks > 600) throw new IllegalStateException("No client curve after 600 ticks");
        for (BlockPos pos : BlockPos.betweenClosed(P, Q))
          if (mc.level.getBlockEntity(pos) instanceof TrackBlockEntity be
              && be.getConnections().values().stream().anyMatch(BezierConnection::isPrimary)) {
            MoreRailAngle.LOGGER.info(
                "LATENCY CHECK client primary curve available ms={} owner={}",
                (System.nanoTime() - clicked) / 1_000_000.0,
                pos);
            observed = be;
            stage = 8;
            ticks = 0;
            break;
          }
        return;
      }
      if (++ticks < 40) return;
      ticks = 0;
      switch (stage++) {
        case 1 ->
            server(
                mc,
                p -> {
                  var level = p.serverLevel();
                  for (BlockPos pos : BlockPos.betweenClosed(-8, 80, -8, 24, 80, 24))
                    level.setBlockAndUpdate(pos, Blocks.SMOOTH_STONE.defaultBlockState());
                  level.setBlockAndUpdate(
                      P,
                      AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, TrackShape.XO));
                  level.setBlockAndUpdate(
                      Q,
                      AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, TrackShape.ZO));
                  p.setItemInHand(InteractionHand.MAIN_HAND, TrackMaterial.ANDESITE.asStack());
                  level.setDayTime(6000);
                });
        case 2 -> {
          mc.setScreen(null);
          camera(mc, P, new Vec3(1, 0, 0));
        }
        case 3 -> click(mc, P);
        case 4 -> {
          require(
              mc.player.getMainHandItem().has(AllDataComponents.TRACK_CONNECTING_FROM),
              "Source not selected");
          camera(mc, Q, new Vec3(0, 0, 1));
        }
        case 5 -> {} // settle real preview and loaded target chunk
        case 6 -> {
          clicked = System.nanoTime();
          click(mc, Q);
        }
        case 8 -> {
          net.minecraft.client.Screenshot.grab(
              mc.gameDirectory, "mra-latency.png", mc.getMainRenderTarget(), c -> {});
          update = observed.getUpdateTag(mc.level.registryAccess());
          dev.engine_room.flywheel.api.visualization.VisualizationManager.get(mc.level)
              .blockEntities()
              .queueRemove(observed);
        }
        case 9 -> {
          require(visual(mc) == null, "Controlled missing-visual test did not remove the visual");
          // Controlled lifecycle regression, not a claim that normal placement always races.
          observed.handleUpdateTag(update, mc.level.registryAccess());
        }
        case 10 -> {
          boolean restored = visual(mc) != null;
          MoreRailAngle.LOGGER.info("LATENCY CHECK MISSING_VISUAL_RESTORED={}", restored);
          if (Boolean.getBoolean("morerailangle.expectVisualRecovery"))
            require(restored, "Connection update did not recover missing visual");
          restoredVisual = visual(mc);
          observed.handleUpdateTag(update, mc.level.registryAccess());
          observed.handleUpdateTag(update, mc.level.registryAccess());
        }
        case 11 -> {
          require(
              visual(mc) == restoredVisual,
              "Repeated updates replaced/duplicated the registered visual");
          MoreRailAngle.LOGGER.info("LATENCY CHECK IDEMPOTENT_REGISTRATION=true");
          MoreRailAngle.LOGGER.info(
              "LATENCY CHECK COMPLETE (inspect trace for renderer/visual timing)");
          stage = -1;
          ClientValidationResult.finish(
              mc,
              "PASS: curve lifecycle assertions; inspect trace for renderer timing; expectVisualRecovery="
                  + Boolean.getBoolean("morerailangle.expectVisualRecovery"));
        }
      }
    } catch (Throwable failure) {
      stage = -1;
      MoreRailAngle.LOGGER.error("LATENCY CHECK FAILED", failure);
      ClientValidationResult.finish(mc, "FAIL: " + failure);
    }
  }

  private static Object visual(Minecraft mc) {
    var manager =
        (dev.engine_room.flywheel.impl.visualization.VisualManagerImpl<?, ?>)
            dev.engine_room.flywheel.api.visualization.VisualizationManager.get(mc.level)
                .blockEntities();
    return ((dev.engine_room.flywheel.impl.visualization.storage.BlockEntityStorage)
            manager.getStorage())
        .visualAtPos(observed.getBlockPos().asLong());
  }
}
