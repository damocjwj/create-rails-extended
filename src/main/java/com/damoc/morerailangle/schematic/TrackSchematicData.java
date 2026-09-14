/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.schematic;

import com.damoc.morerailangle.track.*;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import com.simibubi.create.content.trains.track.*;
import java.util.*;
import net.createmod.catnip.levelWrappers.SchematicLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** Blueprint-only validation and requirements. Never changes the source world or prices. */
public final class TrackSchematicData {
  private TrackSchematicData() {}

  /** Filter only the exported copy. All offsets here are relative to the template block owner. */
  public static CompoundTag sanitizeExport(CompoundTag tag, Level source, BlockPos origin) {
    var blocks = tag.getList("blocks", 10);
    Map<BlockPos, CompoundTag> data = new HashMap<>();
    for (int i = 0; i < blocks.size(); i++) {
      var block = blocks.getCompound(i);
      if (!block.contains("nbt", 10)) continue;
      var p = block.getList("pos", 3);
      data.put(new BlockPos(p.getInt(0), p.getInt(1), p.getInt(2)), block.getCompound("nbt"));
    }
    var linksToKeep = new HashMap<BlockPos, ListTag>();
    data.forEach(
        (pos, nbt) -> {
          if (!nbt.getString("id").equals("morerailangle:rational_track_anchor")) return;
          var links = nbt.getList("StraightLinks", 10);
          var retained = new ListTag();
          for (int i = 0; i < links.size(); i++) {
            var link = links.getCompound(i);
            var delta = BlockPos.of(link.getLong("Offset"));
            var peer = pos.offset(delta);
            var other = data.get(peer);
            var axis = RationalAxis.fromDirection(Vec3.atLowerCornerOf(delta));
            Integer k = axis == null ? null : RationalTrackGeometry.primitiveCount(pos, peer, axis);
            if (other == null
                || k == null
                || Math.abs(k) != 1
                || !hasLane(nbt, TrackLane.of(axis))
                || !hasLane(other, TrackLane.of(axis))) continue;
            var reverse = other.getList("StraightLinks", 10);
            for (int j = 0; j < reverse.size(); j++) {
              var back = reverse.getCompound(j);
              if (BlockPos.of(back.getLong("Offset")).equals(pos.subtract(peer))
                  && back.getString("Material").equals(link.getString("Material"))) {
                retained.add(link.copy());
                break;
              }
            }
          }
          linksToKeep.put(pos, retained);
        });
    linksToKeep.forEach((pos, kept) -> data.get(pos).put("StraightLinks", kept));
    data.forEach(
        (pos, nbt) -> {
          if (!nbt.contains("Connections", 9)) return;
          var curves = nbt.getList("Connections", 10);
          var kept = new ListTag();
          for (int i = 0; i < curves.size(); i++) {
            var saved = curves.getCompound(i);
            var curve = new BezierConnection(saved, pos);
            boolean rational =
                involvesRational(curve)
                    || source.getBlockEntity(origin.offset(pos)) instanceof RationalTrackBlockEntity
                    || source.getBlockEntity(origin.offset(curve.getKey()))
                        instanceof RationalTrackBlockEntity;
            if (!rational || hasReverseCurve(data.get(curve.getKey()), curve))
              kept.add(saved.copy());
          }
          nbt.put("Connections", kept);
        });
    return tag;
  }

  private static boolean hasReverseCurve(CompoundTag peer, BezierConnection curve) {
    if (peer == null) return false;
    var connections = peer.getList("Connections", 10);
    for (int i = 0; i < connections.size(); i++) {
      var reverse = new BezierConnection(connections.getCompound(i), curve.getKey());
      if (reverse.getKey().equals(curve.bePositions.getFirst())
          && reverse.equalsSansMaterial(curve.secondary())) return true;
    }
    return false;
  }

