/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.spatial;

import com.damoc.morerailangle.development.diagnostics.SpatialMatrixAccessor;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity.ContraptionRotationState;
import com.simibubi.create.foundation.collision.Matrix3d;

/** Create's collider consumes a world-to-local matrix, the inverse of the render quaternion. */
public final class SpatialRotationState extends ContraptionRotationState {
  private final Matrix3d rotation = new Matrix3d();

  public SpatialRotationState(SpatialFrame frame) {
    var m = new org.joml.Matrix3d().set(frame.rotation().conjugate());
    var access = (SpatialMatrixAccessor) rotation;
    access.spatial$m00(m.m00());
    access.spatial$m01(m.m10());
    access.spatial$m02(m.m20());
    access.spatial$m10(m.m01());
    access.spatial$m11(m.m11());
    access.spatial$m12(m.m21());
    access.spatial$m20(m.m02());
    access.spatial$m21(m.m12());
    access.spatial$m22(m.m22());
  }

  @Override
  public Matrix3d asMatrix() {
    return rotation;
  }

  @Override
  public boolean hasVerticalRotation() {
    return true;
  }

  @Override
  public float getYawOffset() {
    return 0;
  }
}
