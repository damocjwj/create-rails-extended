/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.spatial;

import com.simibubi.create.content.trains.entity.*;
import net.minecraft.world.phys.Vec3;

/** Entity-local interpolation state. Reconstructed from native synchronized wheel points. */
public final class SpatialPose {
  public interface Holder {
    SpatialPose spatialPose();
  }

  public record Sample(SpatialFrame body, SpatialFrame front, SpatialFrame back) {
    Sample interpolate(Sample other, double alpha) {
      return new Sample(
          body.interpolate(other.body, alpha),
          front.interpolate(other.front, alpha),
          back.interpolate(other.back, alpha));
    }
  }

  private Sample previous, current;
  private long tick = Long.MIN_VALUE;
  private int missingTicks;
  private double maximumJump;
  private int initialWait;

  public void validateFresh(long now) {
    if (current == null) {
      if (++initialWait > 100) throw new IllegalStateException("Initial spatial pose timed out");
    } else if (now - tick > 100) {
      throw new IllegalStateException("Spatial pose has not received wheel data for 100 ticks");
    }
  }

  public static SpatialPose get(Object entity) {
    if (!(entity instanceof CarriageContraptionEntity cce)
        || !SpatialTrainFixture.owns(cce.getCarriage() == null ? null : cce.getCarriage().train))
      return null;
    return ((Holder) cce).spatialPose();
  }

  public Sample sample(float partial) {
    return current == null ? null : previous.interpolate(current, partial);
  }

  public double maximumJump() {
    return maximumJump;
  }

  public void update(CarriageContraptionEntity entity) {
    var carriage = entity.getCarriage();
    if (carriage == null
        || carriage.train.graph == null
        || carriage.getLeadingPoint().edge == null
        || carriage.getTrailingPoint().edge == null) {
      if (++missingTicks > 100)
        throw new IllegalStateException("Spatial graph synchronization timed out");
      return;
    }
    missingTicks = 0;
    var front = bogey(carriage.leadingBogey());
    var back = bogey(carriage.trailingBogey());
    var normal = front.rotate(new Vec3(0, 1, 0)).add(back.rotate(new Vec3(0, 1, 0)));
    var body = SpatialFrame.of(front.origin(), front.origin().subtract(back.origin()), normal);
    var next = new Sample(body, front, back);
    long now = entity.level().getGameTime();
    if (current == null) previous = next;
    else if (tick != now) {
      previous = current;
      maximumJump = Math.max(maximumJump, current.body.angularDistance(body));
    }
    current = next;
    tick = now;
    if (entity.getContraption() != null && entity.getContraption().bounds != null) {
      var pivot =
          SpatialFrame.of(
              body.origin().add(body.rotate(new Vec3(0, .5, 0))),
              body.rotate(new Vec3(1, 0, 0)),
              body.rotate(new Vec3(0, 1, 0)));
      entity.setBoundingBox(pivot.bounds(entity.getContraption().bounds.move(-.5, -.5, -.5)));
    }
  }

  public static SpatialFrame bogey(CarriageBogey bogey) {
    var graph = bogey.carriage.train.graph;
    var first = bogey.leading();
    var second = bogey.trailing();
    Vec3 a = first.getPosition(graph), b = second.getPosition(graph);
    Vec3 normal =
        first
            .edge
            .getNormal(graph, first.position / first.edge.getLength())
            .add(second.edge.getNormal(graph, second.position / second.edge.getLength()));
    return SpatialFrame.of(a.add(b).scale(.5), a.subtract(b), normal);
  }
}
