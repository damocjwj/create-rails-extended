/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client.validation;

import com.damoc.morerailangle.client.RationalTrackPreview;
import com.damoc.morerailangle.client.SpatialPassengerCamera;
import com.damoc.morerailangle.development.spatial.*;
import com.damoc.morerailangle.track.spatial.SpatialCameraMath;
import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.damoc.morerailangle.track.spatial.SpatialFrame;
import com.damoc.morerailangle.track.spatial.SpatialPlane;
import com.damoc.morerailangle.track.spatial.SpatialPose;
import com.damoc.morerailangle.track.spatial.SpatialTrackSmoothing;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.Create;
import com.simibubi.create.content.contraptions.ContraptionHandlerClient;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackBlockOutline;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackPlacement;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;

/** Real client runner verifying geometry, travel, collision, save/reload, and both backends. */
@EventBusSubscriber(modid = "morerailangle_development", value = Dist.CLIENT)
public final class SpatialTrackCheck {
  private static int stage, ticks;
  private static CompletableFuture<?> pending;
  private static String worldName;
  private static final List<StationBlockEntity> stations = new ArrayList<>();
  private static final Set<String> photographs = new HashSet<>();
  private static final Map<String, Vec3> preReloadUp = new HashMap<>();
  private static boolean collisionChecked;
  private static boolean reloaded;
  private static volatile boolean disconnectQueued;
  private static volatile boolean readyToDisconnect;
  private static int reloadWaitTicks;
  private static String photograph;
  private static int photographDelay;
  private static volatile boolean contactPending;
  private static volatile String contactError;
  private static volatile ArmorStand contactInside;
  private static volatile ArmorStand contactControl;
  private static volatile Vec3 contactInsideStart;
  private static volatile Vec3 contactControlStart;
  private static int contactTicks;
  private static boolean seatedChecked;
  private static SpatialHelixRoutes.HelixFixture innerHelix;
  private static SpatialHelixRoutes.HelixFixture outerHelix;
  private static int helixPhotoStage;
  private static int helixDelay;
  private static boolean helixVerified;

