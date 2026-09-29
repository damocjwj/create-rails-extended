/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.spatial;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;

/** No item, production registration, or player placement entry point. */
public final class SpatialTrackContent {
  private static final DeferredRegister.Blocks BLOCKS =
      DeferredRegister.createBlocks("morerailangle_development");
  private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
      DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "morerailangle_development");
  public static final DeferredBlock<SpatialTrackBlock> TRACK =
      BLOCKS.register("spatial_track", SpatialTrackBlock::new);
  public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SpatialTrackEntity>>
      ENTITY =
          ENTITIES.register(
              "spatial_track",
              () -> BlockEntityType.Builder.of(SpatialTrackEntity::new, TRACK.get()).build(null));

  private SpatialTrackContent() {}

  public static void register(IEventBus bus) {
    BLOCKS.register(bus);
    ENTITIES.register(bus);
  }

  public static boolean enabled() {
    return Boolean.getBoolean("morerailangle.spatialTrackCheck");
  }
}
