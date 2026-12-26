/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

import com.damoc.morerailangle.track.TrackStyle;
import com.simibubi.create.content.trains.track.TrackMaterial;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ModelEvent;

/**
 * Optional resource adapter. No Railways classes are referenced or loaded on either distribution.
 */
public final class TrackModelParts {
  public record BeamPart(PartialModel model, double centerHeight) {}

  private static List<BeamPart> monorail = List.of();

  private TrackModelParts() {}

  static void register(ModelEvent.RegisterAdditional event) {
    if (!ModList.get().isLoaded("railways")) return;
    // Railways 0.2.1: a 10/16 middle and two 3/16 caps form the native one-block beam.
    monorail = List.of(beam("middle", .5), beam("top", .8125), beam("bottom", .1875));
    for (var part : monorail)
      event.register(ModelResourceLocation.standalone(part.model().modelLocation()));
  }

  private static BeamPart beam(String name, double height) {
    return new BeamPart(
        PartialModel.of(
            ResourceLocation.fromNamespaceAndPath(
                "railways", "block/monorail/monorail/segment_" + name)),
        height);
  }

  public static List<BeamPart> monorail() {
    return monorail;
  }

  public static RenderType renderType(TrackMaterial material) {
    // PhantomSpriteManager changes the source sprite's visibility; retain its alpha, not a fake
    // model.
    return TrackStyle.of(material).phantom() ? RenderType.translucent() : RenderType.cutoutMipped();
  }
}
