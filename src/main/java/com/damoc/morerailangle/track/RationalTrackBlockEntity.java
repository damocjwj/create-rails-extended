/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import com.damoc.morerailangle.MoreRailAngle;
import com.damoc.morerailangle.registry.MRAContent;
import com.simibubi.create.content.contraptions.StructureTransform;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackMaterial;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

public class RationalTrackBlockEntity extends TrackBlockEntity implements CarrierTrackNode {
  private static final String BASE_MATERIAL_KEY = "BaseMaterial";
  private ResourceLocation baseMaterial = TrackMaterial.ANDESITE.id;
  private final Map<TrackLane, TrackMaterial> lanes = new LinkedHashMap<>();
  private boolean restoredTrackData;
  private boolean knownTrackMaterials = true;

  public boolean hasRestoredTrackData() {
    return restoredTrackData;
  }

  public boolean hasDisplayTrackData() {
    return restoredTrackData && knownTrackMaterials;
  }

  public Map<TrackLane, TrackMaterial> lanes() {
    return Collections.unmodifiableMap(lanes);
  }

  @Override
  public Direction carrierFace() {
    return Direction.UP;
  }

  public boolean hasAxis(RationalAxis axis) {
    return lanes().containsKey(TrackLane.of(axis));
  }

  public TrackMaterial material(TrackLane lane) {
    return lanes().getOrDefault(lane, TrackMaterial.ANDESITE);
  }

  public boolean addLane(TrackLane lane, TrackMaterial material) {
    if (lanes.putIfAbsent(lane, material) != null) return false;
    restoredTrackData = true;
    knownTrackMaterials = true;
    setChanged();
    notifyUpdate();
    if (level != null) level.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
    return true;
  }

  public void replaceLanes(Map<TrackLane, TrackMaterial> saved) {
    lanes.clear();
    lanes.putAll(saved);
    if (!lanes.isEmpty()) baseMaterial = lanes.values().iterator().next().id;
    initializeDefaultLane();
    restoredTrackData = true;
    knownTrackMaterials = true;
    setChanged();
    notifyUpdate();
  }

  private final Map<BlockPos, TrackMaterial> straightLinks = new LinkedHashMap<>();

  public Map<BlockPos, TrackMaterial> straightLinks() {
    return Collections.unmodifiableMap(straightLinks);
  }

  void putStraightLink(BlockPos peer, TrackMaterial material) {
    straightLinks.put(peer.immutable(), material);
  }

  void removeStraightLink(BlockPos peer) {
    straightLinks.remove(peer);
  }

  void clearStraightLinks() {
    straightLinks.clear();
  }

  public void retainSchematicLinks(java.util.Set<BlockPos> retained) {
    if (!(level instanceof net.createmod.catnip.levelWrappers.SchematicLevel))
      throw new IllegalStateException(
          "Blueprint sanitization requires a temporary schematic level");
    straightLinks.keySet().retainAll(retained);
  }

  private void initializeDefaultLane() {
    if (lanes.isEmpty())
      lanes.put(TrackLane.of(getBlockState().getValue(RationalTrackBlock.AXIS)), getBaseMaterial());
  }

  public RationalTrackBlockEntity(BlockPos pos, BlockState state) {
    this(MRAContent.RATIONAL_TRACK_ANCHOR_BE.get(), pos, state);
  }

