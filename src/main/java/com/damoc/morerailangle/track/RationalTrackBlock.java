/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import com.damoc.morerailangle.registry.MRAContent;
import com.simibubi.create.content.trains.graph.TrackNodeLocation.DiscoveredLocation;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackPropagator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class RationalTrackBlock extends TrackBlock
    implements com.simibubi.create.api.schematic.state.SchematicStateFilter {
  public static final EnumProperty<RationalAxis> AXIS =
      EnumProperty.create("rational_axis", RationalAxis.class);

  private record ShapeKey(
      RationalAxis axis,
      RationalTrackGeometry.Span span,
      double halfWidth,
      double bottom,
      double top) {}

  private static final Map<ShapeKey, VoxelShape> INTERACTION_SHAPES =
      new java.util.concurrent.ConcurrentHashMap<>();

  public RationalTrackBlock() {
    super(
        BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL)
            .strength(1.25f)
            .dynamicShape()
            .noOcclusion(),
        TrackMaterial.ANDESITE);
    registerDefaultState(
        defaultBlockState().setValue(AXIS, RationalAxis.X2_Z1).setValue(HAS_BE, true));
  }

  @Override
  protected void createBlockStateDefinition(
      StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
    super.createBlockStateDefinition(builder);
    builder.add(AXIS);
  }

  @Override
  public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
    return new RationalTrackBlockEntity(pos, state);
  }

  @Override
  public BlockState filterStates(BlockEntity existing, BlockState state) {
    // Upstream can strip an optional curve/casing BE from a straight. Our carrier is never
    // optional.
    return state.setValue(HAS_BE, true);
  }

  @Override
  public Class<TrackBlockEntity> getBlockEntityClass() {
    return TrackBlockEntity.class;
  }

  @Override
  public BlockEntityType<? extends TrackBlockEntity> getBlockEntityType() {
    return MRAContent.RATIONAL_TRACK_ANCHOR_BE.get();
  }

  @Override
  public List<Vec3> getTrackAxes(BlockGetter world, BlockPos pos, BlockState state) {
    if (world.getBlockEntity(pos) instanceof RationalTrackBlockEntity be)
      return be.lanes().keySet().stream().map(TrackLane::vector).toList();
    return List.of(state.getValue(AXIS).vector());
  }

  @Override
  public Vec3 getCurveStart(BlockGetter world, BlockPos pos, BlockState state, Vec3 axis) {
    RationalAxis rational = RationalAxis.fromDirection(axis);
    if (rational == null) return Vec3.atBottomCenterOf(pos).add(axis.scale(.5));
    return RationalTrackGeometry.port(pos, rational, axis.dot(rational.vector()) < 0 ? -1 : 1);
  }

  @Override
  public Vec3 getUpNormal(BlockGetter world, BlockPos pos, BlockState state) {
    return new Vec3(0, 1, 0);
  }

  @Override
  @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
  public <Self extends dev.engine_room.flywheel.lib.transform.Affine<Self>>
      dev.engine_room.flywheel.lib.model.baked.PartialModel prepareTrackOverlay(
          dev.engine_room.flywheel.lib.transform.Affine<Self> affine,
          BlockGetter world,
          BlockPos pos,
          BlockState state,
          com.simibubi.create.content.trains.track.BezierTrackPointLocation point,
          net.minecraft.core.Direction.AxisDirection direction,
          com.simibubi.create.content.trains.track.TrackTargetingBehaviour.RenderedTrackOverlayType
              type) {
    if (point != null) {
      if (world.getBlockEntity(pos) instanceof TrackBlockEntity be
          && be.getConnections().get(point.curveTarget())
              instanceof com.simibubi.create.content.trains.track.BezierConnection bc
          && com.damoc.morerailangle.track.spatial.SpatialCurves.isSpatial(bc)) {
        return com.damoc.morerailangle.client.SpatialTrackOverlayClient.prepareBezierOverlay(
            affine, world, pos, direction, point, type);
      }
      return super.prepareTrackOverlay(affine, world, pos, state, point, direction, type);
    }
    RationalTrackBlockEntity rbe =
        world.getBlockEntity(pos) instanceof RationalTrackBlockEntity found ? found : null;
    RationalAxis axis = state.getValue(AXIS);
    TrackMaterial mat = rbe != null ? rbe.getBaseMaterial() : TrackMaterial.ANDESITE;
    com.simibubi.create.content.trains.track.TrackShape shapeToUse =
        com.simibubi.create.content.trains.track.TrackShape.ZO;
    if (rbe != null && rbe.lanes().size() == 1) {
      var entry = rbe.lanes().entrySet().iterator().next();
      TrackLane only = entry.getKey();
      mat = entry.getValue();
      if (only.rational() == null) {
        shapeToUse = only.stockShape();
        axis = null;
      } else {
        axis = only.rational();
      }
    }
    if (axis != null) {
      // Feed the stock Z overlay a rational rotation; retain Create's overlay selection and
      // textures.
      affine.rotateCentered(
          (float) Math.atan2(axis.dx(), axis.dz()), net.minecraft.core.Direction.UP);
    }
    TrackBlock matBlock = mat.getBlock();
    return matBlock.prepareTrackOverlay(
        affine,
        net.minecraft.world.level.EmptyBlockGetter.INSTANCE,
        BlockPos.ZERO,
        matBlock.defaultBlockState().setValue(SHAPE, shapeToUse),
        null,
        direction,
        type);
  }

  @Override
  public Collection<DiscoveredLocation> getConnected(
      BlockGetter worldIn,
      BlockPos pos,
      BlockState state,
      boolean linear,
      @Nullable com.simibubi.create.content.trains.graph.TrackNodeLocation connectedTo) {
    Collection<DiscoveredLocation> result = new ArrayList<>();
    BlockGetter world =
        connectedTo != null && worldIn instanceof ServerLevel server
            ? server.getServer().getLevel(connectedTo.dimension)
            : worldIn;
    if (world == null) {
      return result;
    }

    var center = Vec3.atBottomCenterOf(pos);
    var dimension = world instanceof Level level ? level.dimension() : Level.OVERWORLD;
    var be = world.getBlockEntity(pos) instanceof RationalTrackBlockEntity anchor ? anchor : null;
    if (be != null
        && com.damoc.morerailangle.track.spatial.SpatialTrackSmoothing.isCenterSmoothed(be)) {
      return com.damoc.morerailangle.track.spatial.SpatialTrackSmoothing.getSmoothedConnected(
          be, center, new Vec3(0, 1, 0), dimension, linear, connectedTo);
    }
    var lanes =
        be == null
            ? Map.of(TrackLane.of(state.getValue(AXIS)), TrackMaterial.ANDESITE)
            : be.lanes();
    if (connectedTo == null) {
      lanes.forEach(
          (lane, material) ->
              result.add(
                  LaneLocation.tag(new DiscoveredLocation(dimension, center), lane)
                      .forceNode()
                      .withNormal(new Vec3(0, 1, 0))
                      .withDirection(lane.vector())
                      .materials(material, material)));
      lanes.forEach(
          (lane, material) -> {
            if (lane.rational() == null)
              for (int sign : new int[] {-1, 1})
                result.add(
                    new DiscoveredLocation(dimension, center.add(lane.vector().scale(sign * .5)))
                        .withNormal(new Vec3(0, 1, 0))
                        .withDirection(lane.vector())
                        .materials(material, material));
          });
      // Native removal must also rediscover the far side of each removed curve.
      // Linear location queries only need the owner center, never an irrational port.
      if (!linear && be != null)
        be.getConnections()
            .forEach(
                (target, connection) ->
                    ITrackBlock.addToListIfConnected(
                        null,
                        result,
                        (distance, first) ->
                            distance == 1
                                ? Vec3.atLowerCornerOf(connection.bePositions.get(first))
                                : connection.starts.get(first),
                        connection.normals::get,
                        first -> dimension,
                        connection::yOffsetAt,
                        null,
                        connection,
                        (first, point) -> connection.getMaterial()));
      return result;
    }
    if (be == null) return result;
    lanes.forEach(
        (lane, material) -> {
          var own =
              LaneLocation.tag(new DiscoveredLocation(dimension, center), lane)
                  .forceNode()
                  .withNormal(new Vec3(0, 1, 0))
                  .withDirection(lane.vector())
                  .materials(material, material);
          if (lane.rational() == null) {
            // Stock lanes keep their original half-grid ports, never short rational collars.
            for (int sign : new int[] {-1, 1}) {
              var port =
                  new DiscoveredLocation(dimension, center.add(lane.vector().scale(sign * .5)))
                      .withNormal(new Vec3(0, 1, 0))
                      .withDirection(lane.vector())
                      .materials(material, material);
              if (connectedTo.equals(own)) result.add(port);
              else if (connectedTo.equals(port)) result.add(own);
            }
          } else if (connectedTo.equals(own))
            be.straightLinks()
                .forEach(
                    (peer, linkMaterial) -> {
                      if (!lane.equals(TrackLane.from(Vec3.atLowerCornerOf(peer.subtract(pos)))))
                        return;
                      if (!(world.getBlockEntity(peer) instanceof RationalTrackBlockEntity other)
                          || !other.hasAxis(lane.rational())
                          || !other.straightLinks().containsKey(pos)) return;
                      result.add(
                          LaneLocation.tag(
                                  new DiscoveredLocation(dimension, Vec3.atBottomCenterOf(peer)),
                                  lane)
                              .forceNode()
                              .withNormal(new Vec3(0, 1, 0))
                              .withDirection(lane.vector())
                              .materials(linkMaterial, linkMaterial));
                    });
        });
    be.getConnections()
        .forEach(
            (target, connection) ->
                ITrackBlock.addToListIfConnected(
                    connectedTo,
                    result,
                    (distance, first) ->
                        distance == 1
                            ? Vec3.atLowerCornerOf(connection.bePositions.get(first))
                            : connection.starts.get(first),
                    connection.normals::get,
                    first -> dimension,
                    connection::yOffsetAt,
                    null,
                    connection,
                    (first, point) -> connection.getMaterial()));
    return result;
  }

  @Override
  public BlockState rotate(BlockState state, Rotation rotation) {
    return state.setValue(AXIS, state.getValue(AXIS).rotate(rotation));
  }

  @Override
  public BlockState mirror(BlockState state, Mirror mirror) {
    return state.setValue(AXIS, state.getValue(AXIS).mirror(mirror));
  }

  @Override
  public RenderShape getRenderShape(BlockState state) {
    return RenderShape.INVISIBLE;
  }

  @Override
  public VoxelShape getCollisionShape(
      BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
    return bodyShape(level, pos, state, context, true);
  }

  @Override
  public net.minecraft.world.level.block.SoundType getSoundType(
      BlockState state,
      net.minecraft.world.level.LevelReader level,
      BlockPos pos,
      @Nullable net.minecraft.world.entity.Entity entity) {
    if (level.getBlockEntity(pos) instanceof RationalTrackBlockEntity rbe) {
      return rbe.getBaseMaterial().getBlock().defaultBlockState().getSoundType(level, pos, entity);
    }
    return net.minecraft.world.level.block.SoundType.METAL;
  }

  @Override
  protected net.minecraft.world.ItemInteractionResult useItemOn(
      ItemStack stack,
      BlockState state,
      Level level,
      BlockPos pos,
      net.minecraft.world.entity.player.Player player,
      net.minecraft.world.InteractionHand hand,
      net.minecraft.world.phys.BlockHitResult hit) {
    if (level.isClientSide) {
      return net.minecraft.world.ItemInteractionResult.SUCCESS;
    }
    for (var entry :
        com.simibubi.create.content.trains.station.StationBlockEntity.assemblyAreas
            .get(level)
            .entrySet()) {
      if (!entry.getValue().isInside(pos)) {
        continue;
      }
      if (level.getBlockEntity(entry.getKey())
              instanceof com.simibubi.create.content.trains.station.StationBlockEntity station
          && station.trackClicked(player, hand, this, state, pos)) {
        return net.minecraft.world.ItemInteractionResult.SUCCESS;
      }
    }
    return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
  }

  @Override
  public BlockState getBogeyAnchor(BlockGetter world, BlockPos pos, BlockState state) {
    var lanes = TrackOverlay.lanes(world, pos);
    if (lanes.isEmpty() || lanes.values().stream().distinct().count() != 1) {
      return super.getBogeyAnchor(world, pos, state);
    }
    var entry = lanes.entrySet().iterator().next();
    var lane = entry.getKey();
    var material = entry.getValue();
    var anchorShape =
        lanes.size() == 1 && lane.rational() == null ? lane.stockShape() : state.getValue(SHAPE);
    return material
        .getBlock()
        .getBogeyAnchor(
            world, pos, material.getBlock().defaultBlockState().setValue(SHAPE, anchorShape));
  }

  @Override
  public VoxelShape getShape(
      BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
    return interactionShape(level, pos, state);
  }

  @Override
  public VoxelShape getInteractionShape(BlockState state, BlockGetter level, BlockPos pos) {
    return interactionShape(level, pos, state);
  }

  @Override
  public VoxelShape getVisualShape(
      BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
    return interactionShape(level, pos, state);
  }

  @Override
  public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
    TrackPropagator.onRailAdded(level, pos, state);
  }

  @Override
  public void setPlacedBy(
      Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
    if (level.getBlockEntity(pos) instanceof RationalTrackBlockEntity anchor
        && !anchor.hasRestoredTrackData())
      anchor.setBaseMaterial(TrackMaterial.fromItem(stack.getItem()));
    super.setPlacedBy(level, pos, state, placer, stack);
    if (level.getBlockEntity(pos) instanceof RationalTrackBlockEntity anchor
        && anchor.hasRestoredTrackData())
      com.damoc.morerailangle.schematic.TrackSchematicData.restorePrintedLinks(anchor);
  }

  @Override
  public ItemStack getCloneItemStack(
      BlockState state,
      net.minecraft.world.phys.HitResult target,
      net.minecraft.world.level.LevelReader level,
      BlockPos pos,
      net.minecraft.world.entity.player.Player player) {
    if (level.getBlockEntity(pos) instanceof RationalTrackBlockEntity anchor) {
      return anchor.getBaseMaterial().asStack().copyWithCount(1);
    }
    return TrackMaterial.ANDESITE.asStack().copyWithCount(1);
  }

  @Override
  protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
    BlockEntity blockEntity = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
    if (blockEntity instanceof RationalTrackBlockEntity anchor) {
      return anchor.lanes().values().stream().map(m -> m.asStack().copyWithCount(1)).toList();
    }
    return List.of(TrackMaterial.ANDESITE.asStack().copyWithCount(1));
  }

  @Override
  public com.simibubi.create.content.schematics.requirement.ItemRequirement getRequiredItems(
      BlockState state, BlockEntity blockEntity) {
    return blockEntity instanceof RationalTrackBlockEntity anchor
        ? com.damoc.morerailangle.schematic.TrackSchematicData.requirement(anchor, null)
        : com.simibubi.create.content.schematics.requirement.ItemRequirement.INVALID;
  }

  public static @Nullable RationalTrackBlockEntity getAnchor(LevelAccessor level, BlockPos pos) {
    return level.getBlockEntity(pos) instanceof RationalTrackBlockEntity anchor ? anchor : null;
  }

  private static VoxelShape interactionShape(BlockGetter level, BlockPos pos, BlockState state) {
    return bodyShape(level, pos, state, CollisionContext.empty(), false);
  }

  /** The block entity does not exist during BlockItem.canPlace; use the actual held material. */
  public static VoxelShape placementCollisionShape(
      BlockGetter level,
      BlockPos pos,
      RationalAxis axis,
      TrackMaterial material,
      CollisionContext context) {
    var original =
        material
            .getBlock()
            .defaultBlockState()
            .setValue(SHAPE, com.simibubi.create.content.trains.track.TrackShape.ZO)
            .getCollisionShape(level, pos, context);
    if (original.isEmpty()) return original;
    var bounds = original.bounds();
    return INTERACTION_SHAPES.computeIfAbsent(
        new ShapeKey(
            axis,
            new RationalTrackGeometry.Span(
                RationalTrackGeometry.CORE_HALF_LENGTH, RationalTrackGeometry.CORE_HALF_LENGTH),
            TrackStyle.of(material).halfWidth(),
            bounds.minY,
            bounds.maxY),
        RationalTrackBlock::createInteractionShape);
  }

  /** Builds the ground-plane voxelised shape for a single rational rail range (reused in 3D). */
  public static VoxelShape groundRangeShape(
      BlockGetter level,
      BlockPos pos,
      RationalAxis axis,
      TrackBody.Range range,
      CollisionContext context,
      boolean collision) {
    VoxelShape shape = null;
    if (collision) {
      var original =
          range
              .material()
              .getBlock()
              .defaultBlockState()
              .setValue(SHAPE, com.simibubi.create.content.trains.track.TrackShape.ZO);
      shape = original.getCollisionShape(level, pos, context);
      if (shape.isEmpty()) return shape;
    }
    var style = range.style();
    double bottom = collision ? shape.bounds().minY : 0;
    double top = collision ? shape.bounds().maxY : style.height();
    return INTERACTION_SHAPES.computeIfAbsent(
        new ShapeKey(axis, range.span(), style.halfWidth(), bottom, top),
        RationalTrackBlock::createInteractionShape);
  }

  private static VoxelShape bodyShape(
      BlockGetter level,
      BlockPos pos,
      BlockState state,
      CollisionContext context,
      boolean collision) {
    List<VoxelShape> components = new ArrayList<>();
    for (var vector : ((ITrackBlock) state.getBlock()).getTrackAxes(level, pos, state)) {
      var axis = RationalAxis.fromDirection(vector);
      var ranges =
          collision
              ? TrackBody.ranges(level, pos, TrackLane.from(vector))
              : TrackBody.outlineRanges(level, pos, TrackLane.from(vector));
      for (var range : ranges) {
        VoxelShape shape = null;
        if (collision || axis == null) {
          var original =
              range
                  .material()
                  .getBlock()
                  .defaultBlockState()
                  .setValue(
                      SHAPE,
                      axis == null
                          ? TrackLane.from(vector).stockShape()
                          : com.simibubi.create.content.trains.track.TrackShape.ZO);
          shape =
              collision
                  ? original.getCollisionShape(level, pos, context)
                  : original.getShape(level, pos, context);
        }
        if (axis == null) {
          if (!shape.isEmpty()) components.add(shape);
          continue;
        }
        if (collision && shape.isEmpty()) continue;
        var style = range.style();
        double bottom = collision ? shape.bounds().minY : 0;
        double top = collision ? shape.bounds().maxY : style.height();
        var key = new ShapeKey(axis, range.span(), style.halfWidth(), bottom, top);
        components.add(
            INTERACTION_SHAPES.computeIfAbsent(key, RationalTrackBlock::createInteractionShape));
      }
    }
    return TrackShapeUnion.of(components);
  }

  @Override
  public void onRemove(
      BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
    // A change to the inherited turn flag is not removal of this permanent multi-lane carrier.
    if (next.is(this)) return;
    if (state.getBlock() != next.getBlock()
        && !level.isClientSide
        && level.getBlockEntity(pos) instanceof RationalTrackBlockEntity be)
      RationalStraightLinks.removeAll(level, be);
    super.onRemove(state, level, pos, next, moving);
  }

  @Override
  public net.minecraft.world.InteractionResult onSneakWrenched(
      BlockState state, net.minecraft.world.item.context.UseOnContext context) {
    var level = context.getLevel();
    var player = context.getPlayer();
    var pos = context.getClickedPos();
    var refunds = new ArrayList<ItemStack>();
    if (!level.isClientSide
        && player != null
        && !player.isCreative()
        && level.getBlockEntity(pos) instanceof RationalTrackBlockEntity be)
      be.straightLinks()
          .forEach(
              (peer, material) -> {
                var axis = RationalAxis.fromDirection(Vec3.atLowerCornerOf(peer.subtract(pos)));
                if (axis != null) refunds.add(material.asStack().copyWithCount(axis.cost() - 1));
              });
    var result = super.onSneakWrenched(state, context);
    // Create's wrench suppresses connection drops and returns curves directly. Do likewise for
    // the paid straight extensions, but only after the owner really has been removed.
    if (result.consumesAction() && level.getBlockState(pos).getBlock() != this && player != null)
      refunds.forEach(
          stack -> net.neoforged.neoforge.items.ItemHandlerHelper.giveItemToPlayer(player, stack));
    return result;
  }

  /**
   * Voxelises the material's finite cross-section onto its rational axis. Rows are merged into
   * boxes; only hit/collision queries use these steps, never the smooth displayed outline.
   */
  private static VoxelShape createInteractionShape(ShapeKey key) {
    RationalAxis axis = key.axis();
    RationalTrackGeometry.Span span = key.span();
    Vec3 along = axis.unit(1);
    Vec3 across = new Vec3(-along.z, 0, along.x);
    // Same local selection length as Create's smooth LONG_ORTHO outline.  The stepped voxelisation
    // is used only for ray casting; TrackBlockOutlineMixin draws one rotated cuboid instead.
    double halfWidth = key.halfWidth();
    double cellPadding = (Math.abs(along.x) + Math.abs(along.z)) / 32.0;
    double acrossLimit = halfWidth + cellPadding;
    int minCell =
        (int) Math.floor((0.5 - RationalTrackGeometry.horizontalReach(axis, halfWidth)) * 16) - 1;
    int maxCell =
        (int) Math.ceil((0.5 + RationalTrackGeometry.horizontalReach(axis, halfWidth)) * 16) + 1;
    List<VoxelShape> rows = new ArrayList<>();

    for (int zCell = minCell; zCell < maxCell; zCell++) {
      int runStart = Integer.MIN_VALUE;
      for (int xCell = minCell; xCell <= maxCell; xCell++) {
        boolean inside = false;
        if (xCell < maxCell) {
          double x = (xCell + 0.5) / 16.0 - 0.5;
          double z = (zCell + 0.5) / 16.0 - 0.5;
          inside =
              x * along.x + z * along.z >= -span.negative() - cellPadding
                  && x * along.x + z * along.z <= span.positive() + cellPadding
                  && Math.abs(x * across.x + z * across.z) <= acrossLimit;
        }
        if (inside && runStart == Integer.MIN_VALUE) {
          runStart = xCell;
        } else if (!inside && runStart != Integer.MIN_VALUE) {
          rows.add(box(runStart, key.bottom() * 16, zCell, xCell, key.top() * 16, zCell + 1));
          runStart = Integer.MIN_VALUE;
        }
      }
    }
    return net.minecraft.world.phys.shapes.Shapes.or(
            rows.getFirst(), rows.subList(1, rows.size()).toArray(VoxelShape[]::new))
        .optimize();
  }
}
