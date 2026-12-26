/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track.spatial;

import com.damoc.morerailangle.client.SpatialTrackOverlayClient;
import com.damoc.morerailangle.registry.MRAContent;
import com.damoc.morerailangle.schematic.TrackSchematicData;
import com.damoc.morerailangle.track.LaneLocation;
import com.damoc.morerailangle.track.RationalAxis;
import com.damoc.morerailangle.track.RationalTrackBlock;
import com.damoc.morerailangle.track.TrackBody;
import com.damoc.morerailangle.track.TrackLane;
import com.damoc.morerailangle.track.TrackShapeUnion;
import com.simibubi.create.api.contraption.transformable.TransformableBlock;
import com.simibubi.create.api.schematic.state.SchematicStateFilter;
import com.simibubi.create.content.contraptions.StructureTransform;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.graph.TrackNodeLocation.DiscoveredLocation;
import com.simibubi.create.content.trains.station.StationBlockEntity;
import com.simibubi.create.content.trains.track.BezierTrackPointLocation;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackPropagator;
import com.simibubi.create.content.trains.track.TrackShape;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour.RenderedTrackOverlayType;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import dev.engine_room.flywheel.lib.transform.Affine;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;
import net.createmod.catnip.data.Iterate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

/**
 * Wall- and ceiling-mounted track carrier supporting all 20 in-plane axes (4 stock + 16 rational)
 * inside each block face plane.
 */
