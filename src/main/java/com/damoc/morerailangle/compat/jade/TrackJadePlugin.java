/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.compat.jade;

import com.damoc.morerailangle.track.RationalTrackBlock;
import com.damoc.morerailangle.track.RationalTrackBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.*;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.theme.IThemeHelper;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.ui.IElementHelper;

/** Loaded by Jade's optional plugin discovery, never referenced by common mod initialization. */
@WailaPlugin
public final class TrackJadePlugin implements IWailaPlugin {
  @Override
  public void registerClient(IWailaClientRegistration registration) {
    registration.registerBlockComponent(TrackProvider.INSTANCE, RationalTrackBlock.class);
    registration.registerBlockIcon(TrackProvider.INSTANCE, RationalTrackBlock.class);
  }

  public enum TrackProvider implements IBlockComponentProvider {
    INSTANCE;

    private static final ResourceLocation NAME = JadeIds.CORE_OBJECT_NAME;

    @Override
    public ResourceLocation getUid() {
      return ResourceLocation.fromNamespaceAndPath("morerailangle", "track_identity");
    }

    @Override
    public int getDefaultPriority() {
      return 100;
    }

    @Override
    public boolean isRequired() {
      return true;
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
      if (!(accessor.getBlockEntity() instanceof RationalTrackBlockEntity node)
          || !node.hasDisplayTrackData()) return;
      var materials = node.lanes().values().stream().distinct().toList();
      if (materials.isEmpty()) return;
      Component name =
          materials.size() == 1
              ? materials.getFirst().getBlock().getName()
              : Component.translatable("block.morerailangle.generic_crossing");
      // Replacement, not an additional title: respect the user's disabled object-name setting.
      tooltip.replace(NAME, IThemeHelper.get().title(name));
    }

    @Override
    public IElement getIcon(BlockAccessor accessor, IPluginConfig config, IElement current) {
      if (!(accessor.getBlockEntity() instanceof RationalTrackBlockEntity node)
          || !node.hasDisplayTrackData()) return current;
      var materials = node.lanes().values().stream().distinct().toList();
      return materials.size() == 1
          ? IElementHelper.get().item(materials.getFirst().asStack())
          : current;
    }
  }
}
