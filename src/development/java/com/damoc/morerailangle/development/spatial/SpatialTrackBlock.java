/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.spatial;

import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.graph.TrackNodeLocation.DiscoveredLocation;
import com.simibubi.create.content.trains.track.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

public final class SpatialTrackBlock extends TrackBlock {
  public static final EnumProperty<Direction> NORMAL =
      EnumProperty.create("normal", Direction.class);
  public static final EnumProperty<Direction> TANGENT =
      EnumProperty.create("tangent", Direction.class);

  public SpatialTrackBlock() {
    super(Properties.of().strength(.8f).noOcclusion().dynamicShape(), TrackMaterial.ANDESITE);
    registerDefaultState(
        defaultBlockState()
            .setValue(HAS_BE, true)
            .setValue(NORMAL, Direction.UP)
            .setValue(TANGENT, Direction.EAST));
  }

  @Override
  protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
    super.createBlockStateDefinition(builder);
    builder.add(NORMAL, TANGENT);
  }

  @Override
  public BlockEntityType<? extends TrackBlockEntity> getBlockEntityType() {
    return SpatialTrackContent.ENTITY.get();
  }

  @Override
  public SpatialTrackEntity newBlockEntity(BlockPos pos, BlockState state) {
    return new SpatialTrackEntity(pos, state);
  }

  public static Vec3 center(BlockGetter world, BlockPos pos) {
    return world.getBlockEntity(pos) instanceof SpatialTrackEntity be
        ? be.center()
        : Vec3.atBottomCenterOf(pos);
  }

  public static Vec3 tangent(BlockState state) {
    return Vec3.atLowerCornerOf(state.getValue(TANGENT).getNormal());
  }

  public static Vec3 normal(BlockState state) {
    return Vec3.atLowerCornerOf(state.getValue(NORMAL).getNormal());
  }

  @Override
  public List<Vec3> getTrackAxes(BlockGetter world, BlockPos pos, BlockState state) {
    return List.of(tangent(state));
  }

  @Override
  public Vec3 getUpNormal(BlockGetter world, BlockPos pos, BlockState state) {
    return normal(state);
  }

  @Override
  public Vec3 getCurveStart(BlockGetter world, BlockPos pos, BlockState state, Vec3 axis) {
    return center(world, pos).add(axis.normalize().scale(.5));
  }

  @Override
  public boolean canSurvive(BlockState state, LevelReader world, BlockPos pos) {
    return true;
  }

  @Override
  public RenderShape getRenderShape(BlockState state) {
    return RenderShape.ENTITYBLOCK_ANIMATED;
  }

  @Override
  public VoxelShape getShape(
      BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
    var frame =
        SpatialFrame.of(
            center(world, pos).subtract(Vec3.atLowerCornerOf(pos)), tangent(state), normal(state));
    return Shapes.create(frame.bounds(new AABB(-.5, 0, -1.375, .5, .25, 1.375)));
  }

  @Override
  public VoxelShape getCollisionShape(
      BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
    return getShape(state, world, pos, context);
  }

  @Override
  public Collection<DiscoveredLocation> getConnected(
      BlockGetter world, BlockPos pos, BlockState state, boolean linear, TrackNodeLocation from) {
    var result = new ArrayList<DiscoveredLocation>();
    var dimension = world instanceof Level l ? l.dimension() : Level.OVERWORLD;
    var axis = tangent(state);
    ITrackBlock.addToListIfConnected(
        from,
        result,
        (d, b) -> center(world, pos).add(axis.scale(b ? d : -d)),
        b -> normal(state),
        b -> dimension,
        v -> 0,
        axis,
        null,
        (b, v) -> TrackMaterial.ANDESITE);
    if (!linear && world.getBlockEntity(pos) instanceof SpatialTrackEntity be)
      be.getConnections()
          .values()
          .forEach(
              bc ->
                  ITrackBlock.addToListIfConnected(
                      from,
                      result,
                      (d, b) ->
                          d == 1 ? Vec3.atLowerCornerOf(bc.bePositions.get(b)) : bc.starts.get(b),
                      bc.normals::get,
                      b -> dimension,
                      bc::yOffsetAt,
                      null,
                      bc,
                      (b, v) -> bc.getMaterial()));
    return result;
  }
}
