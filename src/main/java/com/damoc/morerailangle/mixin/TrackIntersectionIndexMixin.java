/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.track.*;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.trains.graph.*;
import java.util.*;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value = TrackGraph.class, remap = false)
abstract class TrackIntersectionIndexMixin implements TrackIntersectionAccess {
  @Shadow Map<TrackNodeLocation, TrackNode> nodes;
  @Shadow Map<TrackNode, Map<TrackNode, TrackEdge>> connectionsByNode;
  @Unique private TrackIntersectionIndex morerailangle$index;

  @Override
  public Collection<TrackNode> morerailangle$intersectionCandidates(TrackEdge edge) {
    if (morerailangle$index == null) {
      morerailangle$index = new TrackIntersectionIndex();
      connectionsByNode.forEach(
          (node, edges) -> {
            if (nodes.get(node.getLocation()) == node)
              morerailangle$index.update(node, edges.values());
          });
    }
    return morerailangle$index.query(edge);
  }

  @Override
  public void morerailangle$invalidateIntersectionIndex() {
    morerailangle$index = null;
  }

  @Unique
  private void morerailangle$refresh(TrackNode node) {
    if (morerailangle$index == null) return;
    var edges = connectionsByNode.get(node);
    if (nodes.get(node.getLocation()) != node || edges == null) morerailangle$index.remove(node);
    else morerailangle$index.update(node, edges.values());
  }

  @WrapOperation(
      method = "connectNodes",
      at =
          @At(
              value = "INVOKE",
              target = "Ljava/util/Map;values()Ljava/util/Collection;",
              ordinal = 1),
      require = 1,
      allow = 1)
  private Collection<TrackNode> nearbySources(
      Map<TrackNodeLocation, TrackNode> map,
      Operation<Collection<TrackNode>> original,
      @Local(name = "graph") TrackGraph graph,
      @Local(name = "edge") TrackEdge edge) {
    return ((TrackIntersectionAccess) graph).morerailangle$intersectionCandidates(edge);
  }

  @Inject(method = "putConnection", at = @At("RETURN"), require = 1)
  private void connectionChanged(
      TrackNode from, TrackNode to, TrackEdge edge, CallbackInfoReturnable<Boolean> cir) {
    morerailangle$refresh(from);
  }

  @Inject(method = "disconnectNodes", at = @At("RETURN"), require = 1)
  private void disconnected(TrackNode a, TrackNode b, CallbackInfo ci) {
    morerailangle$refresh(a);
    morerailangle$refresh(b);
  }

  @Inject(method = "removeNode", at = @At("HEAD"), require = 1)
  private void removing(
      LevelAccessor level, TrackNodeLocation location, CallbackInfoReturnable<Boolean> cir) {
    // Removal and subsequent topology reconstruction are uncommon compared to pair queries.
    // Rebuild lazily to include every inbound removal, including partially constructed graphs.
    morerailangle$invalidateIntersectionIndex();
  }

  @Inject(method = "transferAll", at = @At("HEAD"), require = 1)
  private void merging(TrackGraph other, CallbackInfo ci) {
    morerailangle$invalidateIntersectionIndex();
    ((TrackIntersectionAccess) other).morerailangle$invalidateIntersectionIndex();
  }

  @Inject(method = "transfer", at = @At("HEAD"), require = 1)
  private void transferring(
      LevelAccessor level, TrackNode node, TrackGraph other, CallbackInfo ci) {
    morerailangle$invalidateIntersectionIndex();
    ((TrackIntersectionAccess) other).morerailangle$invalidateIntersectionIndex();
  }
}
