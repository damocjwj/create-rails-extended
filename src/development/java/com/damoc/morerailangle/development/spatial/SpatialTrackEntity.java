/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.spatial;

import com.simibubi.create.content.trains.track.TrackBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Fixture-only local center, independent of the owning block's storage coordinates. */
public final class SpatialTrackEntity extends TrackBlockEntity {
  private Vec3 offset = Vec3.ZERO;

  public SpatialTrackEntity(BlockPos pos, BlockState state) {
    super(SpatialTrackContent.ENTITY.get(), pos, state);
  }

  public Vec3 center() {
    return Vec3.atBottomCenterOf(worldPosition).add(offset);
  }

  public void setCenter(Vec3 center) {
    offset = center.subtract(Vec3.atBottomCenterOf(worldPosition));
    if (offset.lengthSqr() > 1) throw new IllegalArgumentException("Center outside fixture owner");
    notifyUpdate();
  }

  @Override
  protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean packet) {
    super.write(tag, registries, packet);
    tag.putDouble("SpatialX", offset.x);
    tag.putDouble("SpatialY", offset.y);
    tag.putDouble("SpatialZ", offset.z);
  }

  @Override
  protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean packet) {
    super.read(tag, registries, packet);
    offset =
        new Vec3(tag.getDouble("SpatialX"), tag.getDouble("SpatialY"), tag.getDouble("SpatialZ"));
  }
}
