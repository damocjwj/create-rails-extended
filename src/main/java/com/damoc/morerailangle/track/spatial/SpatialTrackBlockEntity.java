/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track.spatial;

import com.damoc.morerailangle.MoreRailAngle;
import com.damoc.morerailangle.registry.MRAContent;
import com.damoc.morerailangle.schematic.TrackSchematicData;
import com.damoc.morerailangle.track.CarrierTrackNode;
import com.damoc.morerailangle.track.RationalAxis;
import com.damoc.morerailangle.track.RationalPreviewCache;
import com.damoc.morerailangle.track.TrackBody;
import com.damoc.morerailangle.track.TrackLane;
import com.simibubi.create.content.contraptions.StructureTransform;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackShape;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.createmod.catnip.levelWrappers.SchematicLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * Stores per-lane track materials (all 20 in-plane axes), reciprocal straight links, and spatial
 * Bezier connections for a wall/ceiling track anchor.
 */
public class SpatialTrackBlockEntity extends TrackBlockEntity implements CarrierTrackNode {
  private static final String BASE_MATERIAL_KEY = "BaseMaterial";
  private static final String FACE_NORMAL_KEY = "FaceNormal";
  private ResourceLocation baseMaterial = TrackMaterial.ANDESITE.id;
  private Direction faceNormal;
  private final Map<TrackLane, TrackMaterial> lanes = new LinkedHashMap<>();
  private final Map<BlockPos, TrackMaterial> straightLinks = new LinkedHashMap<>();
  private boolean restoredTrackData;
  private boolean knownTrackMaterials = true;

  public SpatialTrackBlockEntity(BlockPos pos, BlockState state) {
    this(MRAContent.SPATIAL_TRACK_ANCHOR_BE.get(), pos, state);
  }