  private static boolean hasLane(CompoundTag tag, TrackLane lane) {
    var lanes = tag.getList("Lanes", 10);
    for (int i = 0; i < lanes.size(); i++)
      if (lanes.getCompound(i).getInt("Axis") == lane.id()) return true;
    return false;
  }

  public static boolean compatible(
      RationalTrackBlockEntity existing, RationalTrackBlockEntity incoming) {
    if (!existing.lanes().keySet().containsAll(incoming.lanes().keySet())
        && (existing.boundLocation != null
            || existing.getLevel() != null
                && TrackOverlay.bound(existing.getLevel(), existing.getBlockPos()))) return false;
    for (var entry : incoming.straightLinks().entrySet()) {
      var old = existing.straightLinks().get(entry.getKey());
      if (old != null && old != entry.getValue()) return false;
    }
    for (var entry : incoming.getConnections().entrySet()) {
      var old = existing.getConnections().get(entry.getKey());
      if (old != null && !old.equalsSansMaterial(entry.getValue())) return false;
    }
    return true;
  }

  public static ItemRequirement requirement(
      RationalTrackBlockEntity node, BlockGetter destination) {
    var existing = nodeAt(destination, node.getBlockPos());
    if (existing != null && !compatible(existing, node)) return ItemRequirement.INVALID;
    Map<Item, Integer> costs = new LinkedHashMap<>();
    node.lanes()
        .forEach(
            (lane, material) -> {
              if (existing == null || !existing.lanes().containsKey(lane)) add(costs, material, 1);
            });
    node.straightLinks()
        .forEach(
            (peer, material) -> {
              if (!linkPaid(node.getBlockPos(), peer, destination)
                  && ownsNewLink(node.getBlockPos(), peer, destination)) {
                var axis =
                    RationalAxis.fromDirection(
                        Vec3.atLowerCornerOf(peer.subtract(node.getBlockPos())));
                if (axis != null) add(costs, material, axis.cost() - 1);
              }
            });
    node.getConnections()
        .forEach(
            (peer, curve) -> {
              if (!curve.isPrimary()
                  || existing != null && existing.getConnections().containsKey(peer)) return;
              add(costs, curve.getMaterial(), curve.getTrackItemCost());
              if (curve.getGirderItemCost() > 0)
                costs.merge(
                    AllBlocks.METAL_GIRDER.asItem(), curve.getGirderItemCost(), Integer::sum);
            });
    return new SchematicTrackRequirement(costs);
  }

  private static void add(Map<Item, Integer> costs, TrackMaterial material, int count) {
    if (count > 0) costs.merge(material.asStack().getItem(), count, Integer::sum);
  }

  private static RationalTrackBlockEntity nodeAt(BlockGetter world, BlockPos pos) {
    return world != null && world.getBlockEntity(pos) instanceof RationalTrackBlockEntity node
        ? node
        : null;
  }

  private static boolean linkPaid(BlockPos a, BlockPos b, BlockGetter world) {
    var first = nodeAt(world, a);
    var second = nodeAt(world, b);
    return first != null && first.straightLinks().containsKey(b)
        || second != null && second.straightLinks().containsKey(a);
  }

  /** If exactly one endpoint already has this lane, the newly printed endpoint pays. */
  private static boolean ownsNewLink(BlockPos a, BlockPos b, BlockGetter world) {
    var axis = RationalAxis.fromDirection(Vec3.atLowerCornerOf(b.subtract(a)));
    var first = nodeAt(world, a);
    var second = nodeAt(world, b);
    boolean hasFirst = first != null && first.hasAxis(axis);
    boolean hasSecond = second != null && second.hasAxis(axis);
    return hasFirst != hasSecond ? !hasFirst : a.compareTo(b) < 0;
  }

