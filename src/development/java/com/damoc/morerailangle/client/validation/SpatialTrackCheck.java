/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client.validation;

import com.damoc.morerailangle.development.spatial.*;
import com.simibubi.create.Create;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Real client runner. A screenshot or normal shutdown never substitutes for numerical success. */
@EventBusSubscriber(modid = "morerailangle_development", value = Dist.CLIENT)
public final class SpatialTrackCheck {
  private static int stage, ticks;
  private static CompletableFuture<?> pending;
  private static final List<com.simibubi.create.content.trains.station.StationBlockEntity>
      stations = new ArrayList<>();
  private static final List<String> acceptanceFailures = new ArrayList<>();
  private static final Set<String> photographs = new HashSet<>();
  private static String photograph;
  private static int photographDelay;

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post event) {
    if (!SpatialTrackContent.enabled() || stage < 0) return;
    var mc = Minecraft.getInstance();
    try {
      ClientValidationResult.checkInjectedFailure();
      if (stage == 0) {
        if (mc.screen != null
            && mc.screen.getClass().getSimpleName().equals("AccessibilityOnboardingScreen"))
          mc.setScreen(new TitleScreen());
        if (!(mc.screen instanceof TitleScreen) || mc.getOverlay() != null) return;
        stage = 1;
        mc.options.pauseOnLostFocus = false;
        dev.engine_room.flywheel.impl.NeoForgeFlwConfig.INSTANCE.client.backend.set(
            System.getProperty("morerailangle.spatialBackend", "DEFAULT"));
        mc.options.renderDistance().set(6);
        mc.options.framerateLimit().set(60);
        mc.options.hideGui = true;
        mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
        org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1280, 800);
        String name = "MRA-spatial-" + System.currentTimeMillis();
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
      if (++ticks < 40 && stage != 3) return;
      if (stage != 3) ticks = 0;
      switch (stage) {
        case 1 -> {
          stage = 2;
          pending =
              mc.getSingleplayerServer()
                  .submit(
                      () -> {
                        var level = mc.getSingleplayerServer().overworld();
                        level.setDayTime(6000);
                        for (boolean roll : new boolean[] {false, true}) {
                          var fixture = SpatialRoutes.build(level, roll);
                          try {
                            SpatialChecks.geometry(fixture);
                          } catch (IllegalStateException failure) {
                            if (!roll
                                || !failure
                                    .getMessage()
                                    .startsWith("Native primary/secondary normal disagreement="))
                              throw failure;
                            // Continue collecting independent train evidence, but never convert
                            // this into PASS.
                            acceptanceFailures.add(failure.getMessage());
                            Create.LOGGER.error(
                                "SPATIAL GEOMETRY GATE FAILED: {}", failure.getMessage());
                          }
                          stations.add(SpatialTrainFixture.prepare(level, roll, roll ? 2 : 1));
                        }
                        var player =
                            mc.getSingleplayerServer()
                                .getPlayerList()
                                .getPlayer(mc.player.getUUID());
                        player.getAbilities().flying = true;
                        player.onUpdateAbilities();
                        player.teleportTo(70, 100, -38);
                      });
          mc.player.setYRot(0);
          mc.player.setXRot(0);
        }
        case 2 -> {
          boolean expectedOff =
              System.getProperty("morerailangle.spatialBackend", "DEFAULT").equals("flywheel:off");
          SpatialChecks.require(
              dev.engine_room.flywheel.api.backend.BackendManager.isBackendOn() != expectedOff,
              "Requested rendering backend not active");
          Create.LOGGER.info(
              "SPATIAL BACKEND: {}",
              dev.engine_room.flywheel.impl.BackendManagerImpl.getBackendString());
          stage = 3;
          pending =
              mc.getSingleplayerServer()
                  .submit(
                      () -> {
                        var level = mc.getSingleplayerServer().overworld();
                        var climb = SpatialTrainFixture.assemble(level, stations.get(0), 1, false);
                        var roll = SpatialTrainFixture.assemble(level, stations.get(1), 2, true);
                        SpatialTestSession.start(
                            level.getServer(),
                            List.of(
                                new SpatialJourney(climb, false), new SpatialJourney(roll, true)));
                      });
        }
        case 3 -> {
          if (SpatialTestSession.failure != null)
            throw new IllegalStateException(SpatialTestSession.failure);
          if (ticks % 40 == 0) Create.LOGGER.info("SPATIAL CLIENT: {}", SpatialTestSession.status);
          if (photograph != null) {
            if (++photographDelay >= 30) {
              var carriage =
                  Create.RAILWAYS.sided(mc.level).trains.values().stream()
                      .filter(
                          t ->
                              SpatialTrainFixture.owns(t)
                                  && photograph.contains(
                                      t.name.getString().contains("roll") ? "roll" : "climb"))
                      .flatMap(t -> t.carriages.stream())
                      .map(c -> c.anyAvailableEntity())
                      .filter(Objects::nonNull)
                      .findFirst()
                      .orElseThrow(
                          () ->
                              new IllegalStateException(
                                  "No synchronized native carriage in photo: " + photograph));
              var pose = SpatialPose.get(carriage);
              SpatialChecks.require(
                  pose != null && pose.sample(1) != null, "Client pose not reconstructed");
              Vec3 expectedUp =
                  photograph.endsWith("floor")
                      ? new Vec3(0, 1, 0)
                      : photograph.endsWith("ceiling")
                          ? new Vec3(0, -1, 0)
                          : photograph.contains("climb") ? new Vec3(-1, 0, 0) : new Vec3(0, 0, -1);
              double error =
                  Math.toDegrees(
                      Math.acos(
                          Math.clamp(
                              pose.sample(1).body().rotate(new Vec3(0, 1, 0)).dot(expectedUp),
                              -1,
                              1)));
              if (error > 1)
                acceptanceFailures.add(
                    photograph + " client platform orientation error=" + error + " degrees");
              if (pose.maximumJump() > Math.toRadians(10))
                acceptanceFailures.add(
                    photograph + " client pose jump=" + Math.toDegrees(pose.maximumJump()));
              SpatialChecks.require(
                  SpatialRenderEvidence.bodies > 0 && SpatialRenderEvidence.bogeys > 0,
                  "Native render hooks not exercised");
              for (boolean front : new boolean[] {true, false}) {
                var bogey =
                    front
                        ? carriage.getCarriage().leadingBogey()
                        : carriage.getCarriage().trailingBogey();
                var frame = front ? pose.sample(1).front() : pose.sample(1).back();
                var offset =
                    com.simibubi.create.AllBlocks.SMALL_BOGEY
                        .get()
                        .getConnectorAnchorOffset(false)
                        .multiply(1, 1, front ? -1 : 1);
                Vec3 expected = frame.toWorld(new Vec3(-offset.z, offset.y, offset.x));
                Vec3 actual = bogey.couplingAnchors.get(front);
                SpatialChecks.require(
                    actual != null && actual.distanceTo(expected) < 1e-4,
                    "Visible coupling anchor differs from frame");
              }
              Create.LOGGER.info(
                  "SPATIAL PHOTO {} up={} clientMaxJumpDeg={} bodyCalls={} bogeyCalls={}",
                  photograph,
                  pose.sample(1).body().rotate(new Vec3(0, 1, 0)),
                  Math.toDegrees(pose.maximumJump()),
                  SpatialRenderEvidence.bodies,
                  SpatialRenderEvidence.bogeys);
              shot(mc, photograph);
              photographs.add(photograph);
              photograph = null;
            }
          } else {
            for (var view : SpatialTestSession.views) {
              String name = "spatial-" + view.name() + "-" + view.platform();
              if (photographs.contains(name)) continue;
              photograph = name;
              photographDelay = 0;
              var target = view.position().add(-2, 0, 0);
              var eye = target.add(4, 3, -18);
              var delta = target.subtract(eye);
              float yaw = (float) -Math.toDegrees(Math.atan2(delta.x, delta.z));
              float pitch =
                  (float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)));
              mc.player.setYRot(yaw);
              mc.player.setXRot(pitch);
              pending =
                  mc.getSingleplayerServer()
                      .submit(
                          () -> {
                            var player =
                                mc.getSingleplayerServer()
                                    .getPlayerList()
                                    .getPlayer(mc.player.getUUID());
                            player.teleportTo(eye.x, eye.y - player.getEyeHeight(), eye.z);
                            player.setYRot(yaw);
                            player.setXRot(pitch);
                          });
              break;
            }
          }
          if (SpatialTestSession.done) {
            stage = -1;
            ClientValidationResult.finish(
                mc,
                "FAIL: completed native wheel travel assertions, but acceptance remains blocked: "
                    + acceptanceFailures
                    + "; reload, collision contact and both render backends still require verification");
          }
        }
      }
    } catch (Throwable t) {
      Create.LOGGER.error("SPATIAL CLIENT FAILED", t);
      if (mc.level != null && mc.getOverlay() == null) shot(mc, "spatial-failure");
      stage = -1;
      ClientValidationResult.finish(mc, "FAIL: " + t);
    }
  }

  private static void shot(Minecraft mc, String name) {
    Screenshot.grab(
        mc.gameDirectory,
        name + ".png",
        mc.getMainRenderTarget(),
        c -> Create.LOGGER.info("SPATIAL SCREENSHOT: {}", c.getString()));
  }
}