  public SpatialTrackBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
    super(type, pos, state);
    this.faceNormal = state.getValue(SpatialTrackBlock.NORMAL);
    initializeDefaultLanes();
  }

  public boolean hasRestoredTrackData() {
    return restoredTrackData;
  }

  public boolean hasDisplayTrackData() {
    return restoredTrackData && knownTrackMaterials;
  }

  @Override
  public Direction carrierFace() {
    BlockState state = getBlockState();
    if (state.getBlock() instanceof SpatialTrackBlock) {
      return state.getValue(SpatialTrackBlock.NORMAL);
    }
    return faceNormal != null ? faceNormal : Direction.DOWN;
  }

  @Override
  public Map<TrackLane, TrackMaterial> lanes() {
    return Collections.unmodifiableMap(lanes);
  }

  @Override
  public Map<BlockPos, TrackMaterial> straightLinks() {
    return Collections.unmodifiableMap(straightLinks);
  }

  @Override
  public boolean hasAxis(RationalAxis axis) {
    return axis != null && lanes.containsKey(TrackLane.of(axis));
  }

  public boolean hasRationalLane() {
    for (TrackLane lane : lanes.keySet()) {
      if (lane.rational() != null) {
        return true;
      }
    }
    return false;
  }

  public boolean usesCenteredGraph() {
    return hasRationalLane() || lanes.size() > 2;
  }

  public TrackMaterial material(TrackLane lane) {
    return lanes.getOrDefault(lane, getBaseMaterial());
  }

  public TrackMaterial material(TrackShape shape) {
    TrackLane lane = TrackLane.from(shape.getAxes().getFirst());
    return lane != null ? material(lane) : getBaseMaterial();
  }

  public TrackMaterial getBaseMaterial() {
    if (!lanes.isEmpty()) {
      return lanes.values().iterator().next();
    }
    TrackMaterial mat = TrackMaterial.ALL.get(baseMaterial);
    if (mat == null) {
      MoreRailAngle.LOGGER.warn(
          "Missing spatial track material {} at {}; using Create's default",
          baseMaterial,
          worldPosition);
      return TrackMaterial.ANDESITE;
    }
    return mat;
  }

  public void setBaseMaterial(TrackMaterial material) {
    baseMaterial = material.id;
    lanes.clear();
    for (TrackLane lane : SpatialTrackBlock.stateLanes(getBlockState())) {
      lanes.put(lane, material);
    }
    restoredTrackData = true;
    knownTrackMaterials = true;
    setChanged();
    notifyUpdate();
  }

  private void removeLegacyGraphBeforeMutation(boolean willBeCentered) {
    if (level != null
        && !level.isClientSide
        && !(level instanceof SchematicLevel)
        && !usesCenteredGraph()
        && willBeCentered) {
      com.simibubi.create.content.trains.track.TrackPropagator.onRailRemoved(
          level, worldPosition, getBlockState());
    }
  }

  public boolean addLane(TrackLane lane, TrackMaterial material) {
    if (lane == null || lanes.containsKey(lane)) {
      return false;
    }
    boolean willBeCentered = usesCenteredGraph() || lane.rational() != null || lanes.size() + 1 > 2;
    removeLegacyGraphBeforeMutation(willBeCentered);
    lanes.put(lane, material);
    if (lanes.size() == 1) {
      baseMaterial = material.id;
    }
    restoredTrackData = true;
    knownTrackMaterials = true;
    syncBlockStateShape();
    setChanged();
    notifyUpdate();
    if (level != null) {
      level.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
    }
    return true;
  }

  public void replaceLanes(Map<TrackLane, TrackMaterial> saved) {
    boolean changed = !lanes.equals(saved);
    if (changed && level != null && !level.isClientSide && !(level instanceof SchematicLevel)) {
      com.simibubi.create.content.trains.track.TrackPropagator.onRailRemoved(
          level, worldPosition, getBlockState());
    }
    lanes.clear();
    lanes.putAll(saved);
    if (!lanes.isEmpty()) {
      baseMaterial = lanes.values().iterator().next().id;
    }
    initializeDefaultLanes();
    restoredTrackData = true;
    knownTrackMaterials = true;
    syncBlockStateShape();
    setChanged();
    notifyUpdate();
    if (changed && level != null) {
      level.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
    }
  }

  public void setLaneMaterial(TrackShape laneShape, TrackMaterial material) {
    TrackLane lane = TrackLane.from(laneShape.getAxes().getFirst());
    if (lane == null) {
      return;
    }
    if (lanes.isEmpty()) {
      baseMaterial = material.id;
    }
    lanes.put(lane, material);
    restoredTrackData = true;
    knownTrackMaterials = true;
    syncBlockStateShape();
    setChanged();
    notifyUpdate();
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

  @Override
  public void retainSchematicLinks(Set<BlockPos> retained) {
    if (!(level instanceof SchematicLevel)) {
      throw new IllegalStateException(
          "Blueprint sanitization requires a temporary schematic level");
    }
    straightLinks.keySet().retainAll(retained);
  }

  private void syncBlockStateShape() {
    if (level == null || level.isClientSide) {
      return;
    }
    BlockState state = level.getBlockState(worldPosition);
    if (!(state.getBlock() instanceof SpatialTrackBlock)) {
      return;
    }
    BlockState updated = state;
    if (!usesCenteredGraph()) {
      TrackShape composed = SpatialPlane.composeStockShapes(lanes.keySet());
      if (composed != null) {
        updated =
            updated
                .setValue(SpatialTrackBlock.SHAPE, composed)
                .setValue(SpatialTrackBlock.RATIONAL_LANE, 0);
      }
    } else if (hasRationalLane()) {
      RationalAxis primary = null;
      for (TrackLane lane : lanes.keySet()) {
        if (lane.rational() != null) {
          primary = lane.rational();
          break;
        }
      }
      if (primary != null) {
        updated = updated.setValue(SpatialTrackBlock.RATIONAL_LANE, primary.ordinal() + 1);
      }
    }
    if (updated != state) {
      level.setBlock(worldPosition, updated, 3);
      setBlockState(updated);
    }
  }

  private void initializeDefaultLanes() {
    if (!lanes.isEmpty()) {
      return;
    }
    TrackMaterial mat = TrackMaterial.ALL.getOrDefault(baseMaterial, TrackMaterial.ANDESITE);
    for (TrackLane lane : SpatialTrackBlock.stateLanes(getBlockState())) {
      lanes.put(lane, mat);
    }
  }

  @Override
  public void initialize() {
    super.initialize();
    faceNormal = carrierFace();
    if (restoredTrackData) {
      TrackSchematicData.restorePrintedLinks(this);
    }
  }

  @Override
  @OnlyIn(Dist.CLIENT)
  public AABB getRenderBoundingBox() {
    AABB result = super.getRenderBoundingBox().inflate(0.5);
    Direction normal = carrierFace();
    Vec3 center = SpatialPlane.faceCenter(worldPosition, normal);
    for (TrackLane lane : lanes.keySet()) {
      if (lane.rational() == null) {
        continue;
      }
      Vec3 along = SpatialPlane.toWorldVector(normal, lane.vector().normalize());
      Vec3 up = Vec3.atLowerCornerOf(normal.getNormal());
      Vec3 across = up.cross(along);
      for (var range : TrackBody.spatialRanges(level, worldPosition, normal, lane)) {
        var span = range.span();
        var style = range.style();
        double half = span.length() / 2.0;
        Vec3 c = center.add(along.scale(span.offset())).add(up.scale(style.height() * 0.5));
        double rx =
            Math.abs(along.x) * half
                + Math.abs(across.x) * style.halfWidth()
                + Math.abs(up.x) * style.height() * 0.5;
        double ry =
            Math.abs(along.y) * half
                + Math.abs(across.y) * style.halfWidth()
                + Math.abs(up.y) * style.height() * 0.5;
        double rz =
            Math.abs(along.z) * half
                + Math.abs(across.z) * style.halfWidth()
                + Math.abs(up.z) * style.height() * 0.5;
        result =
            result.minmax(new AABB(c.x - rx, c.y - ry, c.z - rz, c.x + rx, c.y + ry, c.z + rz));
      }
    }
    for (BezierConnection bc : getConnections().values()) {
      result = result.minmax(bc.getBounds().inflate(1.0));
    }
    return result;
  }

  @Override
  protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
    super.write(tag, registries, clientPacket);
    writeTrackData(tag);
  }

  @Override
  public void writeSafe(CompoundTag tag, HolderLookup.Provider registries) {
    super.writeSafe(tag, registries);
    tag.putString(
        "id",
        net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE
            .getKey(getType())
            .toString());
    writeTrackData(tag);
  }

  private void writeTrackData(CompoundTag tag) {
    tag.putString(BASE_MATERIAL_KEY, baseMaterial.toString());
    tag.putString(FACE_NORMAL_KEY, carrierFace().getSerializedName());
    ListTag laneTags = new ListTag();
    lanes.forEach(
        (lane, material) -> {
          CompoundTag entry = new CompoundTag();
          entry.putInt("Axis", lane.id());
          entry.putString("Material", material.id.toString());
          laneTags.add(entry);
        });
    tag.put("Lanes", laneTags);
    ListTag linkTags = new ListTag();
    straightLinks.forEach(
        (pos, material) -> {
          CompoundTag link = new CompoundTag();
          link.putLong("Offset", pos.subtract(worldPosition).asLong());
          link.putString("Material", material.id.toString());
          linkTags.add(link);
        });
    tag.put("StraightLinks", linkTags);
  }

  @Override
  protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
    super.read(tag, registries, clientPacket);
    Direction parsedFace = null;
    if (tag.contains(FACE_NORMAL_KEY, 8)) {
      parsedFace = Direction.byName(tag.getString(FACE_NORMAL_KEY));
    }
    faceNormal = parsedFace != null ? parsedFace : carrierFace();

    boolean hasNewLanes = tag.contains("Lanes", 9);
    boolean hasLegacyLanes = tag.contains("SpatialLanes", 9);
    restoredTrackData = hasNewLanes || hasLegacyLanes || tag.contains(BASE_MATERIAL_KEY, 8);
    knownTrackMaterials = restoredTrackData;
    lanes.clear();
    if (tag.contains(BASE_MATERIAL_KEY, 8)) {
      ResourceLocation parsed = ResourceLocation.tryParse(tag.getString(BASE_MATERIAL_KEY));
      baseMaterial = parsed == null ? TrackMaterial.ANDESITE.id : parsed;
      knownTrackMaterials &= parsed != null && TrackMaterial.ALL.containsKey(parsed);
    }
    if (hasNewLanes) {
      ListTag laneTags = tag.getList("Lanes", 10);
      for (int i = 0; i < laneTags.size(); i++) {
        CompoundTag entry = laneTags.getCompound(i);
        ResourceLocation matId = ResourceLocation.tryParse(entry.getString("Material"));
        knownTrackMaterials &= matId != null && TrackMaterial.ALL.containsKey(matId);
        TrackLane lane = TrackLane.byId(entry.getInt("Axis"));
        if (lane != null) {
          lanes.put(lane, TrackMaterial.deserialize(entry.getString("Material")));
        }
      }
    } else if (hasLegacyLanes) {
      ListTag laneTags = tag.getList("SpatialLanes", 10);
      for (int i = 0; i < laneTags.size(); i++) {
        CompoundTag entry = laneTags.getCompound(i);
        String shapeName = entry.getString("Shape");
        ResourceLocation matId = ResourceLocation.tryParse(entry.getString("Material"));
        knownTrackMaterials &= matId != null && TrackMaterial.ALL.containsKey(matId);
        for (TrackShape candidate : SpatialPlane.IN_PLANE_SHAPES) {
          if (candidate.getSerializedName().equals(shapeName)) {
            TrackLane lane = TrackLane.from(candidate.getAxes().getFirst());
            if (lane != null) {
              lanes.put(lane, TrackMaterial.deserialize(entry.getString("Material")));
            }
            break;
          }
        }
      }
    }
    initializeDefaultLanes();
    straightLinks.clear();
    ListTag linkTags = tag.getList("StraightLinks", 10);
    for (int i = 0; i < linkTags.size(); i++) {
      CompoundTag link = linkTags.getCompound(i);
      BlockPos peer = worldPosition.offset(BlockPos.of(link.getLong("Offset")));
      Vec3 localDelta =
          SpatialPlane.toLocalVector(
              faceNormal, Vec3.atLowerCornerOf(peer.subtract(worldPosition)));
      RationalAxis axis = RationalAxis.fromDirection(localDelta);
      if (axis == null || !hasAxis(axis)) {
        continue;
      }
      Integer k = SpatialPlane.primitiveCount(worldPosition, peer, faceNormal, axis);
      if (k != null && Math.abs(k) == 1) {
        straightLinks.put(peer, TrackMaterial.deserialize(link.getString("Material")));
      }
    }
    if (clientPacket) {
      RationalPreviewCache.worldRevision++;
    }
    if (level != null && level.getBlockEntity(worldPosition) == this) {
      BlockState state = level.getBlockState(worldPosition);
      if (state.getBlock() instanceof SpatialTrackBlock
          && !state.getValue(SpatialTrackBlock.HAS_BE)) {
        level.setBlock(worldPosition, state.setValue(SpatialTrackBlock.HAS_BE, true), 2);
      }
    }
  }

  @Override
  public void transform(BlockEntity be, StructureTransform transform) {
    if (transform.rotationAxis == null || transform.rotation == Rotation.NONE) {
      transform =
          new StructureTransform(
              transform.offset, Direction.Axis.Y, Rotation.NONE, transform.mirror);
    }
    Direction oldNormal = faceNormal != null ? faceNormal : carrierFace();
    super.transform(be, transform);
    Direction newNormal =
        SpatialPlane.normalFromVector(
            SpatialPlane.applyExactUncentered(
                transform, Vec3.atLowerCornerOf(oldNormal.getNormal())));
    if (newNormal == null) {
      newNormal = carrierFace();
    }
    Map<TrackLane, TrackMaterial> transformedLanes = new LinkedHashMap<>();
    for (var entry : lanes.entrySet()) {
      Vec3 worldAxis = SpatialPlane.toWorldVector(oldNormal, entry.getKey().vector());
      Vec3 nextAxis = SpatialPlane.applyExactUncentered(transform, worldAxis);
      TrackLane mapped = SpatialPlane.matchLane(newNormal, nextAxis);
      if (mapped != null) {
        transformedLanes.put(mapped, entry.getValue());
      }
    }
    if (!transformedLanes.isEmpty()) {
      lanes.clear();
      lanes.putAll(transformedLanes);
    }
    Map<BlockPos, TrackMaterial> transformedLinks = new LinkedHashMap<>();
    for (var entry : straightLinks.entrySet()) {
      Vec3 delta = Vec3.atLowerCornerOf(entry.getKey().subtract(worldPosition));
      BlockPos target =
          BlockPos.containing(
              Vec3.atCenterOf(worldPosition)
                  .add(SpatialPlane.applyExactUncentered(transform, delta)));
      transformedLinks.put(target, entry.getValue());
    }
    straightLinks.clear();
    straightLinks.putAll(transformedLinks);
    faceNormal = newNormal;
  }

  @Override
  public void accept(BlockEntity incoming) {
    if (!(incoming instanceof SpatialTrackBlockEntity other)) {
      return;
    }
    if (!TrackSchematicData.compatible(this, other)) {
      return;
    }
    boolean willBeCentered =
        usesCenteredGraph()
            || other.usesCenteredGraph()
            || java.util.stream.Stream.concat(
                        lanes.keySet().stream(), other.lanes().keySet().stream())
                    .distinct()
                    .count()
                > 2;
    removeLegacyGraphBeforeMutation(willBeCentered);
    other.lanes().forEach(lanes::putIfAbsent);
    other.straightLinks().forEach(straightLinks::putIfAbsent);
    other.getConnections().forEach(getConnections()::putIfAbsent);
    validateConnections();
    restoredTrackData = true;
    syncBlockStateShape();
    TrackSchematicData.restorePrintedLinks(this);
    notifyUpdate();
    if (level != null) {
      level.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
    }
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
