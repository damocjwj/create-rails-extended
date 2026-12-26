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
import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.damoc.morerailangle.track.spatial.SpatialPlane;
import com.damoc.morerailangle.track.spatial.SpatialStraightLinks;
import com.damoc.morerailangle.track.spatial.SpatialTrackPlacement;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import com.simibubi.create.content.trains.track.*;
import java.util.*;
import net.createmod.catnip.levelWrappers.SchematicLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** Blueprint-only validation and requirements. Never changes the source world or prices. */
public final class TrackSchematicData {
  private static final String RATIONAL_ID = "morerailangle:rational_track_anchor";
  private static final String SPATIAL_ID = "morerailangle:spatial_track_anchor";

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
          String id = nbt.getString("id");
          if (!id.equals(RATIONAL_ID) && !id.equals(SPATIAL_ID)) return;
          Direction face =
              id.equals(RATIONAL_ID) ? Direction.UP : Direction.byName(nbt.getString("FaceNormal"));
          if (face == null) face = Direction.DOWN;
          var links = nbt.getList("StraightLinks", 10);
          var retained = new ListTag();
          for (int i = 0; i < links.size(); i++) {
            var link = links.getCompound(i);
            var delta = BlockPos.of(link.getLong("Offset"));
            var peer = pos.offset(delta);
            var other = data.get(peer);
            if (other == null || !other.getString("id").equals(id)) continue;
            if (id.equals(SPATIAL_ID)) {
              Direction otherFace = Direction.byName(other.getString("FaceNormal"));
              if (otherFace != face) continue;
            }
            var axis =
                RationalAxis.fromDirection(
                    SpatialPlane.toLocalVector(face, Vec3.atLowerCornerOf(delta)));
            Integer k = axis == null ? null : SpatialPlane.primitiveCount(pos, peer, face, axis);
            if (k == null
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
            boolean special =
                involvesRational(curve)
                    || SpatialCurves.isSpatial(curve)
                    || source.getBlockEntity(origin.offset(pos)) instanceof CarrierTrackNode
                    || source.getBlockEntity(origin.offset(curve.getKey()))
                        instanceof CarrierTrackNode;
            if (!special || hasReverseCurve(data.get(curve.getKey()), curve))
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

  public static boolean compatible(CarrierTrackNode existing, CarrierTrackNode incoming) {
    if (existing.getClass() != incoming.getClass()) return false;
    if (existing.carrierFace() != incoming.carrierFace()) return false;
    if (!existing.lanes().keySet().containsAll(incoming.lanes().keySet())
        && ((existing instanceof TrackBlockEntity be && be.boundLocation != null)
            || (existing.getLevel() != null
                && (existing instanceof RationalTrackBlockEntity
                    ? TrackOverlay.bound(existing.getLevel(), existing.getBlockPos())
                    : SpatialTrackPlacement.spatialBound(
                        existing.getLevel(), existing.getBlockPos(), existing.carrierFace())))))
      return false;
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

  public static ItemRequirement requirement(CarrierTrackNode node, BlockGetter destination) {
    var existing = nodeAt(destination, node.getBlockPos());
    if (existing != null && !compatible(existing, node)) return ItemRequirement.INVALID;
    Direction face = node.carrierFace();
    Map<Item, Integer> costs = new LinkedHashMap<>();
    node.lanes()
        .forEach(
            (lane, material) -> {
              if (existing == null || !existing.lanes().containsKey(lane)) add(costs, material, 1);
            });
    node.straightLinks()
        .forEach(
            (peer, material) -> {
              if (!linkPaid(node, peer, destination)
                  && ownsNewLink(node, peer, face, destination)) {
                var axis =
                    RationalAxis.fromDirection(
                        SpatialPlane.toLocalVector(
                            face, Vec3.atLowerCornerOf(peer.subtract(node.getBlockPos()))));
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

  private static CarrierTrackNode nodeAt(BlockGetter world, BlockPos pos) {
    return world != null && world.getBlockEntity(pos) instanceof CarrierTrackNode node
        ? node
        : null;
  }

  private static boolean linkPaid(CarrierTrackNode owner, BlockPos b, BlockGetter world) {
    BlockPos a = owner.getBlockPos();
    var first = nodeAt(world, a);
    var second = nodeAt(world, b);
    return first != null
            && first.getClass() == owner.getClass()
            && first.straightLinks().containsKey(b)
        || second != null
            && second.getClass() == owner.getClass()
            && second.straightLinks().containsKey(a);
  }

  /** If exactly one endpoint already has this lane, the newly printed endpoint pays. */
  private static boolean ownsNewLink(
      CarrierTrackNode owner, BlockPos b, Direction face, BlockGetter world) {
    BlockPos a = owner.getBlockPos();
    var axis =
        RationalAxis.fromDirection(
            SpatialPlane.toLocalVector(face, Vec3.atLowerCornerOf(b.subtract(a))));
    var first = nodeAt(world, a);
    var second = nodeAt(world, b);
    boolean hasFirst =
        first != null
            && first.getClass() == owner.getClass()
            && first.carrierFace() == face
            && first.hasAxis(axis);
    boolean hasSecond =
        second != null
            && second.getClass() == owner.getClass()
            && second.carrierFace() == face
            && second.hasAxis(axis);
    return hasFirst != hasSecond ? !hasFirst : a.compareTo(b) < 0;
  }

  /**
   * Detached shot data: a free reuse must not persist an unpaid half-link before its owner fires.
   */
  public static BlockEntity printingCopy(CarrierTrackNode node, Level destination) {
    var be = (BlockEntity) node;
    var tag = be.saveWithFullMetadata(destination.registryAccess());
    var kept = new ListTag();
    var links = tag.getList("StraightLinks", 10);
    Direction face = node.carrierFace();
    for (int i = 0; i < links.size(); i++) {
      var link = links.getCompound(i);
      var peer = node.getBlockPos().offset(BlockPos.of(link.getLong("Offset")));
      if (linkPaid(node, peer, destination) || ownsNewLink(node, peer, face, destination))
        kept.add(link);
    }
    tag.put("StraightLinks", kept);
    return BlockEntity.loadStatic(
        node.getBlockPos(), node.getBlockState(), tag, destination.registryAccess());
  }

  /** Reconcile only a saved, paid half-link and a compatible node; never invent a connection. */
  public static void restorePrintedLinks(CarrierTrackNode node) {
    var world = node.getLevel();
    if (world == null || world.isClientSide || world instanceof SchematicLevel) return;
    Direction face = node.carrierFace();
    boolean rational = node instanceof RationalTrackBlockEntity;
    var changed = new LinkedHashSet<BlockPos>();
    for (var axis : RationalAxis.values()) {
      if (!node.hasAxis(axis)) continue;
      for (int sign : new int[] {-1, 1}) {
        var pos = SpatialPlane.offset(node.getBlockPos(), face, axis, sign);
        if (!world.isLoaded(pos)) continue;
        var peer = nodeAt(world, pos);
        if (peer == null
            || peer.getClass() != node.getClass()
            || peer.carrierFace() != face
            || !peer.hasAxis(axis)) continue;
        var material = node.straightLinks().get(pos);
        var reverse = peer.straightLinks().get(node.getBlockPos());
        if (material == null) material = reverse;
        if (material == null || reverse != null && reverse != material) continue;
        if (rational) {
          RationalStraightLinks.connect(world, node.getBlockPos(), pos, material, changed);
        } else {
          SpatialStraightLinks.connect(world, node.getBlockPos(), pos, material, changed);
        }
      }
    }
    if (rational) {
      RationalStraightLinks.flush(world, changed);
    } else {
      SpatialStraightLinks.flush(world, changed);
    }
  }

  /** Called after a complete temporary blueprint has loaded/transformed, never on a live level. */
  public static void sanitize(SchematicLevel level) {
    var nodes = new ArrayList<CarrierTrackNode>();
    var tracks = new ArrayList<TrackBlockEntity>();
    level
        .getBlockEntities()
        .forEach(
            be -> {
              if (be instanceof CarrierTrackNode node) nodes.add(node);
              if (be instanceof TrackBlockEntity track) tracks.add(track);
            });
    var retained = new IdentityHashMap<CarrierTrackNode, Set<BlockPos>>();
    for (var node : nodes) {
      Direction face = node.carrierFace();
      var peers = new HashSet<BlockPos>();
      node.straightLinks()
          .forEach(
              (peer, material) -> {
                if (!(level.getBlockEntity(peer) instanceof CarrierTrackNode other)) return;
                if (other.getClass() != node.getClass() || other.carrierFace() != face) return;
                var axis =
                    RationalAxis.fromDirection(
                        SpatialPlane.toLocalVector(
                            face, Vec3.atLowerCornerOf(peer.subtract(node.getBlockPos()))));
                Integer k =
                    axis == null
                        ? null
                        : SpatialPlane.primitiveCount(node.getBlockPos(), peer, face, axis);
                if (k != null
                    && Math.abs(k) == 1
                    && node.hasAxis(axis)
                    && other.hasAxis(axis)
                    && material == other.straightLinks().get(node.getBlockPos())) peers.add(peer);
              });
      retained.put(node, peers);
    }
    retained.forEach(CarrierTrackNode::retainSchematicLinks);
    for (var track : tracks)
      track
          .getConnections()
          .entrySet()
          .removeIf(
              entry -> {
                var curve = entry.getValue();
                if (!(track instanceof CarrierTrackNode)
                    && !(level.getBlockEntity(entry.getKey()) instanceof CarrierTrackNode)
                    && !involvesRational(curve)
                    && !SpatialCurves.isSpatial(curve)) return false;
                return !(level.getBlockEntity(entry.getKey()) instanceof TrackBlockEntity other)
                    || !other.getConnections().containsKey(track.getBlockPos());
              });
  }

  public static boolean involvesRational(BezierConnection curve) {
    if (CenteredCurve.active(curve)) return true;
    return RationalAxis.fromDirection(curve.axes.getFirst()) != null
        || RationalAxis.fromDirection(curve.axes.getSecond()) != null;
  }
}
