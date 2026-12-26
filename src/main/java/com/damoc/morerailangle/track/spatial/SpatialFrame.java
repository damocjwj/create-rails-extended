/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track.spatial;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;

/** Right-handed frame: local X is forward, Y is the rail normal, Z is lateral. */
public final class SpatialFrame {
  private final Vec3 origin;
  private final Quaterniond rotation;

  private SpatialFrame(Vec3 origin, Quaterniond rotation) {
    if (!finite(origin) || !rotation.isFinite()) {
      throw new IllegalArgumentException("Nonfinite frame");
    }
    this.origin = origin;
    this.rotation = new Quaterniond(rotation).normalize();
  }

  public static SpatialFrame of(Vec3 origin, Vec3 tangent, Vec3 normal) {
    if (!finite(tangent) || !finite(normal) || tangent.lengthSqr() < 1e-12) {
      throw new IllegalArgumentException("Degenerate tangent");
    }
    Vec3 x = tangent.normalize();
    Vec3 projected = normal.subtract(x.scale(normal.dot(x)));
    if (projected.lengthSqr() < 1e-12) {
      throw new IllegalArgumentException("Degenerate rail normal");
    }
    Vec3 y = projected.normalize();
    Vec3 z = x.cross(y);
    return new SpatialFrame(
        origin,
        new Quaterniond()
            .setFromNormalized(new Matrix3d(x.x, x.y, x.z, y.x, y.y, y.z, z.x, z.y, z.z)));
  }

  /**
   * Builds a right-handed rotation matching Create's track segment/rail models where local +Z is
   * forward, local +Y is the rail normal, and local +X is {@code up x forward}.
   */
  public static Quaternionf modelRotation(Vec3 forwardZ, Vec3 upY) {
    if (!finite(forwardZ) || !finite(upY) || forwardZ.lengthSqr() < 1e-12) {
      return new Quaternionf();
    }
    Vec3 z = forwardZ.normalize();
    Vec3 projected = upY.subtract(z.scale(upY.dot(z)));
    if (projected.lengthSqr() < 1e-12) {
      return new Quaternionf();
    }
    Vec3 y = projected.normalize();
    Vec3 x = y.cross(z);
    Quaterniond q =
        new Quaterniond()
            .setFromNormalized(new Matrix3d(x.x, x.y, x.z, y.x, y.y, y.z, z.x, z.y, z.z))
            .normalize();
    return new Quaternionf(q);
  }

  public Vec3 origin() {
    return origin;
  }

  public Quaterniond rotation() {
    return new Quaterniond(rotation);
  }

  public SpatialFrame withLocalYawDegrees(double yawDegrees) {
    if (Math.abs(yawDegrees) < 1e-6) {
      return this;
    }
    return new SpatialFrame(
        origin,
        rotation.mul(new Quaterniond().rotationY(Math.toRadians(yawDegrees)), new Quaterniond()));
  }

  public SpatialFrame withOrigin(Vec3 newOrigin) {
    return new SpatialFrame(newOrigin, rotation);
  }

  public Vec3 rotate(Vec3 local) {
    Vector3d v = rotation.transform(new Vector3d(local.x, local.y, local.z));
    return new Vec3(v.x, v.y, v.z);
  }

  public Vec3 inverseRotate(Vec3 world) {
    Vector3d v = rotation.transformInverse(new Vector3d(world.x, world.y, world.z));
    return new Vec3(v.x, v.y, v.z);
  }

  public Vec3 toWorld(Vec3 local) {
    return origin.add(rotate(local));
  }

  public Vec3 toLocal(Vec3 world) {
    return inverseRotate(world.subtract(origin));
  }

  public SpatialFrame interpolate(SpatialFrame next, double alpha) {
    if (alpha < 0 || alpha > 1) {
      throw new IllegalArgumentException("Invalid interpolation fraction");
    }
    Quaterniond q = next.rotation();
    if (rotation.dot(q) < 0) {
      q.set(-q.x, -q.y, -q.z, -q.w);
    }
    return new SpatialFrame(origin.lerp(next.origin, alpha), rotation().slerp(q, alpha));
  }

  public double angularDistance(SpatialFrame other) {
    return 2 * Math.acos(Math.min(1, Math.abs(rotation.dot(other.rotation))));
  }

  public AABB bounds(AABB box) {
    AABB result = null;
    for (int i = 0; i < 8; i++) {
      Vec3 p =
          toWorld(
              new Vec3(
                  (i & 1) == 0 ? box.minX : box.maxX,
                  (i & 2) == 0 ? box.minY : box.maxY,
                  (i & 4) == 0 ? box.minZ : box.maxZ));
      AABB corner = new AABB(p, p);
      result = result == null ? corner : result.minmax(corner);
    }
    return result;
  }

  private static boolean finite(Vec3 v) {
    return Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z);
  }
}
