/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

import java.util.Locale;
import net.minecraft.world.phys.Vec3;

/** Horizontal projection of the actual track axis, not another view-angle selector. */
public record TrackAngleDisplay(int x, int z) {
  public static Vec3 directed(Vec3 actualAxis, Vec3 reference) {
    return actualAxis.scale(actualAxis.x * reference.x + actualAxis.z * reference.z < 0 ? -1 : 1);
  }

  public static TrackAngleDisplay of(Vec3 actualAxis) {
    var rational = com.damoc.morerailangle.track.RationalAxis.fromDirection(actualAxis);
    if (rational != null) {
      int sign = actualAxis.dot(rational.vector()) < 0 ? -1 : 1;
      return new TrackAngleDisplay(sign * rational.dx(), sign * rational.dz());
    }
    return new TrackAngleDisplay((int) Math.signum(actualAxis.x), (int) Math.signum(actualAxis.z));
  }

  public String angle() {
    double angle = (Math.toDegrees(Math.atan2(z, x)) + 180) % 180;
    return Math.abs(angle - Math.rint(angle)) < 1e-9
        ? String.format(Locale.ROOT, "%.0f°", angle)
        : String.format(Locale.ROOT, "%.3f°", angle);
  }

  public String ratio() {
    return String.format(Locale.ROOT, "ΔX:ΔZ = %+d:%+d", x, z);
  }
}
