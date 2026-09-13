/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.network;

import com.damoc.morerailangle.MoreRailAngle;
import com.damoc.morerailangle.track.AngleLockState;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Request serverbound, authoritative acknowledgement clientbound; no placement coordinates from
 * client.
 */
public record AngleSelectionPayload(long sequence, InteractionHand hand, int axis)
    implements CustomPacketPayload {
  public static final Type<AngleSelectionPayload> TYPE =
      new Type<>(ResourceLocation.fromNamespaceAndPath(MoreRailAngle.MOD_ID, "angle_selection"));
  public static final StreamCodec<RegistryFriendlyByteBuf, AngleSelectionPayload> CODEC =
      StreamCodec.of(
          (buf, value) -> {
            buf.writeVarLong(value.sequence());
            buf.writeBoolean(value.hand() == InteractionHand.OFF_HAND);
            buf.writeVarInt(value.axis());
          },
          buf ->
              new AngleSelectionPayload(
                  buf.readVarLong(),
                  buf.readBoolean() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND,
                  buf.readVarInt()));

  @Override
  public Type<? extends CustomPacketPayload> type() {
    return TYPE;
  }

  public static void register(RegisterPayloadHandlersEvent event) {
    event
        .registrar("2")
        .playBidirectional(
            TYPE,
            CODEC,
            (value, context) -> {
              var player = context.player();
              if (player.level().isClientSide)
                AngleLockState.acknowledge(player, value.sequence(), value.axis());
              else {
                int axis =
                    AngleLockState.accept(player, value.sequence(), value.hand(), value.axis());
                context.reply(new AngleSelectionPayload(value.sequence(), value.hand(), axis));
              }
            });
  }
}
