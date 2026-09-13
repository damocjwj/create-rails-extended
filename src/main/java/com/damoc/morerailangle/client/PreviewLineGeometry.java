/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

import net.minecraft.world.phys.Vec3;

/** Only replaces longitudinal geometry; upstream owns preview gauge, elevation and drawing. */
public record PreviewLineGeometry(Vec3 start, Vec3 inset, Vec3 extent) {
  public static PreviewLineGeometry relocate(
      Vec3 originalStart, Vec3 originalEnd, Vec3 physicalStart, Vec3 physicalEnd) {
    return new PreviewLineGeometry(
        physicalStart.add(originalStart.subtract(originalEnd)),
        Vec3.ZERO,
        physicalEnd.subtract(physicalStart));
  }
}
