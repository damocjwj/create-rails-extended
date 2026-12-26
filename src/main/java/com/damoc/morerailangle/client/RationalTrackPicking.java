/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

import com.damoc.morerailangle.track.*;
import com.damoc.morerailangle.track.spatial.SpatialPlane;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlock;
import com.damoc.morerailangle.track.spatial.SpatialTrackBlockEntity;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.*;

/** Extending outside an owner cell must not make the physical rail unselectable. */
public final class RationalTrackPicking {
  private RationalTrackPicking() {}

  private static boolean isLongSpanTrack(Minecraft mc, BlockPos pos) {
    var state = mc.level.getBlockState(pos);
    if (state.getBlock() instanceof RationalTrackBlock) return true;
    if (state.getBlock() instanceof SpatialTrackBlock) {
      return SpatialTrackBlock.rationalAxis(state) != null
          || (mc.level.getBlockEntity(pos) instanceof SpatialTrackBlockEntity sbe
              && sbe.hasRationalLane());
    }
    return false;
  }

  public static BlockHitResult pick(Minecraft mc) {
    Vec3 eye = mc.player.getEyePosition();
    double range = mc.player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE);
    if (mc.hitResult instanceof BlockHitResult hit && isLongSpanTrack(mc, hit.getBlockPos())) {
      // The voxel approximation can be slightly in front of the exact rotated body. Do not let
      // that artificial surface truncate its own exact ray, but still respect real walls behind it.
      Vec3 far = eye.add(mc.player.getLookAngle().scale(range));
      var context =
          new net.minecraft.world.level.ClipContext(
              eye,
              far,
              net.minecraft.world.level.ClipContext.Block.OUTLINE,
              net.minecraft.world.level.ClipContext.Fluid.NONE,
              mc.player);
      BlockHitResult obstacle =
          net.minecraft.world.level.BlockGetter.traverseBlocks(
              eye,
              far,
              context,
              (clip, pos) -> {
                if (isLongSpanTrack(mc, pos)) return null;
                var state = mc.level.getBlockState(pos);
                return clip.getBlockShape(state, mc.level, pos).clip(eye, far, pos);
              },
              clip -> null);
      if (obstacle != null) range = Math.min(range, eye.distanceTo(obstacle.getLocation()) + 1e-5);
    } else if (mc.hitResult != null && mc.hitResult.getType() != HitResult.Type.MISS) {
      range = Math.min(range, eye.distanceTo(mc.hitResult.getLocation()) + 1e-5);
    }
    Vec3 end = eye.add(mc.player.getLookAngle().scale(range));
    // A legal packet hit is within one block of its owner centre, irrespective of model length.
    // Traverse the ray's cells, not the volume enclosing every possible long rail model.
    var owners = new LongOpenHashSet();
    net.minecraft.world.level.BlockGetter.traverseBlocks(
        eye,
        end,
        owners,
        (cells, cell) -> {
          for (BlockPos owner :
              BlockPos.betweenClosed(cell.offset(-1, -1, -1), cell.offset(1, 1, 1)))
            cells.add(owner.asLong());
          return null;
        },
        cells -> null);
    double nearest = range * range + 1e-8;
    BlockHitResult result = null;
    for (long packed : owners) {
      BlockPos pos = BlockPos.of(packed);
      if (!mc.level.hasChunkAt(pos)) continue;
      if (!isLongSpanTrack(mc, pos)) continue;
      var state = mc.level.getBlockState(pos);
      // Keep vanilla owner-block reach validation; a long model is not permission to reach farther.
      if (!mc.player.canInteractWithBlock(pos, 0)) continue;
      if (state.getBlock() instanceof SpatialTrackBlock spatial) {
        Direction normal = state.getValue(SpatialTrackBlock.NORMAL);
        Vec3 up = Vec3.atLowerCornerOf(normal.getNormal());
        Vec3 centre = SpatialPlane.faceCenter(pos, normal);
        for (var vector : spatial.getTrackAxes(mc.level, pos, state)) {
          Vec3 along = vector.normalize();
          Vec3 across = up.cross(along).normalize();
          Vec3 a = local3d(eye.subtract(centre), across, up, along);
          Vec3 b = local3d(end.subtract(centre), across, up, along);
          TrackLane lane = SpatialPlane.matchLane(normal, vector);
          if (lane == null) continue;
          for (var rangePart : TrackBody.spatialOutlineRanges(mc.level, pos, normal, lane)) {
            var style = rangePart.style();
            var box =
                new AABB(
                    -style.halfWidth(),
                    0,
                    rangePart.start(),
                    style.halfWidth(),
                    style.height(),
                    rangePart.end());
            var clip = box.clip(a, b);
            if (clip.isEmpty()) continue;
            Vec3 p = clip.get();
            Vec3 world = centre.add(across.scale(p.x)).add(up.scale(p.y)).add(along.scale(p.z));
            if (!validOwnerHit(pos, world)) continue;
            double distance = eye.distanceToSqr(world);
            if (distance > nearest
                || (distance == nearest
                    && (result == null || !precedes(pos, result.getBlockPos())))) continue;
            nearest = distance;
            result = new BlockHitResult(world, normal, pos.immutable(), false);
          }
        }
        continue;
      }
      for (var vector :
          ((RationalTrackBlock) state.getBlock()).getTrackAxes(mc.level, pos, state)) {
        Vec3 along = vector.normalize();
        Vec3 across = new Vec3(along.z, 0, -along.x);
        Vec3 centre = Vec3.atBottomCenterOf(pos);
        Vec3 a = local(eye.subtract(centre), across, along);
        Vec3 b = local(end.subtract(centre), across, along);
        for (var rangePart : TrackBody.outlineRanges(mc.level, pos, TrackLane.from(vector))) {
          var style = rangePart.style();
          var box =
              new AABB(
                  -style.halfWidth(),
                  0,
                  rangePart.start(),
                  style.halfWidth(),
                  style.height(),
                  rangePart.end());
          var clip = box.clip(a, b);
          if (clip.isEmpty()) continue;
          Vec3 p = clip.get();
          Vec3 world = centre.add(across.scale(p.x)).add(0, p.y, 0).add(along.scale(p.z));
          // UseItemOnPacket also validates the hit location within one unit of the owner centre.
          // Do not forge a nearer hit or relax the server check for the ends of long primitives.
          if (!validOwnerHit(pos, world)) continue;
          double distance = eye.distanceToSqr(world);
          if (distance > nearest
              || (distance == nearest && (result == null || !precedes(pos, result.getBlockPos()))))
            continue;
          nearest = distance;
          result = new BlockHitResult(world, Direction.UP, pos.immutable(), false);
        }
      }
    }
    if (result == null
        && mc.hitResult instanceof BlockHitResult hit
        && isLongSpanTrack(mc, hit.getBlockPos())
        && !validOwnerHit(hit.getBlockPos(), hit.getLocation()))
      return BlockHitResult.miss(hit.getLocation(), hit.getDirection(), hit.getBlockPos());
    return result;
  }

  private static Vec3 local3d(Vec3 point, Vec3 across, Vec3 up, Vec3 along) {
    return new Vec3(point.dot(across), point.dot(up), point.dot(along));
  }

  /** Preserve betweenClosed's x-fastest, then y, then z tie order, not hash-table order. */
  private static boolean precedes(BlockPos a, BlockPos b) {
    if (a.getZ() != b.getZ()) return a.getZ() < b.getZ();
    if (a.getY() != b.getY()) return a.getY() < b.getY();
    return a.getX() < b.getX();
  }

  private static boolean validOwnerHit(BlockPos pos, Vec3 point) {
    Vec3 delta = point.subtract(Vec3.atCenterOf(pos));
    return Math.abs(delta.x) < 1.0000001
        && Math.abs(delta.y) < 1.0000001
        && Math.abs(delta.z) < 1.0000001;
  }

  private static Vec3 local(Vec3 point, Vec3 across, Vec3 along) {
    return new Vec3(point.dot(across), point.y, point.dot(along));
  }
}
