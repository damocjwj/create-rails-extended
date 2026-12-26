/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.spatial;

import com.simibubi.create.Create;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * A test runner, not an alternative train ticker. Never calls Train.tick or teleports carriages.
 */
@EventBusSubscriber(modid = "morerailangle_development")
public final class SpatialTestSession {
  private static MinecraftServer owner;
  private static List<SpatialJourney> journeys = List.of();
  public static volatile String failure;
  public static volatile boolean done;
  public static volatile String status = "not started";

  public record View(String name, String platform, net.minecraft.world.phys.Vec3 position) {}

  public static volatile List<View> views = List.of();

  private SpatialTestSession() {}

  @SubscribeEvent
  public static void stopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
    if (event.getServer() != owner) return;
    owner = null;
    journeys = List.of();
    views = List.of();
  }

  public static void start(MinecraftServer server, List<SpatialJourney> cases) {
    owner = server;
    journeys = List.copyOf(cases);
    failure = null;
    done = false;
  }

  public static void pause() {
    for (var journey : journeys) {
      journey.train().speed = journey.train().targetSpeed = 0;
    }
    journeys = List.of();
    views = List.of();
    done = false;
  }

  @SubscribeEvent
  public static void tick(ServerTickEvent.Post event) {
    if (event.getServer() != owner || failure != null || done || journeys.isEmpty()) return;
    try {
      for (var journey : journeys) journey.tick();
      status = journeys.stream().map(SpatialJourney::status).toList().toString();
      views =
          journeys.stream()
              .filter(j -> j.platform() != null && j.observed() != null)
              .map(
                  j ->
                      new View(
                          j.train().name.getString().contains("roll") ? "roll" : "climb",
                          j.platform(),
                          j.observed().origin()))
              .toList();
      done = journeys.stream().allMatch(SpatialJourney::completed);
    } catch (Throwable t) {
      failure = t.toString();
      for (var journey : journeys) journey.train().speed = journey.train().targetSpeed = 0;
      Create.LOGGER.error("SPATIAL TEST FAILED: {}", status, t);
    }
  }
}
