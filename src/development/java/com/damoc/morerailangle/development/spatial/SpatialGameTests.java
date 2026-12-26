/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.spatial;

import com.damoc.morerailangle.track.spatial.SpatialFrame;
import com.damoc.morerailangle.track.spatial.SpatialPose;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("morerailangle")
@PrefixGameTestTemplate(false)
public final class SpatialGameTests {
  private static BlockPos arenaOrigin(GameTestHelper h, boolean roll, int zSlot) {
    BlockPos base = h.absolutePos(BlockPos.ZERO);
    return new BlockPos(
        base.getX(), 0, base.getZ() + zSlot * 32 - (roll ? SpatialRoutes.ROLL_Z : 0));
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialClimb1",
      timeoutTicks = 300)
  public static void climbGeometryAndSingleCarriageAssembly(GameTestHelper h) {
    BlockPos origin = arenaOrigin(h, false, 0);
    var fixture = SpatialRoutes.build(h.getLevel(), false, origin);
    SpatialChecks.geometry(fixture);
    var station = SpatialTrainFixture.prepare(h.getLevel(), false, 1, true, origin);
    h.runAfterDelay(
        20,
        () -> {
          Train train =
              SpatialTrainFixture.assemble(h.getLevel(), station, 1, false, true, "gt-climb1");
          SpatialChecks.require(train.graph != null, "Missing train graph");
          h.runAfterDelay(
              5,
              () -> {
                CarriageContraptionEntity entity = train.carriages.getFirst().anyAvailableEntity();
                SpatialChecks.require(entity != null, "Missing carriage entity");
                SpatialChecks.require(
                    SpatialPose.active(entity) == null,
                    "Ordinary ground-only train must bypass SpatialPose");
                removeTrain(train);
                h.succeed();
              });
        });
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialClimb2",
      timeoutTicks = 300)
  public static void climbTwoCarriageAssembly(GameTestHelper h) {
    BlockPos origin = arenaOrigin(h, false, 1);
    SpatialRoutes.build(h.getLevel(), false, origin);
    var station = SpatialTrainFixture.prepare(h.getLevel(), false, 2, true, origin);
    h.runAfterDelay(
        20,
        () -> {
          Train train =
              SpatialTrainFixture.assemble(h.getLevel(), station, 2, false, true, "gt-climb2");
          SpatialChecks.require(train.carriages.size() == 2, "Expected 2 carriages");
          removeTrain(train);
          h.succeed();
        });
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialRoll1",
      timeoutTicks = 300)
  public static void rollGeometryAndSingleCarriageAssembly(GameTestHelper h) {
    BlockPos origin = arenaOrigin(h, true, 2);
    var fixture = SpatialRoutes.build(h.getLevel(), true, origin);
    SpatialChecks.geometry(fixture);
    var station = SpatialTrainFixture.prepare(h.getLevel(), true, 1, true, origin);
    h.runAfterDelay(
        20,
        () -> {
          Train train =
              SpatialTrainFixture.assemble(h.getLevel(), station, 1, true, true, "gt-roll1");
          SpatialChecks.require(train.carriages.size() == 1, "Expected 1 carriage");
          removeTrain(train);
          h.succeed();
        });
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialRoll2",
      timeoutTicks = 400)
  public static void rollTwoCarriageAssemblyAndCollisionTest(GameTestHelper h) {
    BlockPos origin = arenaOrigin(h, true, 3);
    SpatialRoutes.build(h.getLevel(), true, origin);
    var station = SpatialTrainFixture.prepare(h.getLevel(), true, 2, true, origin);
    AtomicInteger phase = new AtomicInteger(0);
    AtomicInteger counter = new AtomicInteger(0);
    AtomicReference<Train> trainRef = new AtomicReference<>();
    AtomicReference<ArmorStand> insideRef = new AtomicReference<>();
    AtomicReference<ArmorStand> controlRef = new AtomicReference<>();
    AtomicReference<Vec3> insideStartRef = new AtomicReference<>();
    AtomicReference<Vec3> controlStartRef = new AtomicReference<>();
    h.onEachTick(
        () -> {
          int p = phase.get();
          if (p == 0) {
            if (counter.incrementAndGet() >= 20) {
              Train train =
                  SpatialTrainFixture.assemble(h.getLevel(), station, 2, true, true, "gt-roll2");
              SpatialChecks.require(train.carriages.size() == 2, "Expected 2 carriages");
              trainRef.set(train);
              train.speed = train.targetSpeed = 0.45;
              phase.set(1);
              counter.set(0);
            }
          } else if (p == 1) {
            Train train = trainRef.get();
            train.speed = train.targetSpeed = 0.45;
            Vec3 leadPos = train.carriages.getFirst().getLeadingPoint().getPosition(train.graph);
            if (leadPos.x > origin.getX() + 82) {
              CarriageContraptionEntity entity = train.carriages.getFirst().anyAvailableEntity();
              SpatialChecks.require(entity != null, "Roll carriage missing");
              SpatialPose pose = SpatialPose.active(entity);
              SpatialChecks.require(pose != null, "SpatialPose did not activate on roll section");
              SpatialChecks.require(pose.sample(1) != null, "Missing SpatialPose sample");
              SpatialFrame frame = pose.sample(1).body();
              double upY = frame.rotate(new Vec3(0, 1, 0)).y;
              SpatialChecks.require(
                  Math.abs(upY) < 0.85, "Expected 3D roll tilt before contact test, upY=" + upY);
              Vec3 insidePos = frame.toWorld(new Vec3(-3.0, 1.8, 0.0)).subtract(0, 0.9875, 0);
              Vec3 controlPos = frame.toWorld(new Vec3(-3.0, 6.0, 0.0));
              ArmorStand inside =
                  new ArmorStand(h.getLevel(), insidePos.x, insidePos.y, insidePos.z);
              inside.setNoGravity(true);
              ArmorStand control =
                  new ArmorStand(h.getLevel(), controlPos.x, controlPos.y, controlPos.z);
              control.setNoGravity(true);
              h.getLevel().addFreshEntity(inside);
              h.getLevel().addFreshEntity(control);
              insideRef.set(inside);
              controlRef.set(control);
              insideStartRef.set(insidePos);
              controlStartRef.set(controlPos);
              train.speed = train.targetSpeed = 0.08;
              phase.set(2);
              counter.set(0);
            }
          } else if (p == 2) {
            Train train = trainRef.get();
            train.speed = train.targetSpeed = 0.08;
            if (counter.incrementAndGet() >= 12) {
              ArmorStand inside = insideRef.get();
              ArmorStand control = controlRef.get();
              double insideMoved = inside.position().distanceTo(insideStartRef.get());
              double controlMoved = control.position().distanceTo(controlStartRef.get());
              inside.discard();
              control.discard();
              removeTrain(train);
              phase.set(3);
              SpatialChecks.require(
                  insideMoved > 0.05,
                  "ContraptionCollider did not push entity inside spatial carriage, moved="
                      + insideMoved);
              SpatialChecks.require(
                  controlMoved < 0.01,
                  "Control entity outside spatial carriage moved unexpectedly: " + controlMoved);
              h.succeed();
            }
          }
        });
  }