public class SpatialTrackBlock extends TrackBlock
    implements SchematicStateFilter, TransformableBlock {
  public static final EnumProperty<Direction> NORMAL = BlockStateProperties.FACING;
  public static final IntegerProperty RATIONAL_LANE =
      IntegerProperty.create("rational_lane", 0, RationalAxis.values().length);

  private record StockShapeKey(
      Direction normal, TrackShape shape, TrackMaterial material, boolean collision) {}

  private record RationalShapeKey(
      Direction normal,
      RationalAxis axis,
      com.damoc.morerailangle.track.RationalTrackGeometry.Span span,
      TrackMaterial material,
      boolean collision) {}

  private static final Map<StockShapeKey, VoxelShape> SHAPES = new ConcurrentHashMap<>();
  private static final Map<RationalShapeKey, VoxelShape> RATIONAL_SHAPES =
      new ConcurrentHashMap<>();

  public SpatialTrackBlock() {
    super(
        BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL)
            .strength(1.25f)
            .dynamicShape()
            .noOcclusion(),
        TrackMaterial.ANDESITE);
    registerDefaultState(
        defaultBlockState()
            .setValue(NORMAL, Direction.DOWN)
            .setValue(SHAPE, TrackShape.XO)
            .setValue(RATIONAL_LANE, 0)
            .setValue(HAS_BE, true));
  }

  @Override
  protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
    super.createBlockStateDefinition(builder);
    builder.add(NORMAL, RATIONAL_LANE);
  }

  public static @Nullable RationalAxis rationalAxis(BlockState state) {
    if (!(state.getBlock() instanceof SpatialTrackBlock)) {
      return null;
    }
    int idx = state.getValue(RATIONAL_LANE);
    return idx <= 0 ? null : RationalAxis.values()[idx - 1];
  }

  public static List<TrackLane> stateLanes(BlockState state) {
    RationalAxis rational = rationalAxis(state);
    if (rational != null) {
      return List.of(TrackLane.of(rational));
    }
    List<TrackLane> out = new ArrayList<>();
    for (TrackShape shape : SpatialPlane.decomposeLanes(state.getValue(SHAPE))) {
      TrackLane lane = TrackLane.from(shape.getAxes().getFirst());
      if (lane != null) {
        out.add(lane);
      }
    }
    return out;
  }

  public static @Nullable SpatialTrackBlockEntity getAnchor(BlockGetter level, BlockPos pos) {
    return level.getBlockEntity(pos) instanceof SpatialTrackBlockEntity sbe ? sbe : null;
  }

  @Override
  public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
    return new SpatialTrackBlockEntity(pos, state);
  }

  @Override
  public BlockState filterStates(BlockEntity existing, BlockState state) {
    return state.setValue(HAS_BE, true);
  }

  @Override
  public Class<TrackBlockEntity> getBlockEntityClass() {
    return TrackBlockEntity.class;
  }

  @Override
  public BlockEntityType<? extends TrackBlockEntity> getBlockEntityType() {
    return MRAContent.SPATIAL_TRACK_ANCHOR_BE.get();
  }

  @Override
  public RenderShape getRenderShape(BlockState state) {
    return RenderShape.INVISIBLE;
  }

  @Override
  public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
    return true;
  }

  @Override
  public boolean trackEquals(BlockState state1, BlockState state2) {
    return state1.getBlock() == this
        && state2.getBlock() == this
        && state1.getValue(NORMAL) == state2.getValue(NORMAL)
        && state1.getValue(SHAPE) == state2.getValue(SHAPE)
        && state1.getValue(RATIONAL_LANE).equals(state2.getValue(RATIONAL_LANE));
  }

  @Override
  public List<Vec3> getTrackAxes(BlockGetter world, BlockPos pos, BlockState state) {
    Direction normal = state.getValue(NORMAL);
    if (world != null
        && world.getBlockState(pos) == state
        && world.getBlockEntity(pos) instanceof SpatialTrackBlockEntity sbe
        && !sbe.lanes().isEmpty()) {
      return sbe.lanes().keySet().stream()
          .map(lane -> SpatialPlane.toWorldVector(normal, lane.vector()))
          .toList();
    }
    return stateLanes(state).stream()
        .map(lane -> SpatialPlane.toWorldVector(normal, lane.vector()))
        .toList();
  }

  @Override
  public Vec3 getUpNormal(BlockGetter world, BlockPos pos, BlockState state) {
    return Vec3.atLowerCornerOf(state.getValue(NORMAL).getNormal());
  }

  @Override
  public Vec3 getCurveStart(BlockGetter world, BlockPos pos, BlockState state, Vec3 axis) {
    Direction normal = state.getValue(NORMAL);
    List<Vec3> axes = getTrackAxes(world, pos, state);
    Vec3 matched = SpatialPlane.nearestAxis(axes, axis);
    if (axis.lengthSqr() > 1e-12 && matched.dot(axis) < 0) {
      matched = matched.scale(-1.0);
    }
    TrackLane lane = SpatialPlane.matchLane(normal, matched);
    if (lane != null && lane.rational() != null) {
      return SpatialPlane.corePort(pos, normal, matched);
    }
    return SpatialPlane.faceCenter(pos, normal).add(matched.scale(0.5));
  }

  @Override
  public BlockState overlay(
      BlockGetter world, BlockPos pos, BlockState existing, BlockState placed) {
    if (world.getBlockEntity(pos) instanceof TrackBlockEntity be && be.isTilted()) {
      return existing;
    }
    if (placed.getBlock() == this
        && existing.getValue(NORMAL) == placed.getValue(NORMAL)
        && rationalAxis(existing) == null
        && rationalAxis(placed) == null) {
      return super.overlay(world, pos, existing, placed)
          .setValue(NORMAL, existing.getValue(NORMAL))
          .setValue(RATIONAL_LANE, 0)
          .setValue(HAS_BE, true);
    }
    return existing;
  }

  @Override
  public Collection<DiscoveredLocation> getConnected(
      BlockGetter worldIn,
      BlockPos pos,
      BlockState state,
      boolean linear,
      @Nullable TrackNodeLocation connectedTo) {
    Collection<DiscoveredLocation> result = new ArrayList<>();
    BlockGetter world =
        connectedTo != null && worldIn instanceof ServerLevel server
            ? server.getServer().getLevel(connectedTo.dimension)
            : worldIn;
    if (world == null) {
      return result;
    }

    Direction normal = state.getValue(NORMAL);
    Vec3 center = SpatialPlane.faceCenter(pos, normal);
    Vec3 up = Vec3.atLowerCornerOf(normal.getNormal());
    int centerYOff = SpatialPlane.yOffsetPixels(center);
    var dimension = world instanceof Level level ? level.dimension() : Level.OVERWORLD;
    var be = world.getBlockEntity(pos) instanceof SpatialTrackBlockEntity sbe ? sbe : null;

    if (be != null && SpatialTrackSmoothing.isCenterSmoothed(be)) {
      return SpatialTrackSmoothing.getSmoothedConnected(
          be, center, up, dimension, linear, connectedTo);
    }

    if (be != null && be.usesCenteredGraph()) {
      var lanes = be.lanes();
      if (connectedTo == null) {
        lanes.forEach(
            (lane, material) -> {
              Vec3 worldVec = SpatialPlane.toWorldVector(normal, lane.vector());
              result.add(
                  LaneLocation.tag(new DiscoveredLocation(dimension, center), lane)
                      .forceNode()
                      .withNormal(up)
                      .withYOffset(centerYOff)
                      .withDirection(worldVec)
                      .materials(material, material));
            });
        lanes.forEach(
            (lane, material) -> {
              if (lane.rational() == null) {
                Vec3 worldVec = SpatialPlane.toWorldVector(normal, lane.vector());
                for (int sign : new int[] {-1, 1}) {
                  Vec3 portPos = SpatialPlane.snapNearGrid(center.add(worldVec.scale(sign * 0.5)));
                  result.add(
                      new DiscoveredLocation(dimension, portPos)
                          .withNormal(up)
                          .withYOffset(SpatialPlane.yOffsetPixels(portPos))
                          .withDirection(worldVec)
                          .materials(material, material));
                }
              }
            });
        if (!linear) {
          addBezierConnections(be, connectedTo, dimension, result);
        }
        return result;
      }

      lanes.forEach(
          (lane, material) -> {
            Vec3 worldVec = SpatialPlane.toWorldVector(normal, lane.vector());
            DiscoveredLocation own =
                LaneLocation.tag(new DiscoveredLocation(dimension, center), lane)
                    .forceNode()
                    .withNormal(up)
                    .withYOffset(centerYOff)
                    .withDirection(worldVec)
                    .materials(material, material);
            if (lane.rational() == null) {
              for (int sign : new int[] {-1, 1}) {
                Vec3 portPos = SpatialPlane.snapNearGrid(center.add(worldVec.scale(sign * 0.5)));
                DiscoveredLocation port =
                    new DiscoveredLocation(dimension, portPos)
                        .withNormal(up)
                        .withYOffset(SpatialPlane.yOffsetPixels(portPos))
                        .withDirection(worldVec)
                        .materials(material, material);
                if (connectedTo.equals(own)) {
                  result.add(port);
                } else if (connectedTo.equals(port)) {
                  result.add(own);
                }
              }
            } else if (connectedTo.equals(own)) {
              be.straightLinks()
                  .forEach(
                      (peer, linkMaterial) -> {
                        if (!(world.getBlockEntity(peer) instanceof SpatialTrackBlockEntity other)
                            || other.getBlockState().getValue(NORMAL) != normal
                            || !other.hasAxis(lane.rational())
                            || !other.straightLinks().containsKey(pos)) {
                          return;
                        }
                        Vec3 peerDelta = Vec3.atLowerCornerOf(peer.subtract(pos));
                        if (!lane.equals(SpatialPlane.matchLane(normal, peerDelta))) {
                          return;
                        }
                        Vec3 peerCenter = SpatialPlane.faceCenter(peer, normal);
                        result.add(
                            LaneLocation.tag(new DiscoveredLocation(dimension, peerCenter), lane)
                                .forceNode()
                                .withNormal(up)
                                .withYOffset(SpatialPlane.yOffsetPixels(peerCenter))
                                .withDirection(worldVec)
                                .materials(linkMaterial, linkMaterial));
                      });
            }
          });
      addBezierConnections(be, connectedTo, dimension, result);
      return result;
    }

    TrackShape shape = state.getValue(SHAPE);
    List<TrackShape> lanes = SpatialPlane.decomposeLanes(shape);

    if (lanes.size() > 1) {
      for (TrackShape laneShape : lanes) {
        Vec3 axis = SpatialPlane.toWorldVector(normal, laneShape.getAxes().getFirst());
        TrackMaterial mat = be != null ? be.material(laneShape) : TrackMaterial.ANDESITE;
        for (boolean positive : Iterate.trueAndFalse) {
          ITrackBlock.addToListIfConnected(
              connectedTo,
              result,
              (d, first) -> center.add(axis.scale(first ? (positive ? d : -d) : 0.0)),
              b -> up,
              b -> dimension,
              SpatialPlane::yOffsetPixels,
              axis,
              null,
              (b, v) -> mat);
        }
      }
    } else if (!lanes.isEmpty()) {
      TrackShape laneShape = lanes.getFirst();
      Vec3 axis = SpatialPlane.toWorldVector(normal, laneShape.getAxes().getFirst());
      TrackMaterial mat = be != null ? be.material(laneShape) : TrackMaterial.ANDESITE;
      ITrackBlock.addToListIfConnected(
          connectedTo,
          result,
          (d, first) -> center.add(axis.scale(first ? d : -d)),
          b -> up,
          b -> dimension,
          SpatialPlane::yOffsetPixels,
          axis,
          null,
          (b, v) -> mat);
    }

    if (!linear && be != null) {
      addBezierConnections(be, connectedTo, dimension, result);
    }
    return result;
  }

  private static void addBezierConnections(
      SpatialTrackBlockEntity be,
      @Nullable TrackNodeLocation connectedTo,
      net.minecraft.resources.ResourceKey<Level> dimension,
      Collection<DiscoveredLocation> result) {
    be.getConnections()
        .values()
        .forEach(
            bc ->
                ITrackBlock.addToListIfConnected(
                    connectedTo,
                    result,
                    (d, first) ->
                        d == 1
                            ? Vec3.atLowerCornerOf(bc.bePositions.get(first))
                            : bc.starts.get(first),
                    bc.normals::get,
                    b -> dimension,
                    bc::yOffsetAt,
                    null,
                    bc,
                    (b, v) -> bc.getMaterial()));
  }

  @Override
  @OnlyIn(Dist.CLIENT)
  public <Self extends Affine<Self>> PartialModel prepareTrackOverlay(
      Affine<Self> affine,
      BlockGetter world,
      BlockPos pos,
      BlockState state,
      @Nullable BezierTrackPointLocation point,
      Direction.AxisDirection direction,
      RenderedTrackOverlayType type) {
    if (point != null) {
      return SpatialTrackOverlayClient.prepareBezierOverlay(
          affine, world, pos, direction, point, type);
    }
    Direction normal = state.getValue(NORMAL);
    affine
        .translate(0.5f, 0.5f, 0.5f)
        .rotate(SpatialPlane.rotation(normal))
        .translate(-0.5f, -0.5f, -0.5f);
    SpatialTrackBlockEntity sbe = getAnchor(world, pos);
    TrackLane targetLane = null;
    if (sbe != null && !sbe.lanes().isEmpty()) {
      targetLane = sbe.lanes().keySet().iterator().next();
    } else {
      List<TrackLane> lanes = stateLanes(state);
      if (!lanes.isEmpty()) {
        targetLane = lanes.getFirst();
      }
    }
    RationalAxis rational = rationalAxis(state);
    if (rational == null && targetLane != null && sbe != null && sbe.lanes().size() == 1) {
      rational = targetLane.rational();
    }
    TrackMaterial mat =
        sbe != null
            ? (targetLane != null ? sbe.material(targetLane) : sbe.getBaseMaterial())
            : TrackMaterial.ANDESITE;
    TrackBlock matBlock = mat.getBlock();
    if (rational != null) {
      affine.rotateCentered((float) Math.atan2(rational.dx(), rational.dz()), Direction.UP);
      return matBlock.prepareTrackOverlay(
          affine,
          EmptyBlockGetter.INSTANCE,
          BlockPos.ZERO,
          matBlock.defaultBlockState().setValue(SHAPE, TrackShape.ZO),
          null,
          direction,
          type);
    }
    TrackShape stockShape =
        targetLane != null && targetLane.rational() == null
            ? targetLane.stockShape()
            : state.getValue(SHAPE);
    return matBlock.prepareTrackOverlay(
        affine,
        EmptyBlockGetter.INSTANCE,
        BlockPos.ZERO,
        matBlock.defaultBlockState().setValue(SHAPE, stockShape),
        null,
        direction,
        type);
  }

  @Override
  public BlockState transform(BlockState state, StructureTransform transform) {
    if (transform.rotationAxis == null || transform.rotation == Rotation.NONE) {
      return transform.mirror == null ? state : state.mirror(transform.mirror);
    }
    Direction oldNormal = state.getValue(NORMAL);
    Direction newNormal =
        SpatialPlane.normalFromVector(
            SpatialPlane.applyExactUncentered(
                transform, Vec3.atLowerCornerOf(oldNormal.getNormal())));
    if (newNormal == null) {
      newNormal = oldNormal;
    }
    return transformState(
        state, oldNormal, newNormal, v -> SpatialPlane.applyExactUncentered(transform, v));
  }

  @Override
  public BlockState rotate(BlockState state, Rotation rotation) {
    Direction oldNormal = state.getValue(NORMAL);
    Direction newNormal = rotation.rotate(oldNormal);
    return transformState(state, oldNormal, newNormal, v -> rotateVector(v, rotation));
  }

  @Override
  public BlockState mirror(BlockState state, Mirror mirror) {
    Direction oldNormal = state.getValue(NORMAL);
    Direction newNormal = mirror.mirror(oldNormal);
    return transformState(state, oldNormal, newNormal, v -> mirrorVector(v, mirror));
  }

  private static BlockState transformState(
      BlockState state,
      Direction oldNormal,
      Direction newNormal,
      UnaryOperator<Vec3> vectorTransform) {
    List<TrackLane> oldLanes = stateLanes(state);
    List<TrackLane> mappedLanes = new ArrayList<>(oldLanes.size());
    for (TrackLane lane : oldLanes) {
      Vec3 oldWorld = SpatialPlane.toWorldVector(oldNormal, lane.vector());
      TrackLane mapped = SpatialPlane.matchLane(newNormal, vectorTransform.apply(oldWorld));
      if (mapped != null) {
        mappedLanes.add(mapped);
      }
    }
    BlockState updated = state.setValue(NORMAL, newNormal);
    if (mappedLanes.size() == 1 && mappedLanes.getFirst().rational() != null) {
      return updated
          .setValue(SHAPE, TrackShape.XO)
          .setValue(RATIONAL_LANE, mappedLanes.getFirst().rational().ordinal() + 1);
    }
    TrackShape composed = SpatialPlane.composeStockShapes(mappedLanes);
    if (composed != null) {
      return updated.setValue(SHAPE, composed).setValue(RATIONAL_LANE, 0);
    }
    return updated;
  }

  @Override
  public VoxelShape getShape(
      BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
    return rotatedShape(level, pos, state, context, false);
  }

  @Override
  public VoxelShape getInteractionShape(BlockState state, BlockGetter level, BlockPos pos) {
    return rotatedShape(level, pos, state, CollisionContext.empty(), false);
  }

  @Override
  public VoxelShape getVisualShape(
      BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
    return rotatedShape(level, pos, state, context, false);
  }

  @Override
  public VoxelShape getCollisionShape(
      BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
    return rotatedShape(level, pos, state, context, true);
  }

  public static VoxelShape placementCollisionShape(
      BlockGetter level,
      BlockPos pos,
      BlockState state,
      TrackMaterial material,
      CollisionContext context) {
    Direction normal = state.getValue(NORMAL);
    RationalAxis rational = rationalAxis(state);
    if (rational != null) {
      var coreRange =
          new TrackBody.Range(
              -com.damoc.morerailangle.track.RationalTrackGeometry.CORE_HALF_LENGTH,
              com.damoc.morerailangle.track.RationalTrackGeometry.CORE_HALF_LENGTH,
              material);
      return RATIONAL_SHAPES.computeIfAbsent(
          new RationalShapeKey(normal, rational, coreRange.span(), material, true),
          key ->
              SpatialPlane.rotateShape(
                  RationalTrackBlock.groundRangeShape(
                      level, pos, key.axis(), coreRange, context, true),
                  key.normal()));
    }
    return placementCollisionShape(level, pos, normal, state.getValue(SHAPE), material, context);
  }

  public static VoxelShape placementCollisionShape(
      BlockGetter level,
      BlockPos pos,
      Direction normal,
      TrackShape shape,
      TrackMaterial material,
      CollisionContext context) {
    return SHAPES.computeIfAbsent(
        new StockShapeKey(normal, shape, material, true),
        key -> {
          BlockState stock =
              key.material().getBlock().defaultBlockState().setValue(SHAPE, key.shape());
          return SpatialPlane.rotateShape(
              stock.getCollisionShape(
                  EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty()),
              key.normal());
        });
  }

  private static VoxelShape rotatedShape(
      BlockGetter level,
      BlockPos pos,
      BlockState state,
      CollisionContext context,
      boolean collision) {
    Direction normal = state.getValue(NORMAL);
    SpatialTrackBlockEntity sbe =
        level != null && level.getBlockEntity(pos) instanceof SpatialTrackBlockEntity found
            ? found
            : null;
    List<TrackLane> lanes =
        sbe != null && !sbe.lanes().isEmpty()
            ? new ArrayList<>(sbe.lanes().keySet())
            : stateLanes(state);
    List<VoxelShape> parts = new ArrayList<>();
    for (TrackLane lane : lanes) {
      if (lane.rational() == null) {
        TrackMaterial mat = sbe != null ? sbe.material(lane) : TrackMaterial.ANDESITE;
        TrackShape stockShape = lane.stockShape();
        VoxelShape part =
            SHAPES.computeIfAbsent(
                new StockShapeKey(normal, stockShape, mat, collision),
                key -> {
                  BlockState stock =
                      key.material().getBlock().defaultBlockState().setValue(SHAPE, key.shape());
                  VoxelShape base =
                      key.collision()
                          ? stock.getCollisionShape(
                              EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty())
                          : stock.getShape(
                              EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
                  return SpatialPlane.rotateShape(base, key.normal());
                });
        if (!part.isEmpty()) {
          parts.add(part);
        }
        continue;
      }
      var ranges =
          collision
              ? TrackBody.spatialRanges(level, pos, normal, lane)
              : TrackBody.spatialOutlineRanges(level, pos, normal, lane);
      for (var range : ranges) {
        VoxelShape part =
            RATIONAL_SHAPES.computeIfAbsent(
                new RationalShapeKey(
                    normal, lane.rational(), range.span(), range.material(), collision),
                key ->
                    SpatialPlane.rotateShape(
                        RationalTrackBlock.groundRangeShape(
                            level, pos, key.axis(), range, context, key.collision()),
                        key.normal()));
        if (!part.isEmpty()) {
          parts.add(part);
        }
      }
    }
    return TrackShapeUnion.of(parts);
  }

  @Override
  public SoundType getSoundType(
      BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
    if (level.getBlockEntity(pos) instanceof SpatialTrackBlockEntity sbe) {
      return sbe.getBaseMaterial().getBlock().defaultBlockState().getSoundType(level, pos, entity);
    }
    return SoundType.METAL;
  }

  @Override
  protected ItemInteractionResult useItemOn(
      ItemStack stack,
      BlockState state,
      Level level,
      BlockPos pos,
      Player player,
      InteractionHand hand,
      BlockHitResult hit) {
    if (level.isClientSide) {
      return ItemInteractionResult.SUCCESS;
    }
    for (var entry : StationBlockEntity.assemblyAreas.get(level).entrySet()) {
      if (!entry.getValue().isInside(pos)) {
        continue;
      }
      if (level.getBlockEntity(entry.getKey()) instanceof StationBlockEntity station
          && station.trackClicked(player, hand, this, state, pos)) {
        return ItemInteractionResult.SUCCESS;
      }
    }
    return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
  }

  @Override
  public BlockState getBogeyAnchor(BlockGetter world, BlockPos pos, BlockState state) {
    SpatialTrackBlockEntity sbe = getAnchor(world, pos);
    if (sbe != null
        && !sbe.lanes().isEmpty()
        && sbe.lanes().values().stream().distinct().count() == 1) {
      TrackMaterial mat = sbe.getBaseMaterial();
      TrackLane firstLane = sbe.lanes().keySet().iterator().next();
      TrackShape anchorShape =
          sbe.lanes().size() == 1 && firstLane.rational() == null
              ? firstLane.stockShape()
              : (Math.abs(firstLane.dx()) >= Math.abs(firstLane.dz())
                  ? TrackShape.XO
                  : TrackShape.ZO);
      return mat.getBlock()
          .getBogeyAnchor(
              world, pos, mat.getBlock().defaultBlockState().setValue(SHAPE, anchorShape));
    }
    return super.getBogeyAnchor(world, pos, state);
  }

  @Override
  public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
    TrackPropagator.onRailAdded(level, pos, state);
  }

  @Override
  public void setPlacedBy(
      Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
    if (level.getBlockEntity(pos) instanceof SpatialTrackBlockEntity sbe
        && !sbe.hasRestoredTrackData()) {
      sbe.setBaseMaterial(TrackMaterial.fromItem(stack.getItem()));
    }
    super.setPlacedBy(level, pos, state, placer, stack);
    if (level.getBlockEntity(pos) instanceof SpatialTrackBlockEntity sbe
        && sbe.hasRestoredTrackData()) {
      TrackSchematicData.restorePrintedLinks(sbe);
    }
  }

  @Override
  public ItemStack getCloneItemStack(
      BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
    if (level.getBlockEntity(pos) instanceof SpatialTrackBlockEntity sbe) {
      return sbe.getBaseMaterial().asStack().copyWithCount(1);
    }
    return TrackMaterial.ANDESITE.asStack().copyWithCount(1);
  }

  @Override
  protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
    BlockEntity blockEntity = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
    if (blockEntity instanceof SpatialTrackBlockEntity sbe) {
      return sbe.lanes().values().stream().map(m -> m.asStack().copyWithCount(1)).toList();
    }
    return List.of(TrackMaterial.ANDESITE.asStack().copyWithCount(1));
  }

  @Override
  public ItemRequirement getRequiredItems(BlockState state, BlockEntity blockEntity) {
    return blockEntity instanceof SpatialTrackBlockEntity sbe
        ? TrackSchematicData.requirement(sbe, null)
        : ItemRequirement.INVALID;
  }

  @Override
  public void onRemove(
      BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
    if (next.is(this)) {
      return;
    }
    if (state.getBlock() != next.getBlock()
        && !level.isClientSide
        && level.getBlockEntity(pos) instanceof SpatialTrackBlockEntity sbe) {
      SpatialStraightLinks.removeAll(level, sbe);
    }
    super.onRemove(state, level, pos, next, moving);
  }

  @Override
  public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
    var level = context.getLevel();
    var player = context.getPlayer();
    var pos = context.getClickedPos();
    var refunds = new ArrayList<ItemStack>();
    if (!level.isClientSide
        && player != null
        && !player.isCreative()
        && level.getBlockEntity(pos) instanceof SpatialTrackBlockEntity sbe) {
      Direction face = sbe.carrierFace();
      sbe.straightLinks()
          .forEach(
              (peer, material) -> {
                Vec3 localDelta =
                    SpatialPlane.toLocalVector(face, Vec3.atLowerCornerOf(peer.subtract(pos)));
                RationalAxis axis = RationalAxis.fromDirection(localDelta);
                if (axis != null) {
                  refunds.add(material.asStack().copyWithCount(axis.cost() - 1));
                }
              });
    }
    var result = super.onSneakWrenched(state, context);
    if (result.consumesAction() && level.getBlockState(pos).getBlock() != this && player != null) {
      refunds.forEach(stack -> ItemHandlerHelper.giveItemToPlayer(player, stack));
    }
    return result;
  }

  private static Vec3 rotateVector(Vec3 v, Rotation rotation) {
    return switch (rotation) {
      case CLOCKWISE_90 -> new Vec3(-v.z, v.y, v.x);
      case CLOCKWISE_180 -> new Vec3(-v.x, v.y, -v.z);
      case COUNTERCLOCKWISE_90 -> new Vec3(v.z, v.y, -v.x);
      default -> v;
    };
  }

  private static Vec3 mirrorVector(Vec3 v, Mirror mirror) {
    return switch (mirror) {
      case LEFT_RIGHT -> new Vec3(v.x, v.y, -v.z);
      case FRONT_BACK -> new Vec3(-v.x, v.y, v.z);
      default -> v;
    };
  }
}
