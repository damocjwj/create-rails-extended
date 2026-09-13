/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import com.simibubi.create.content.trains.track.TrackShape;
import java.util.*;
import net.minecraft.world.phys.Vec3;

/** Stable, unoriented lane identity. Never use an enum ordinal in saved graph addresses. */
public record TrackLane(int dx, int dz) {
  public static final List<TrackLane> ALL;

  static {
    var lanes = new ArrayList<TrackLane>();
    lanes.addAll(
        List.of(
            new TrackLane(1, 0), new TrackLane(1, 1), new TrackLane(0, 1), new TrackLane(-1, 1)));
    for (var a : RationalAxis.values()) lanes.add(new TrackLane(a.dx(), a.dz()));
    ALL = List.copyOf(lanes);
  }

  public TrackLane {
    if (dz < 0 || dz == 0 && dx < 0) {
      dx = -dx;
      dz = -dz;
    }
    if (dx == 0 && dz == 0) throw new IllegalArgumentException("Zero lane");
  }

  public static TrackLane of(RationalAxis a) {
    return new TrackLane(a.dx(), a.dz());
  }

  public static TrackLane from(Vec3 v) {
    if (v == null) return null;
    if (Math.abs(v.y) > 1e-7 || v.horizontalDistanceSqr() < 1e-12) return null;
    for (var lane : ALL)
      if (Math.abs(lane.vector().normalize().dot(v.normalize())) > 1 - 1e-10) return lane;
    return null;
  }

  public Vec3 vector() {
    return new Vec3(dx, 0, dz);
  }

  public RationalAxis rational() {
    return RationalAxis.fromDirection(vector());
  }

  public int id() {
    return (dx + 8) * 16 + dz + 1;
  }

  public static TrackLane byId(int id) {
    return ALL.stream().filter(a -> a.id() == id).findFirst().orElse(null);
  }

  public TrackShape stockShape() {
    if (rational() != null) throw new IllegalStateException("Not a stock lane");
    return dz == 0
        ? TrackShape.XO
        : dx == 0 ? TrackShape.ZO : dx > 0 ? TrackShape.PD : TrackShape.ND;
  }
}