  @GameTest(
      templateNamespace = "minecraft",
      template = "bastion/mobs/empty",
      batch = "spatialSingleBogey",
      timeoutTicks = 400)
  public static void singleBogeyCarriageTraversesRollWithoutDegenerateFrame(GameTestHelper h) {
    BlockPos origin = arenaOrigin(h, true, 4);
    SpatialRoutes.build(h.getLevel(), true, origin);
    var station = SpatialTrainFixture.prepare(h.getLevel(), true, 1, false, origin);
    AtomicInteger phase = new AtomicInteger(0);
    AtomicInteger counter = new AtomicInteger(0);
    AtomicReference<Train> trainRef = new AtomicReference<>();
    h.onEachTick(
        () -> {
          int p = phase.get();
          if (p == 0) {
            if (counter.incrementAndGet() >= 20) {
              Train train =
                  SpatialTrainFixture.assemble(h.getLevel(), station, 1, true, false, "gt-single");
              trainRef.set(train);
              train.speed = train.targetSpeed = 0.45;
              phase.set(1);
            }
          } else if (p == 1) {
            Train train = trainRef.get();
            train.speed = train.targetSpeed = 0.45;
            Vec3 leadPos = train.carriages.getFirst().getLeadingPoint().getPosition(train.graph);
            if (leadPos.x > origin.getX() + 82) {
              CarriageContraptionEntity entity = train.carriages.getFirst().anyAvailableEntity();
              SpatialChecks.require(entity != null, "Single-bogey roll carriage missing");
              SpatialPose pose = SpatialPose.active(entity);
              SpatialChecks.require(
                  pose != null && pose.sample(1) != null,
                  "Single-bogey SpatialPose failed on roll section");
              double upY = pose.sample(1).body().rotate(new Vec3(0, 1, 0)).y;
              SpatialChecks.require(
                  Math.abs(upY) < 0.85, "Expected 3D roll tilt for single-bogey, upY=" + upY);
              SpatialChecks.require(
                  pose.maximumJump() < Math.toRadians(10),
                  "Single-bogey pose jumped: " + Math.toDegrees(pose.maximumJump()));
              removeTrain(train);
              phase.set(2);
              h.succeed();
            }
          }
        });
  }

  private static void removeTrain(Train train) {
    train.carriages.forEach(
        c -> {
          var entity = c.anyAvailableEntity();
          if (entity != null) {
            entity.discard();
          }
        });
    Create.RAILWAYS.removeTrain(train.id);
  }
}
