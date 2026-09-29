/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.diagnostics;

import com.simibubi.create.foundation.collision.Matrix3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = Matrix3d.class, remap = false)
public interface SpatialMatrixAccessor {
  @Accessor("m00")
  void spatial$m00(double value);

  @Accessor("m01")
  void spatial$m01(double value);

  @Accessor("m02")
  void spatial$m02(double value);

  @Accessor("m10")
  void spatial$m10(double value);

  @Accessor("m11")
  void spatial$m11(double value);

  @Accessor("m12")
  void spatial$m12(double value);

  @Accessor("m20")
  void spatial$m20(double value);

  @Accessor("m21")
  void spatial$m21(double value);

  @Accessor("m22")
  void spatial$m22(double value);
}