  public RationalTrackBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
    super(type, pos, state);
    initializeDefaultLane();
  }

  public TrackMaterial getBaseMaterial() {
    var primary = lanes.get(TrackLane.of(getBlockState().getValue(RationalTrackBlock.AXIS)));
    if (primary != null) return primary;
    TrackMaterial material = TrackMaterial.ALL.get(baseMaterial);
    if (material == null) {
      MoreRailAngle.LOGGER.warn(
          "Missing track material {} at {}; using Create's default", baseMaterial, worldPosition);
      return TrackMaterial.ANDESITE;
    }
    return material;
  }

  @Override
  public void initialize() {
    super.initialize();
    if (restoredTrackData)
      com.damoc.morerailangle.schematic.TrackSchematicData.restorePrintedLinks(this);
  }

  @Override
  @OnlyIn(Dist.CLIENT)
  public AABB getRenderBoundingBox() {
    var result = super.getRenderBoundingBox();
    for (var lane : lanes().keySet()) {
      var direction = lane.vector().normalize();
      for (var range : TrackBody.ranges(level, worldPosition, lane)) {
        var span = range.span();
        var style = range.style();
        double half = span.length() / 2;
        double x = Math.abs(direction.x) * half + style.halfWidth() * Math.abs(direction.z);
        double z = Math.abs(direction.z) * half + style.halfWidth() * Math.abs(direction.x);
        var c = Vec3.atBottomCenterOf(worldPosition).add(direction.scale(span.offset()));
        result =
            result.minmax(new AABB(c.x - x, c.y, c.z - z, c.x + x, c.y + style.height(), c.z + z));
      }
    }
    return result;
  }

  public void setBaseMaterial(TrackMaterial material) {
    baseMaterial = material.id;
    lanes.put(TrackLane.of(getBlockState().getValue(RationalTrackBlock.AXIS)), material);
    restoredTrackData = true;
    knownTrackMaterials = true;
    setChanged();
    notifyUpdate();
  }

  @Override
  protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
    super.write(tag, registries, clientPacket);
    writeTrackData(tag);
  }

  @Override
  public void writeSafe(CompoundTag tag, HolderLookup.Provider registries) {
    super.writeSafe(tag, registries);
    // BlockHelper constructs an incoming BE by this id before invoking IMergeableBE.accept.
    // Without it, the native fallback loads over the existing BE and discards its materials.
    tag.putString(
        "id",
        net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE
            .getKey(getType())
            .toString());
    writeTrackData(tag);
  }

  private void writeTrackData(CompoundTag tag) {
    tag.putString(BASE_MATERIAL_KEY, baseMaterial.toString());
    var laneTags = new ListTag();
    lanes()
        .forEach(
            (axis, material) -> {
              var saved = new CompoundTag();
              saved.putInt("Axis", axis.id());
              saved.putString("Material", material.id.toString());
              laneTags.add(saved);
            });
    tag.put("Lanes", laneTags);
    var links = new ListTag();
    straightLinks.forEach(
        (pos, material) -> {
          var link = new CompoundTag();
          link.putLong("Offset", pos.subtract(worldPosition).asLong());
          link.putString("Material", material.id.toString());
          links.add(link);
        });
    tag.put("StraightLinks", links);
  }

  @Override
  protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
    super.read(tag, registries, clientPacket);
    restoredTrackData = tag.contains("Lanes", 9) || tag.contains(BASE_MATERIAL_KEY, 8);
    knownTrackMaterials = restoredTrackData;
    lanes.clear();
    if (tag.contains(BASE_MATERIAL_KEY)) {
      ResourceLocation parsed = ResourceLocation.tryParse(tag.getString(BASE_MATERIAL_KEY));
      baseMaterial = parsed == null ? TrackMaterial.ANDESITE.id : parsed;
      knownTrackMaterials &= parsed != null && TrackMaterial.ALL.containsKey(parsed);
    }
    var laneTags = tag.getList("Lanes", 10);
    for (int i = 0; i < laneTags.size(); i++) {
      var saved = laneTags.getCompound(i);
      var materialId = ResourceLocation.tryParse(saved.getString("Material"));
      knownTrackMaterials &= materialId != null && TrackMaterial.ALL.containsKey(materialId);
      var axis = TrackLane.byId(saved.getInt("Axis"));
      if (axis != null) lanes.put(axis, TrackMaterial.deserialize(saved.getString("Material")));
    }
    initializeDefaultLane();
    straightLinks.clear();
    var links = tag.getList("StraightLinks", 10);
    for (int i = 0; i < links.size(); i++) {
      var link = links.getCompound(i);
      var peer = worldPosition.offset(BlockPos.of(link.getLong("Offset")));
      var axis = RationalAxis.fromDirection(Vec3.atLowerCornerOf(peer.subtract(worldPosition)));
      if (axis == null || !hasAxis(axis)) continue;
      Integer k = RationalTrackGeometry.primitiveCount(worldPosition, peer, axis);
      if (k != null && Math.abs(k) == 1)
        straightLinks.put(peer, TrackMaterial.deserialize(link.getString("Material")));
    }
    if (clientPacket) RationalPreviewCache.worldRevision++;
    // Optional upstream casing readers can clear HAS_BE. Restore our permanent-carrier invariant
    // after they finish; onRemove deliberately retains this BE during that flag-only transition.
    if (level != null && level.getBlockEntity(worldPosition) == this) {
      var state = level.getBlockState(worldPosition);
      if (state.getBlock() instanceof RationalTrackBlock
          && !state.getValue(RationalTrackBlock.HAS_BE))
        level.setBlock(worldPosition, state.setValue(RationalTrackBlock.HAS_BE, true), 2);
    }
  }

  @Override
  public void transform(BlockEntity be, StructureTransform transform) {
    // With no rotation, an X/Z axis marker has no geometric effect. Native TrackBlockEntity
    // nevertheless skips those transforms entirely, including their horizontal mirror.
    if (transform.rotationAxis == null
        || transform.rotation == net.minecraft.world.level.block.Rotation.NONE) {
      transform =
          new StructureTransform(
              transform.offset,
              Direction.Axis.Y,
              net.minecraft.world.level.block.Rotation.NONE,
              transform.mirror);
    }
    super.transform(be, transform);
    if (transform.rotationAxis != Direction.Axis.Y) return;
    final var horizontalTransform = transform;
    var rotatedLanes = new LinkedHashMap<TrackLane, TrackMaterial>();
    lanes()
        .forEach(
            (lane, material) ->
                rotatedLanes.put(
                    TrackLane.from(
                        com.damoc.morerailangle.track.spatial.SpatialPlane.applyExactUncentered(
                            horizontalTransform, lane.vector())),
                    material));
    lanes.clear();
    lanes.putAll(rotatedLanes);
    var rotated = new LinkedHashMap<BlockPos, TrackMaterial>();
    straightLinks.forEach(
        (peer, material) -> {
          var delta = Vec3.atLowerCornerOf(peer.subtract(worldPosition));
          var target =
              BlockPos.containing(
                  Vec3.atCenterOf(worldPosition)
                      .add(
                          com.damoc.morerailangle.track.spatial.SpatialPlane.applyExactUncentered(
                              horizontalTransform, delta)));
          rotated.put(target, material);
        });
    straightLinks.clear();
    straightLinks.putAll(rotated);
  }

  @Override
  public void accept(BlockEntity incoming) {
    if (!(incoming instanceof RationalTrackBlockEntity other)) return;
    if (!com.damoc.morerailangle.schematic.TrackSchematicData.compatible(this, other)) return;
    other.lanes().forEach(lanes::putIfAbsent);
    other.straightLinks().forEach(straightLinks::putIfAbsent);
    other.getConnections().forEach(getConnections()::putIfAbsent);
    validateConnections();
    restoredTrackData = true;
    com.damoc.morerailangle.schematic.TrackSchematicData.restorePrintedLinks(this);
    notifyUpdate();
    if (level != null) level.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
  }

  @Override
  public void removeConnection(BlockPos target) {
    BezierConnection removed = getConnections().remove(target);
    if (removed == null) {
      return;
    }
    manageFakeTracksAlong(removed, true);
    notifyUpdate();
    if (getConnections().isEmpty() && level != null && !level.isClientSide) {
      level.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
    }
  }
}
