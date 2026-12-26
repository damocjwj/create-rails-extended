/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track.spatial;

import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageBogey;
import com.simibubi.create.content.trains.entity.CarriageContraption;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Entity-local 3D pose reconstructed from Create's synchronized wheel points. Ground trains bypass
 * completely with zero quaternion or collision overhead.
 */
public final class SpatialPose {
  public interface Holder {
    SpatialPose morerailangle$spatialPose();
  }

  public record Sample(SpatialFrame body, SpatialFrame front, SpatialFrame back) {
    Sample interpolate(Sample other, double alpha) {
      return new Sample(
          body.interpolate(other.body, alpha),
          front.interpolate(other.front, alpha),
          back.interpolate(other.back, alpha));
    }
  }

  private record State(Sample previous, Sample current) {}

  public static volatile long bodyRenders;
  public static volatile long bogeyRenders;

  private volatile @Nullable State state;
  private long tick = Long.MIN_VALUE;
  private volatile boolean active;
  private int settleTicks;
  private float lastInitialYaw = Float.NaN;
  private volatile double maximumJump;

  public static @Nullable SpatialPose active(Object entity) {
    if (!(entity instanceof CarriageContraptionEntity cce)) {
      return null;
    }
    SpatialPose pose = ((Holder) cce).morerailangle$spatialPose();
    if (!pose.active) {
      pose.tryLazyInit(cce);
    }
    return pose.active && pose.state != null ? pose : null;
  }

  public static @Nullable SpatialPose holder(Object entity) {
    return entity instanceof CarriageContraptionEntity cce
        ? ((Holder) cce).morerailangle$spatialPose()
        : null;
  }

  public static @Nullable CarriageContraptionEntity entityForBogey(@Nullable CarriageBogey bogey) {
    if (bogey == null || bogey.carriage == null) {
      return null;
    }
    var dim = bogey.getDimension();
    if (dim != null) {
      var dce = bogey.carriage.getDimensionalIfPresent(dim);
      if (dce != null && dce.entity.get() != null) {
        return dce.entity.get();
      }
    }
    return bogey.carriage.anyAvailableEntity();
  }

  public static boolean hasSpatialWheel(@Nullable Carriage carriage) {
    if (carriage == null || carriage.train == null || carriage.train.graph == null) {
      return false;
    }
    if (isPointSpatial(carriage.leadingBogey().leading())
        || isPointSpatial(carriage.leadingBogey().trailing())) {
      return true;
    }
    return carriage.isOnTwoBogeys()
        && (isPointSpatial(carriage.trailingBogey().leading())
            || isPointSpatial(carriage.trailingBogey().trailing()));
  }

  private static boolean isPointSpatial(TravellingPoint point) {
    return point != null && point.edge != null && SpatialCurves.isSpatialEdge(point.edge);
  }

  private static boolean hasValidWheel(TravellingPoint point) {
    return point != null && point.edge != null && !point.edge.isInterDimensional();
  }

  public static float resolveInitialYaw(CarriageContraptionEntity entity) {
    if (entity.isInitialOrientationPresent()) {
      return entity.getInitialYaw();
    }
    if (entity.getContraption() instanceof CarriageContraption cc
        && cc.getAssemblyDirection() != null) {
      return cc.getAssemblyDirection().getClockWise().toYRot();
    }
    return entity.getInitialYaw();
  }

  private void tryLazyInit(CarriageContraptionEntity entity) {
    if (hasSpatialWheel(entity.getCarriage())) {
      updateInternal(entity, false);
    }
  }

  public @Nullable Sample sample(float partial) {
    State s = this.state;
    return s == null ? null : s.previous.interpolate(s.current, Math.clamp(partial, 0.0, 1.0));
  }

  public boolean isActive() {
    return active && state != null;
  }

  public double maximumJump() {
    return maximumJump;
  }

  public void resetJumpMetric() {
    maximumJump = 0.0;
  }

  public void clear() {
    active = false;
    state = null;
    tick = Long.MIN_VALUE;
    settleTicks = 0;
    lastInitialYaw = Float.NaN;
    maximumJump = 0.0;
  }

  public void update(CarriageContraptionEntity entity) {
    updateInternal(entity, true);
  }

