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
import com.simibubi.create.content.trains.entity.Train;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.phys.Vec3;

/** Test driver changes only native train speed; native Train.tick performs all travel. */
public final class SpatialJourney {
  private final Train train;
  private final boolean roll;
  private int ticks;
  private boolean returning, side, inverted, completed;
  private Vec3 previousPosition;
  private int unchanged;
  private int pauseTicks;
  private final Set<String> photographed = new HashSet<>();
  private String platform;
  private SpatialFrame observed;

  public SpatialJourney(Train train, boolean roll) {
    this.train = train;
    this.roll = roll;
  }

  public Train train() {
    return train;
  }

  public boolean completed() {
    return completed;
  }

  public boolean isInverted() {
    return inverted;
  }

  public boolean isSide() {
    return side;
  }

  public void markResumedReturn() {
    this.returning = true;
    this.side = true;
    this.inverted = true;
    this.photographed.addAll(Set.of("floor", "side", "ceiling"));
    this.pauseTicks = 0;
    this.unchanged = 0;
    this.previousPosition = null;
  }

  public String platform() {
    return pauseTicks > 0 ? platform : null;
  }

  public SpatialFrame observed() {
    return observed;
  }

  public String status() {
    return "ticks="
        + ticks
        + ", side="
        + side
        + ", inverted="
        + inverted
        + ", return="
        + returning
        + ", complete="
        + completed;
  }

  public void tick() {
    if (completed) {
      return;
    }
    if (pauseTicks > 0) {
      pauseTicks--;
      train.speed = train.targetSpeed = 0;
      unchanged = 0;
      return;
    }
    SpatialChecks.require(++ticks < 4500, "Journey timed out: " + status());
    SpatialChecks.require(!train.derailed && train.graph != null, "Real train derailed/lost graph");
    Vec3 position = train.carriages.getFirst().getLeadingPoint().getPosition(train.graph);
    if (previousPosition != null && position.distanceTo(previousPosition) < 1e-5) {
      unchanged++;
    } else {
      unchanged = 0;
    }
    SpatialChecks.require(
        unchanged < 100, "Native wheels stopped unexpectedly at " + position + ": " + status());
    previousPosition = position;
    for (var carriage : train.carriages) {
      var entity = carriage.anyAvailableEntity();
      if (entity == null) {
        SpatialChecks.require(ticks < 100, "Native carriage entity absent");
        continue;
      }
      var pose = SpatialPose.active(entity);
      if (pose == null) {
        // Still on the flat ground runway before entering the spatial section.
        if (carriage == train.carriages.getFirst()) {
          observed = SpatialFrame.of(entity.position(), new Vec3(1, 0, 0), new Vec3(0, 1, 0));
        }
        continue;
      }
      var frame = pose.sample(1).body();
      if (carriage == train.carriages.getFirst()) {
        observed = frame;
      }
      var up = frame.rotate(new Vec3(0, 1, 0));
      side |= Math.abs(up.y) < 0.05;
      inverted |= up.y < -0.95;
      SpatialChecks.require(
          pose.maximumJump() < Math.toRadians(10),
          "Pose jumped: " + Math.toDegrees(pose.maximumJump()));
      Vec3 local = new Vec3(2.25, 1.75, -0.75);
      SpatialChecks.require(
          entity.toLocalVector(entity.toGlobalVector(local, 1), 1).distanceTo(local) < 1e-6,
          "Entity inverse differs from render pose");
      SpatialChecks.require(
          entity.getRotationState().asMatrix().transform(frame.rotate(local)).distanceTo(local)
              < 1e-6,
          "Collision inverse differs from frame");
    }
    if (!returning && observed != null) {
      Vec3 up = observed.rotate(new Vec3(0, 1, 0));
      String marker =
          ticks > 20 && !side && up.y > 0.999
              ? "floor"
              : Math.abs(up.y) < 0.015 ? "side" : up.y < -0.99985 ? "ceiling" : null;
      if (marker != null && photographed.add(marker)) {
        platform = marker;
        pauseTicks = 120;
        train.speed = train.targetSpeed = 0;
        return;
      }
    }
    if (!returning && (roll ? position.x > 222 : position.y > 126 && position.x < 24)) {
      SpatialChecks.require(
          side && inverted, "Train failed to traverse side/inverted orientations");
      returning = true;
    }
    if (returning && position.y < 83 && position.x < 41) {
      train.speed = train.targetSpeed = 0;
      completed = true;
      return;
    }
    train.speed = train.targetSpeed = returning ? -0.18 : 0.18;
  }
}