  /**
   * Detached shot data: a free reuse must not persist an unpaid half-link before its owner fires.
   */
  public static RationalTrackBlockEntity printingCopy(
      RationalTrackBlockEntity node, Level destination) {
    var tag = node.saveWithFullMetadata(destination.registryAccess());
    var kept = new ListTag();
    var links = tag.getList("StraightLinks", 10);
    for (int i = 0; i < links.size(); i++) {
      var link = links.getCompound(i);
      var peer = node.getBlockPos().offset(BlockPos.of(link.getLong("Offset")));
      if (linkPaid(node.getBlockPos(), peer, destination)
          || ownsNewLink(node.getBlockPos(), peer, destination)) kept.add(link);
    }
    tag.put("StraightLinks", kept);
    return (RationalTrackBlockEntity)
        BlockEntity.loadStatic(
            node.getBlockPos(), node.getBlockState(), tag, destination.registryAccess());
  }

  /** Reconcile only a saved, paid half-link and a compatible node; never invent a connection. */
  public static void restorePrintedLinks(RationalTrackBlockEntity node) {
    var world = node.getLevel();
    if (world == null || world.isClientSide || world instanceof SchematicLevel) return;
    var changed = new LinkedHashSet<BlockPos>();
    for (var axis : RationalAxis.values()) {
      if (!node.hasAxis(axis)) continue;
      for (int sign : new int[] {-1, 1}) {
        var pos = axis.offset(node.getBlockPos(), sign, node.getBlockPos().getY());
        if (!world.isLoaded(pos)) continue;
        var peer = nodeAt(world, pos);
        if (peer == null || !peer.hasAxis(axis)) continue;
        var material = node.straightLinks().get(pos);
        var reverse = peer.straightLinks().get(node.getBlockPos());
        if (material == null) material = reverse;
        if (material == null || reverse != null && reverse != material) continue;
        RationalStraightLinks.connect(world, node.getBlockPos(), pos, material, changed);
      }
    }
    RationalStraightLinks.flush(world, changed);
  }

  /** Called after a complete temporary blueprint has loaded/transformed, never on a live level. */
  public static void sanitize(SchematicLevel level) {
    var nodes = new ArrayList<RationalTrackBlockEntity>();
    var tracks = new ArrayList<TrackBlockEntity>();
    level
        .getBlockEntities()
        .forEach(
            be -> {
              if (be instanceof RationalTrackBlockEntity node) nodes.add(node);
              if (be instanceof TrackBlockEntity track) tracks.add(track);
            });
    var retained = new IdentityHashMap<RationalTrackBlockEntity, Set<BlockPos>>();
    for (var node : nodes) {
      var peers = new HashSet<BlockPos>();
      node.straightLinks()
          .forEach(
              (peer, material) -> {
                if (!(level.getBlockEntity(peer) instanceof RationalTrackBlockEntity other)) return;
                var axis =
                    RationalAxis.fromDirection(
                        Vec3.atLowerCornerOf(peer.subtract(node.getBlockPos())));
                Integer k =
                    axis == null
                        ? null
                        : RationalTrackGeometry.primitiveCount(node.getBlockPos(), peer, axis);
                if (k != null
                    && Math.abs(k) == 1
                    && node.hasAxis(axis)
                    && other.hasAxis(axis)
                    && material == other.straightLinks().get(node.getBlockPos())) peers.add(peer);
              });
      retained.put(node, peers);
    }
    retained.forEach(RationalTrackBlockEntity::retainSchematicLinks);
    for (var track : tracks)
      track
          .getConnections()
          .entrySet()
          .removeIf(
              entry -> {
                var curve = entry.getValue();
                if (!(track instanceof RationalTrackBlockEntity)
                    && !(level.getBlockEntity(entry.getKey()) instanceof RationalTrackBlockEntity)
                    && !involvesRational(curve)) return false;
                return !(level.getBlockEntity(entry.getKey()) instanceof TrackBlockEntity other)
                    || !other.getConnections().containsKey(track.getBlockPos());
              });
  }

  public static boolean involvesRational(BezierConnection curve) {
    return RationalAxis.fromDirection(curve.axes.getFirst()) != null
        || RationalAxis.fromDirection(curve.axes.getSecond()) != null;
  }
}