  private void updateInternal(CarriageContraptionEntity entity, boolean allowEntityMutation) {
    Carriage carriage = entity.getCarriage();
    if (carriage == null
        || carriage.train == null
        || carriage.train.derailed
        || carriage.train.graph == null) {
      if (active || state != null) {
        clear();
      }
      return;
    }
    CarriageBogey lead = carriage.leadingBogey();
    CarriageBogey trail = carriage.isOnTwoBogeys() ? carriage.trailingBogey() : null;
    if (!hasValidWheel(lead.leading())
        || !hasValidWheel(lead.trailing())
        || (trail != null
            && (!hasValidWheel(trail.leading()) || !hasValidWheel(trail.trailing())))) {
      if (active || state != null) {
        clear();
      }
      return;
    }
    if (entity.level() != null) {
      var entityDim = entity.level().dimension();
      var leadDim = lead.getDimension();
      var trailDim = trail != null ? trail.getDimension() : null;
      if ((leadDim != null && !leadDim.equals(entityDim))
          || (trailDim != null && !trailDim.equals(entityDim))) {
        if (active || state != null) {
          clear();
        }
        return;
      }
    }
    boolean wheelSpatial = hasSpatialWheel(carriage);
    if (!wheelSpatial && !active) {
      return;
    }
    try {
      SpatialFrame front = bogey(lead);
      SpatialFrame back = trail != null ? bogey(trail) : front;
      boolean flipSecond = trail != null && (trail.isUpsideDown() != lead.isUpsideDown());
      Vec3 backChordOrigin =
          trail == null
              ? front.origin()
              : (flipSecond ? bogeyChordOrigin(trail, true) : back.origin());
      State prev = this.state;
      SpatialFrame trackBody;
      if (trail == null || front.origin().distanceToSqr(backChordOrigin) < 1e-8) {
        trackBody = front;
      } else {
        Vec3 chord = front.origin().subtract(backChordOrigin);
        Vec3 chordDir = chord.normalize();
        Vec3 upHint = front.interpolate(back, 0.5).rotate(new Vec3(0, 1, 0));
        if (upHint.subtract(chordDir.scale(upHint.dot(chordDir))).lengthSqr() < 1e-8) {
          upHint =
              prev != null
                  ? prev.current.body.rotate(new Vec3(0, 1, 0))
                  : front.rotate(new Vec3(0, 1, 0));
        }
        if (upHint.subtract(chordDir.scale(upHint.dot(chordDir))).lengthSqr() < 1e-8) {
          upHint = Math.abs(chordDir.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        }
        trackBody = SpatialFrame.of(front.origin(), chord, upHint);
      }
      float initialYaw = resolveInitialYaw(entity);
      SpatialFrame body = trackBody.withLocalYawDegrees(Mth.wrapDegrees(initialYaw + 180.0f));
      Sample next = new Sample(body, front, back);
      long now = entity.level().getGameTime();
      boolean orientationChanged =
          Float.isNaN(lastInitialYaw)
              || Math.abs(Mth.wrapDegrees(initialYaw - lastInitialYaw)) > 1e-3f;
      boolean teleported =
          prev != null && prev.current.body.origin().distanceToSqr(body.origin()) > 64.0;
      Sample nextPrev;
      if (prev == null || orientationChanged || teleported) {
        nextPrev = next;
      } else if (tick != now) {
        nextPrev = prev.current;
        if (active) {
          maximumJump = Math.max(maximumJump, prev.current.body.angularDistance(body));
        }
      } else {
        nextPrev = prev.previous;
      }
      this.lastInitialYaw = initialYaw;
      this.tick = now;
      this.state = new State(nextPrev, next);

      if (allowEntityMutation
          && entity.getContraption() != null
          && entity.getContraption().bounds != null) {
        SpatialFrame pivot = body.withOrigin(body.origin().add(body.rotate(new Vec3(0, 0.5, 0))));
        entity.setBoundingBox(pivot.bounds(entity.getContraption().bounds.move(-0.5, -0.5, -0.5)));
      }

      if (wheelSpatial) {
        active = true;
        settleTicks = 2;
      } else {
        settleTicks--;
        if (settleTicks <= 0) {
          clear();
        }
      }
    } catch (IllegalArgumentException ignored) {
      // Avoid crashing Entity.tick() on transient mid-portal or degenerate states.
    }
  }

  public static Vec3 wheelAnchor(
      Vec3 edgePos, Vec3 edgeNormal, boolean upsideDown, boolean flipUpsideDown) {
    return edgePos.add(edgeNormal.scale((upsideDown ^ flipUpsideDown) ? -1.0 : 1.0));
  }

  public static Vec3 bogeyChordOrigin(CarriageBogey bogey, boolean flipUpsideDown) {
    var graph = bogey.carriage.train.graph;
    Vec3 a = bogey.leading().getPosition(graph, flipUpsideDown);
    Vec3 b = bogey.trailing().getPosition(graph, flipUpsideDown);
    return a.add(b).scale(0.5);
  }

  public static SpatialFrame bogey(CarriageBogey bogey) {
    var graph = bogey.carriage.train.graph;
    var first = bogey.leading();
    var second = bogey.trailing();
    Vec3 a = first.getPosition(graph);
    Vec3 b = second.getPosition(graph);
    double len1 = Math.max(first.edge.getLength(), 1e-6);
    double len2 = Math.max(second.edge.getLength(), 1e-6);
    Vec3 n1 = first.edge.getNormal(graph, first.position / len1);
    Vec3 n2 = second.edge.getNormal(graph, second.position / len2);
    Vec3 normal = n1.add(n2);
    if (normal.lengthSqr() < 1e-6) {
      normal = n1;
    }
    return SpatialFrame.of(a.add(b).scale(0.5), a.subtract(b), normal);
  }
}