  @SubscribeEvent
  public static void tick(ClientTickEvent.Post event) {
    if (!SpatialTrackContent.enabled() || stage < 0) return;
    var mc = Minecraft.getInstance();
    try {
      ClientValidationResult.checkInjectedFailure();
      if (stage == 0) {
        if (mc.screen != null
            && mc.screen.getClass().getSimpleName().equals("AccessibilityOnboardingScreen")) {
          mc.setScreen(new TitleScreen());
        }
        if (!(mc.screen instanceof TitleScreen) || mc.getOverlay() != null) return;
        stage = 1;
        mc.options.pauseOnLostFocus = false;
        dev.engine_room.flywheel.impl.NeoForgeFlwConfig.INSTANCE.client.backend.set(
            System.getProperty("morerailangle.spatialBackend", "DEFAULT"));
        mc.options.renderDistance().set(12);
        mc.options.simulationDistance().set(12);
        mc.options.framerateLimit().set(60);
        mc.options.hideGui = true;
        mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
        GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1280, 800);
        worldName = "MRA-spatial-" + System.currentTimeMillis();
        mc.createWorldOpenFlows()
            .createFreshLevel(
                worldName,
                new LevelSettings(
                    worldName,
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

      if (stage == 4) {
        // Wait for clean disconnect back to TitleScreen.
        if (mc.getSingleplayerServer() != null || mc.level != null) {
          return;
        }
        if (!(mc.screen instanceof TitleScreen)) {
          mc.setScreen(new TitleScreen());
        }
        if (++ticks < 40) return;
        ticks = 0;
        reloadWaitTicks = 0;
        stage = 5;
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
      if (++ticks < 40 && stage != 3 && stage != 5) return;
      if (stage != 3 && stage != 5) ticks = 0;

      switch (stage) {
        case 1 -> {
          stage = 2;
          SpatialPose.bodyRenders = 0;
          SpatialPose.bogeyRenders = 0;
          pending =
              mc.getSingleplayerServer()
                  .submit(
                      () -> {
                        var level = mc.getSingleplayerServer().overworld();
                        level.setDayTime(6000);
                        for (boolean roll : new boolean[] {false, true}) {
                          var fixture = SpatialRoutes.build(level, roll);
                          SpatialChecks.geometry(fixture);
                          stations.add(SpatialTrainFixture.prepare(level, roll, roll ? 2 : 1));
                        }
                        innerHelix =
                            SpatialHelixRoutes.buildInner(level, new BlockPos(0, 0, 300), null);
                        outerHelix =
                            SpatialHelixRoutes.buildOuter(level, new BlockPos(0, 0, 380), null);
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
                        level.setBlockAndUpdate(
                            new BlockPos(37, SpatialRoutes.HEIGHT + 3, SpatialRoutes.ROLL_Z),
                            AllBlocks.SEATS.get(DyeColor.RED).getDefaultState());
                        var roll = SpatialTrainFixture.assemble(level, stations.get(1), 2, true);
                        SpatialTestSession.start(
                            level.getServer(),
                            List.of(
                                new SpatialJourney(climb, false), new SpatialJourney(roll, true)));
                      });
        }
        case 3 -> {
          if (SpatialTestSession.failure != null) {
            throw new IllegalStateException(SpatialTestSession.failure);
          }
          if (ticks % 40 == 0) {
            Create.LOGGER.info("SPATIAL CLIENT: {}", SpatialTestSession.status);
          }
          if (photograph != null) {
            if (++photographDelay >= 30) {
              var carriage = findCarriage(mc, photograph.contains("roll"));
              var pose = SpatialPose.active(carriage);
              if (photograph.endsWith("floor")) {
                SpatialChecks.require(
                    pose == null || pose.sample(1) != null, "Invalid floor pose state");
              } else {
                SpatialChecks.require(
                    pose != null && pose.sample(1) != null,
                    "Client pose not reconstructed for " + photograph);
              }
              Vec3 actualUp =
                  pose != null
                      ? pose.sample(1).body().rotate(new Vec3(0, 1, 0))
                      : new Vec3(0, 1, 0);
              Vec3 expectedUp =
                  photograph.endsWith("floor")
                      ? new Vec3(0, 1, 0)
                      : photograph.endsWith("ceiling")
                          ? new Vec3(0, -1, 0)
                          : photograph.contains("climb") ? new Vec3(-1, 0, 0) : new Vec3(0, 0, -1);
              double error = Math.toDegrees(Math.acos(Math.clamp(actualUp.dot(expectedUp), -1, 1)));
              SpatialChecks.require(
                  error <= 1.0,
                  photograph + " client platform orientation error=" + error + " degrees");
              if (pose != null) {
                SpatialChecks.require(
                    pose.maximumJump() <= Math.toRadians(10),
                    photograph + " client pose jump=" + Math.toDegrees(pose.maximumJump()));
                SpatialChecks.require(
                    SpatialPose.bodyRenders > 0 && SpatialPose.bogeyRenders > 0,
                    "Native spatial render hooks not exercised");
                if (photograph.equals("spatial-roll-ceiling")) {
                  SpatialCameraMath.CameraAngles angles =
                      SpatialCameraMath.cameraEulerYXZ(pose.sample(1).body(), -90f, 0f);
                  SpatialChecks.require(
                      Math.abs(Math.abs(angles.roll()) - 180.0f) < 2.0f,
                      "Inverted ceiling camera roll expected ~180 deg, got " + angles.roll());
                }
                for (boolean front : new boolean[] {true, false}) {
                  var bogey =
                      front
                          ? carriage.getCarriage().leadingBogey()
                          : carriage.getCarriage().trailingBogey();
                  var frame = front ? pose.sample(1).front() : pose.sample(1).back();
                  var offset =
                      AllBlocks.SMALL_BOGEY
                          .get()
                          .getConnectorAnchorOffset(false)
                          .multiply(1, 1, front ? -1 : 1);
                  Vec3 expected = frame.toWorld(new Vec3(-offset.z, offset.y, offset.x));
                  Vec3 actual = bogey.couplingAnchors.get(front);
                  SpatialChecks.require(
                      actual != null && actual.distanceTo(expected) < 1e-4,
                      "Visible coupling anchor differs from frame");
                }
              }
              Create.LOGGER.info(
                  "SPATIAL PHOTO {} up={} bodyCalls={} bogeyCalls={}",
                  photograph,
                  actualUp,
                  SpatialPose.bodyRenders,
                  SpatialPose.bogeyRenders);
              shot(mc, photograph);
              photographs.add(photograph);
              photograph = null;
            }
          } else if (!contactPending
              && (collisionChecked || !photographs.contains("spatial-roll-ceiling"))) {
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

          if (contactError != null) {
            throw new IllegalStateException(contactError);
          }
          if (contactPending) {
            contactTicks++;
            if (contactTicks >= 4
                && !seatedChecked
                && mc.player.getVehicle() instanceof CarriageContraptionEntity cce) {
              mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
              mc.player.setYRot(-90f);
              mc.player.yRotO = -90f;
              mc.player.setXRot(0f);
              mc.player.xRotO = 0f;
              if (contactTicks >= 12) {
                float liveRoll = mc.gameRenderer.getMainCamera().getRoll();
                SpatialChecks.require(
                    Math.abs(Math.abs(liveRoll) - 180.0f) < 5.0f,
                    "Live seated ceiling Camera.getRoll() expected ~180 deg, got " + liveRoll);
                Create.LOGGER.info("SPATIAL SEATED CAMERA PASS: liveRoll={}", liveRoll);
                verifySeatedControlsRaycast(mc, cce);
                shot(mc, "spatial-roll-ceiling-seated");
                seatedChecked = true;
              }
            }
            if (contactTicks >= 16) {
              SpatialChecks.require(
                  seatedChecked, "Client player did not synchronize onto inverted ceiling seat");
              mc.options.setCameraType(CameraType.FIRST_PERSON);
              contactPending = false;
              var playerUuid = mc.player.getUUID();
              pending =
                  mc.getSingleplayerServer()
                      .submit(
                          () -> {
                            var serverPlayer =
                                mc.getSingleplayerServer().getPlayerList().getPlayer(playerUuid);
                            if (serverPlayer != null) {
                              serverPlayer.stopRiding();
                              serverPlayer.getAbilities().flying = true;
                              serverPlayer.onUpdateAbilities();
                              serverPlayer.teleportTo(100, 100, 80);
                            }
                            double insideMoved =
                                contactInside.position().distanceTo(contactInsideStart);
                            double controlMoved =
                                contactControl.position().distanceTo(contactControlStart);
                            contactInside.discard();
                            contactControl.discard();
                            if (insideMoved <= 0.05 || controlMoved >= 0.01) {
                              contactError =
                                  "Spatial client contact test failed: insideMoved="
                                      + insideMoved
                                      + " controlMoved="
                                      + controlMoved;
                            } else {
                              Create.LOGGER.info(
                                  "SPATIAL CONTACT PASS: insideMoved={} controlMoved={}",
                                  insideMoved,
                                  controlMoved);
                            }
                          });
            }
          }

          if (!collisionChecked && photographs.contains("spatial-roll-ceiling")) {
            collisionChecked = true;
            contactPending = true;
            contactTicks = 0;
            seatedChecked = false;
            var playerUuid = mc.player.getUUID();
            pending =
                mc.getSingleplayerServer()
                    .submit(
                        () -> {
                          var level = mc.getSingleplayerServer().overworld();
                          Train rollTrain = findServerTrain(true);
                          CarriageContraptionEntity cce =
                              rollTrain.carriages.getFirst().anyAvailableEntity();
                          SpatialPose pose = SpatialPose.active(cce);
                          SpatialChecks.require(
                              pose != null, "Roll carriage lost spatial pose before contact test");
                          var serverPlayer =
                              mc.getSingleplayerServer().getPlayerList().getPlayer(playerUuid);
                          if (serverPlayer != null) {
                            cce.addSittingPassenger(serverPlayer, 0);
                          }
                          SpatialFrame frame = pose.sample(1).body();
                          Vec3 insidePos =
                              frame.toWorld(new Vec3(-3.0, 1.8, 0.0)).subtract(0, 0.9875, 0);
                          Vec3 controlPos = frame.toWorld(new Vec3(-3.0, 6.0, 0.0));
                          ArmorStand inside =
                              new ArmorStand(level, insidePos.x, insidePos.y, insidePos.z);
                          inside.setNoGravity(true);
                          ArmorStand control =
                              new ArmorStand(level, controlPos.x, controlPos.y, controlPos.z);
                          control.setNoGravity(true);
                          level.addFreshEntity(inside);
                          level.addFreshEntity(control);
                          contactInside = inside;
                          contactControl = control;
                          contactInsideStart = insidePos;
                          contactControlStart = controlPos;
                        });
          }

          if (readyToDisconnect) {
            readyToDisconnect = false;
            reloaded = true;
            ticks = 0;
            stage = 4;
            mc.level.disconnect();
            mc.disconnect();
            mc.setScreen(new TitleScreen());
            return;
          }

          if (!reloaded
              && !disconnectQueued
              && !contactPending
              && collisionChecked
              && photographs.size() >= 6
              && !helixVerified) {
            stepHelixVerification(mc);
            return;
          }

          if (!reloaded
              && !disconnectQueued
              && !contactPending
              && collisionChecked
              && helixVerified
              && photographs.size() >= 6) {
            disconnectQueued = true;
            var playerUuid = mc.player.getUUID();
            pending =
                mc.getSingleplayerServer()
                    .submit(
                        () -> {
                          SpatialTestSession.pause();
                          var player =
                              mc.getSingleplayerServer().getPlayerList().getPlayer(playerUuid);
                          if (player != null) {
                            player.teleportTo(100, 100, 80);
                          }
                          preReloadUp.clear();
                          for (boolean roll : new boolean[] {false, true}) {
                            var serverTrain = findServerTrain(roll);
                            var cce = serverTrain.carriages.getFirst().anyAvailableEntity();
                            var p = cce != null ? SpatialPose.active(cce) : null;
                            if (p != null && p.sample(1) != null) {
                              preReloadUp.put(
                                  roll ? "roll" : "climb",
                                  p.sample(1).body().rotate(new Vec3(0, 1, 0)));
                            }
                          }
                          SpatialChecks.require(
                              !preReloadUp.isEmpty(),
                              "No active spatial pose recorded before world reload");
                          readyToDisconnect = true;
                        });
            return;
          }

          if (reloaded && SpatialTestSession.done) {
            stage = -1;
            ClientValidationResult.finish(
                mc,
                "PASS: backend="
                    + dev.engine_room.flywheel.impl.BackendManagerImpl.getBackendString()
                    + " photos="
                    + photographs.size()
                    + " bodyCalls="
                    + SpatialPose.bodyRenders
                    + " bogeyCalls="
                    + SpatialPose.bogeyRenders
                    + " helixVerified="
                    + helixVerified
                    + " reloadVerified=true");
          }
        }
        case 5 -> {
          // Wait for client chunk/entity sync and verify post-reload pose reconstruction.
          if (++reloadWaitTicks < 40) return;
          boolean allReady = true;
          for (String key : preReloadUp.keySet()) {
            var cce = findCarriageOptional(mc, key.equals("roll"));
            var pose = cce != null ? SpatialPose.active(cce) : null;
            if (pose == null || pose.sample(1) == null) {
              allReady = false;
              break;
            }
          }
          if (!allReady && reloadWaitTicks < 200) return;
          for (boolean roll : new boolean[] {false, true}) {
            var expected = preReloadUp.get(roll ? "roll" : "climb");
            if (expected != null) {
              var cce = findCarriage(mc, roll);
              var pose = SpatialPose.active(cce);
              SpatialChecks.require(
                  pose != null && pose.sample(1) != null,
                  "Reloaded client failed to reconstruct spatial pose for "
                      + (roll ? "roll" : "climb"));
              Vec3 actual = pose.sample(1).body().rotate(new Vec3(0, 1, 0));
              double err = Math.toDegrees(Math.acos(Math.clamp(actual.dot(expected), -1, 1)));
              SpatialChecks.require(
                  err <= 1.0,
                  "Reloaded orientation mismatch for "
                      + (roll ? "roll" : "climb")
                      + ": "
                      + err
                      + " deg");
            }
          }
          ticks = 0;
          stage = 3;
          pending =
              mc.getSingleplayerServer()
                  .submit(
                      () -> {
                        var level = mc.getSingleplayerServer().overworld();
                        var climb = findServerTrain(false);
                        var roll = findServerTrain(true);
                        var jClimb = new SpatialJourney(climb, false);
                        var jRoll = new SpatialJourney(roll, true);
                        jClimb.markResumedReturn();
                        jRoll.markResumedReturn();
                        SpatialTestSession.start(level.getServer(), List.of(jClimb, jRoll));
                      });
        }
      }
    } catch (Throwable t) {
      Create.LOGGER.error("SPATIAL CLIENT FAILED", t);
      if (mc.level != null && mc.getOverlay() == null) shot(mc, "spatial-failure");
      stage = -1;
      ClientValidationResult.finish(mc, "FAIL: " + t);
    }
  }

  private static CarriageContraptionEntity findCarriageOptional(Minecraft mc, boolean roll) {
    return Create.RAILWAYS.sided(mc.level).trains.values().stream()
        .filter(
            t ->
                SpatialTrainFixture.owns(t) && t.name.getString().contains(roll ? "roll" : "climb"))
        .flatMap(t -> t.carriages.stream())
        .map(c -> c.anyAvailableEntity())
        .filter(Objects::nonNull)
        .findFirst()
        .orElse(null);
  }

  private static CarriageContraptionEntity findCarriage(Minecraft mc, boolean roll) {
    CarriageContraptionEntity found = findCarriageOptional(mc, roll);
    if (found == null) {
      throw new IllegalStateException(
          "No synchronized native carriage for " + (roll ? "roll" : "climb"));
    }
    return found;
  }

  private static Train findServerTrain(boolean roll) {
    return Create.RAILWAYS.trains.values().stream()
        .filter(
            t ->
                SpatialTrainFixture.owns(t) && t.name.getString().contains(roll ? "roll" : "climb"))
        .findFirst()
        .orElseThrow(
            () ->
                new IllegalStateException(
                    "No server train found for " + (roll ? "roll" : "climb")));
  }

  private static void stepHelixVerification(Minecraft mc) {
    if (helixPhotoStage == 0) {
      aimAndTeleport(mc, innerHelix.axisCenter().add(10, 6, -34), innerHelix.axisCenter());
      helixPhotoStage = 1;
      helixDelay = 0;
    } else if (helixPhotoStage == 1) {
      if (++helixDelay >= 35) {
        verifyClientHelixBaking(mc, innerHelix, false);
        shot(mc, "spatial-helix-inner");
        aimAndTeleport(mc, outerHelix.axisCenter().add(12, 8, -32), outerHelix.axisCenter());
        helixPhotoStage = 2;
        helixDelay = 0;
      }
    } else if (helixPhotoStage == 2) {
      if (++helixDelay >= 35) {
        verifyClientHelixBaking(mc, outerHelix, true);
        shot(mc, "spatial-helix-outer-girder");
        BlockPos startPos = outerHelix.nodes().getFirst();
        BlockPos nextPos = outerHelix.nodes().get(1);
        TrackBlockEntity be = (TrackBlockEntity) mc.level.getBlockEntity(startPos);
        BezierConnection bc = be.getConnections().get(nextPos);
        Vec3 mid = bc.getPosition(0.5);
        Vec3 n = SpatialCurves.normal(bc, 0.5).normalize();
        aimAndTeleport(mc, mid.add(n.scale(3.0)), mid);
        helixPhotoStage = 3;
        helixDelay = 0;
      }
    } else if (helixPhotoStage == 3) {
      if (++helixDelay >= 10) {
        TrackBlockOutline.pickCurves();
        SpatialChecks.require(
            TrackBlockOutline.result != null
                && SpatialCurves.isSpatial(
                    TrackBlockOutline.result
                        .blockEntity()
                        .getConnections()
                        .get(TrackBlockOutline.result.loc().curveTarget())),
            "3D TrackBlockOutline.pickCurves() failed to pick outer helix curve");
        Create.LOGGER.info(
            "SPATIAL HELIX PICK PASS: selected={} seg={}",
            TrackBlockOutline.result.loc().curveTarget(),
            TrackBlockOutline.result.loc().segment());
        verifyClientEarlyReturnPreview(mc, outerHelix);
        helixPhotoStage = 4;
        helixVerified = true;
      }
    }
  }

  private static void verifySeatedControlsRaycast(Minecraft mc, CarriageContraptionEntity cce) {
    SpatialPose pose = SpatialPose.active(cce);
    SpatialChecks.require(
        SpatialPassengerCamera.isControlling(mc.player)
            && pose != null
            && pose.sample(1.0f) != null,
        "Seated player is not controlled by SpatialPassengerCamera on ceiling carriage");
    Vec3 eyeWorld = SpatialPassengerCamera.worldEyePosition(mc.player, 1.0f);
    SpatialChecks.require(eyeWorld != null, "Missing world eye position for seated player");
    BlockPos targetLocal = null;
    double bestDistSqr = Double.MAX_VALUE;
    for (var entry : cce.getContraption().getBlocks().entrySet()) {
      if (!AllBlocks.TRAIN_CONTROLS.has(entry.getValue().state())) {
        continue;
      }
      double d = cce.toGlobalVector(Vec3.atCenterOf(entry.getKey()), 1.0f).distanceToSqr(eyeWorld);
      if (d < bestDistSqr) {
        bestDistSqr = d;
        targetLocal = entry.getKey();
      }
    }
    SpatialChecks.require(targetLocal != null, "Ceiling carriage missing Train Controls block");
    Vec3 controlsWorld = cce.toGlobalVector(Vec3.atCenterOf(targetLocal), 1.0f);
    SpatialCameraMath.LookAngles localLook =
        SpatialCameraMath.localAnglesFromWorldLook(
            pose.sample(1.0f).body(), controlsWorld.subtract(eyeWorld));
    float prevYaw = mc.player.getYRot();
    float prevPitch = mc.player.getXRot();
    HitResult prevHit = mc.hitResult;
    try {
      mc.player.setYRot(localLook.yaw());
      mc.player.setXRot(localLook.pitch());
      mc.hitResult = null;
      var ray = ContraptionHandlerClient.getRayInputs(mc.player);
      BlockHitResult hit =
          ContraptionHandlerClient.rayTraceContraption(ray.getFirst(), ray.getSecond(), cce);
      SpatialChecks.require(
          hit != null
              && cce.getContraption().getBlocks().containsKey(hit.getBlockPos())
              && AllBlocks.TRAIN_CONTROLS.has(
                  cce.getContraption().getBlocks().get(hit.getBlockPos()).state()),
          "Seated contraption raycast missed Train Controls: hit="
              + hit
              + " expected="
              + targetLocal);
      Create.LOGGER.info("SPATIAL SEATED CONTROLS RAYCAST PASS: hit={}", hit.getBlockPos());
    } finally {
      mc.player.setYRot(prevYaw);
      mc.player.setXRot(prevPitch);
      mc.hitResult = prevHit;
    }
  }

  private static void verifyClientEarlyReturnPreview(
      Minecraft mc, SpatialHelixRoutes.HelixFixture fixture) {
    ItemStack prevItem = mc.player.getItemInHand(InteractionHand.MAIN_HAND);
    HitResult prevHit = mc.hitResult;
    BlockPos p0 = fixture.nodes().get(0);
    BlockPos p1 = fixture.nodes().get(1);
    try {
      ItemStack stack = TrackMaterial.ANDESITE.asStack();
      // Case 1: second_point on the selected wall SpatialTrackBlock itself.
      stack.set(
          AllDataComponents.TRACK_CONNECTING_FROM,
          new TrackPlacement.ConnectingFrom(
              p1,
              new Vec3(1, 0, 0),
              new Vec3(0, 0, 1),
              SpatialPlane.faceCenter(p1, Direction.SOUTH)));
      mc.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
      mc.hitResult = new BlockHitResult(Vec3.atCenterOf(p1), Direction.SOUTH, p1, false);
      TrackPlacement.clientTick();

      // Case 2: turn_start targeting center-smoothed spatial anchor p1 from p0.
      stack.set(
          AllDataComponents.TRACK_CONNECTING_FROM,
          new TrackPlacement.ConnectingFrom(
              p0, new Vec3(1, 0, 0), new Vec3(0, 1, 0), SpatialPlane.faceCenter(p0, Direction.UP)));
      RationalTrackPreview.clearConnection();
      TrackPlacement.clientTick();

      // Case 3: original_missing from an air block above p0 targeting p1.
      BlockPos airOrigin = p0.above(12);
      stack.set(
          AllDataComponents.TRACK_CONNECTING_FROM,
          new TrackPlacement.ConnectingFrom(
              airOrigin, new Vec3(1, 0, 0), new Vec3(0, 1, 0), Vec3.atBottomCenterOf(airOrigin)));
      RationalTrackPreview.clearConnection();
      TrackPlacement.clientTick();
      Create.LOGGER.info("SPATIAL PREVIEW EARLY-RETURN PASS");
    } finally {
      mc.player.setItemInHand(InteractionHand.MAIN_HAND, prevItem);
      mc.hitResult = prevHit;
      RationalTrackPreview.clearConnection();
    }
  }

  private static void verifyClientHelixBaking(
      Minecraft mc, SpatialHelixRoutes.HelixFixture fixture, boolean expectGirder) {
    SpatialChecks.require(
        !SpatialTrackSmoothing.isCenterSmoothed(
            (TrackBlockEntity) mc.level.getBlockEntity(fixture.nodes().get(0))),
        "Client helix entry node p0 must stay unsmoothed for " + fixture.name());
    SpatialChecks.require(
        !SpatialTrackSmoothing.isCenterSmoothed(
            (TrackBlockEntity) mc.level.getBlockEntity(fixture.nodes().get(4))),
        "Client helix exit node p4 must stay unsmoothed for " + fixture.name());
    for (int i = 1; i <= 3; i++) {
      SpatialChecks.require(
          SpatialTrackSmoothing.isCenterSmoothed(
              (TrackBlockEntity) mc.level.getBlockEntity(fixture.nodes().get(i))),
          "Client helix interior node p"
              + i
              + " did not sync SpatialSmoothed for "
              + fixture.name());
    }
    for (int i = 0; i < 4; i++) {
      BlockPos from = fixture.nodes().get(i);
      BlockPos to = fixture.nodes().get(i + 1);
      SpatialChecks.require(
          mc.level.getBlockEntity(from) instanceof TrackBlockEntity,
          "Client missing helix TrackBlockEntity at " + from);
      TrackBlockEntity be = (TrackBlockEntity) mc.level.getBlockEntity(from);
      BezierConnection bc = be.getConnections().get(to);
      SpatialChecks.require(
          bc != null && SpatialCurves.isSpatial(bc),
          "Client missing spatial helix curve " + fixture.name() + " q" + i);
      SpatialChecks.require(
          bc.hasGirder == expectGirder,
          "Client helix girder flag mismatch for " + fixture.name() + " q" + i);
      var segs = bc.getBakedSegments();
      for (int s = 1; s < segs.length; s++) {
        SpatialChecks.require(
            segs.tieTransform[s] != null && segs.tieTransform[s].pose().isFinite(),
            "Non-finite tie matrix on " + fixture.name() + " q" + i + " seg=" + s);
        for (boolean first : new boolean[] {true, false}) {
          var rail = segs.railTransforms[s].get(first);
          SpatialChecks.require(
              rail != null && rail.pose().isFinite(),
              "Non-finite rail matrix on " + fixture.name() + " q" + i + " seg=" + s);
        }
      }
      if (expectGirder) {
        var girders = bc.getBakedGirders();
        for (int s = 1; s < girders.length; s++) {
          for (boolean first : new boolean[] {true, false}) {
            var beam = girders.beams[s].get(first);
            SpatialChecks.require(
                beam != null && beam.pose().isFinite(),
                "Non-finite girder beam matrix on " + fixture.name() + " q" + i + " seg=" + s);
            for (boolean top : new boolean[] {true, false}) {
              var cap = girders.beamCaps[s].get(top).get(first);
              SpatialChecks.require(
                  cap != null && cap.pose().isFinite(),
                  "Non-finite girder cap matrix on " + fixture.name() + " q" + i + " seg=" + s);
            }
          }
        }
      }
    }
    Create.LOGGER.info("SPATIAL HELIX BAKE PASS: {} girder={}", fixture.name(), expectGirder);
  }

  private static void aimAndTeleport(Minecraft mc, Vec3 eye, Vec3 target) {
    Vec3 delta = target.subtract(eye);
    float yaw = (float) -Math.toDegrees(Math.atan2(delta.x, delta.z));
    float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)));
    mc.player.setYRot(yaw);
    mc.player.yRotO = yaw;
    mc.player.setXRot(pitch);
    mc.player.xRotO = pitch;
    var playerUuid = mc.player.getUUID();
    pending =
        mc.getSingleplayerServer()
            .submit(
                () -> {
                  var player = mc.getSingleplayerServer().getPlayerList().getPlayer(playerUuid);
                  if (player != null) {
                    player.teleportTo(eye.x, eye.y - player.getEyeHeight(), eye.z);
                    player.setYRot(yaw);
                    player.setXRot(pitch);
                  }
                });
  }

  private static void shot(Minecraft mc, String name) {
    Screenshot.grab(
        mc.gameDirectory,
        name + ".png",
        mc.getMainRenderTarget(),
        c -> Create.LOGGER.info("SPATIAL SCREENSHOT: {}", c.getString()));
  }
}
