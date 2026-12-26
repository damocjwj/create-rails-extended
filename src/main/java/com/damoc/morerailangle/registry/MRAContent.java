/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.registry;

import com.damoc.morerailangle.MoreRailAngle;
import com.damoc.morerailangle.track.RationalTrackBlock;
import com.damoc.morerailangle.track.RationalTrackBlockEntity;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlock;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class MRAContent {
  public static final DeferredRegister.Blocks BLOCKS =
      DeferredRegister.createBlocks(MoreRailAngle.MOD_ID);
  public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
      DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MoreRailAngle.MOD_ID);

  public static final DeferredBlock<RationalTrackBlock> RATIONAL_TRACK_ANCHOR =
      BLOCKS.register("rational_track_anchor", RationalTrackBlock::new);

  public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RationalTrackBlockEntity>>
      RATIONAL_TRACK_ANCHOR_BE =
          BLOCK_ENTITIES.register(
              "rational_track_anchor",
              () ->
                  BlockEntityType.Builder.of(
                          RationalTrackBlockEntity::new, RATIONAL_TRACK_ANCHOR.get())
                      .build(null));

  public static final DeferredBlock<SpatialTrackBlock> SPATIAL_TRACK_ANCHOR =
      BLOCKS.register("spatial_track_anchor", SpatialTrackBlock::new);

  public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SpatialTrackBlockEntity>>
      SPATIAL_TRACK_ANCHOR_BE =
          BLOCK_ENTITIES.register(
              "spatial_track_anchor",
              () ->
                  BlockEntityType.Builder.of(
                          SpatialTrackBlockEntity::new, SPATIAL_TRACK_ANCHOR.get())
                      .build(null));

  private MRAContent() {}

  public static void register(IEventBus modBus) {
    BLOCKS.register(modBus);
    BLOCK_ENTITIES.register(modBus);
  }
}
