/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track.spatial;

import com.damoc.morerailangle.track.RationalAxis;
import com.damoc.morerailangle.track.RationalTrackGeometry;
import com.damoc.morerailangle.track.TrackAngleResolver;
import com.damoc.morerailangle.track.TrackBody;
import com.damoc.morerailangle.track.TrackLane;
import com.damoc.morerailangle.track.TrackStyle;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackShape;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.joml.Quaternionf;

/** Exact integer right-handed bases mapping Create's ground track plane onto any block face. */
public final class SpatialPlane {
  public static final List<TrackShape> IN_PLANE_SHAPES =
      List.of(TrackShape.XO, TrackShape.PD, TrackShape.ZO, TrackShape.ND);

  private record Basis(Vec3 eX, Vec3 eY, Vec3 eZ, Quaternionf rotation) {}

  private static final Map<Direction, Basis> BASES = buildBases();

  private SpatialPlane() {}

  private static Map<Direction, Basis> buildBases() {
    EnumMap<Direction, Basis> map = new EnumMap<>(Direction.class);
    map.put(Direction.UP, basis(1, 0, 0, 0, 1, 0, 0, 0, 1));
    map.put(Direction.DOWN, basis(1, 0, 0, 0, -1, 0, 0, 0, -1));
    map.put(Direction.NORTH, basis(1, 0, 0, 0, 0, -1, 0, 1, 0));
    map.put(Direction.SOUTH, basis(1, 0, 0, 0, 0, 1, 0, -1, 0));
    map.put(Direction.EAST, basis(0, 0, 1, 1, 0, 0, 0, 1, 0));
    map.put(Direction.WEST, basis(0, 0, -1, -1, 0, 0, 0, 1, 0));
    return map;
  }

  private static Basis basis(
      double xx,
      double xy,
      double xz,
      double yx,
      double yy,
      double yz,
      double zx,
      double zy,
      double zz) {
    Vec3 eX = new Vec3(xx, xy, xz);
    Vec3 eY = new Vec3(yx, yy, yz);
    Vec3 eZ = new Vec3(zx, zy, zz);
    Quaterniond q =
        new Quaterniond().setFromNormalized(new Matrix3d(xx, xy, xz, yx, yy, yz, zx, zy, zz));
    return new Basis(eX, eY, eZ, new Quaternionf(q.normalize()));
  }

  public static Vec3 faceCenter(BlockPos pos, Direction normal) {
    return Vec3.atCenterOf(pos).subtract(Vec3.atLowerCornerOf(normal.getNormal()).scale(0.5));
  }

  public static double snapCoord(double value) {
    double scaled = value * 16.0;
    double rounded = Math.rint(scaled);
    return Math.abs(scaled - rounded) < 1e-5 ? rounded / 16.0 : value;
  }

  public static Vec3 snapNearGrid(Vec3 pos) {
    return new Vec3(snapCoord(pos.x), snapCoord(pos.y), snapCoord(pos.z));
  }

  public static int yOffsetPixels(Vec3 pos) {
    double sy = snapCoord(pos.y);
    return Math.clamp((int) Math.round((sy - Mth.floor(sy)) * 16.0), 0, 15);
  }

  public static TrackNodeLocation nodeLocation(Vec3 pos) {
    Vec3 snapped = snapNearGrid(pos);
    TrackNodeLocation loc = new TrackNodeLocation(snapped);
    loc.yOffsetPixels = yOffsetPixels(snapped);
    return loc;
  }

  public static Vec3 applyExactUncentered(
      com.simibubi.create.content.contraptions.StructureTransform transform, Vec3 v) {
    if (transform.rotationAxis != null && transform.angle % 90 != 0) {
      return transform.applyWithoutOffsetUncentered(v);
    }
    Vec3 ex = snapBasis(transform.applyWithoutOffsetUncentered(new Vec3(1, 0, 0)));
    Vec3 ey = snapBasis(transform.applyWithoutOffsetUncentered(new Vec3(0, 1, 0)));
    Vec3 ez = snapBasis(transform.applyWithoutOffsetUncentered(new Vec3(0, 0, 1)));
    return ex.scale(v.x).add(ey.scale(v.y)).add(ez.scale(v.z));
  }

  private static Vec3 snapBasis(Vec3 b) {
    return new Vec3(Math.rint(b.x), Math.rint(b.y), Math.rint(b.z));
  }

  public static Vec3 axisX(Direction normal) {
    return BASES.get(normal).eX();
  }

  public static Vec3 axisY(Direction normal) {
    return BASES.get(normal).eY();
  }

  public static Vec3 axisZ(Direction normal) {
    return BASES.get(normal).eZ();
  }

  public static Quaternionf rotation(Direction normal) {
    return new Quaternionf(BASES.get(normal).rotation());
  }

  public static Vec3 toWorldVector(Direction normal, Vec3 local) {
    Basis b = BASES.get(normal);
    return b.eX().scale(local.x).add(b.eY().scale(local.y)).add(b.eZ().scale(local.z));
  }

  public static Vec3 toLocalVector(Direction normal, Vec3 world) {
    Basis b = BASES.get(normal);
    return new Vec3(world.dot(b.eX()), world.dot(b.eY()), world.dot(b.eZ()));
  }

  public static Vec3i toWorldStep(Direction normal, int dx, int dz) {
    Vec3 w = toWorldVector(normal, new Vec3(dx, 0, dz));
    return new Vec3i((int) Math.round(w.x), (int) Math.round(w.y), (int) Math.round(w.z));
  }

  public static BlockPos offset(BlockPos origin, Direction normal, RationalAxis axis, int count) {
    Vec3i step = toWorldStep(normal, axis.dx(), axis.dz());
    return origin.offset(step.getX() * count, step.getY() * count, step.getZ() * count);
  }

  public static Vec3 corePort(BlockPos pos, Direction normal, Vec3 worldDirection) {
    Vec3 local = toLocalVector(normal, worldDirection);
    Vec3 flat = toWorldVector(normal, new Vec3(local.x, 0, local.z));
    if (flat.lengthSqr() < 1e-12) {
      return faceCenter(pos, normal);
    }
    return faceCenter(pos, normal)
        .add(flat.normalize().scale(RationalTrackGeometry.CORE_HALF_LENGTH));
  }

  public static @Nullable Integer primitiveCount(
      BlockPos start, BlockPos target, Direction normal, RationalAxis axis) {
    Vec3 local = toLocalVector(normal, Vec3.atLowerCornerOf(target.subtract(start)));
    if (Math.abs(local.y) > 1e-6) {
      return null;
    }
    int dx = (int) Math.round(local.x);
    int dz = (int) Math.round(local.z);
    if (dx % axis.dx() != 0) {
      return null;
    }
    int k = dx / axis.dx();
    return dz == k * axis.dz() ? k : null;
  }

  public static TrackAngleResolver.Target snap(
      BlockPos start, BlockPos rawTarget, Direction normal, RationalAxis axis) {
    Vec3 local = toLocalVector(normal, Vec3.atLowerCornerOf(rawTarget.subtract(start)));
    int signedK =
        (int)
            Math.round((local.x * axis.dx() + local.z * axis.dz()) / (double) axis.lengthSquared());
    return new TrackAngleResolver.Target(axis, signedK, offset(start, normal, axis, signedK));
  }

  public static TrackAngleResolver.Result resolveAngleFromLook(Direction normal, Vec3 worldLook) {
    Vec3 local = toLocalVector(normal, worldLook);
    double lx = local.x;
    double lz = local.z;
    if (lx * lx + lz * lz < 1e-4) {
      Vec3 fallback =
          normal == Direction.DOWN ? new Vec3(1, 0, 0) : toLocalVector(normal, new Vec3(0, 1, 0));
      lx = fallback.x;
      lz = fallback.z;
    }
    return TrackAngleResolver.resolve(new Vec3(lx, 0, lz));
  }

  public static @Nullable TrackLane matchLane(Direction normal, Vec3 worldAxis) {
    Vec3 local = toLocalVector(normal, worldAxis);
    return TrackLane.from(new Vec3(local.x, 0, local.z));
  }

  public static @Nullable TrackShape composeStockShapes(Collection<TrackLane> lanes) {
    if (lanes.isEmpty() || lanes.size() > 2) {
      return null;
    }
    List<TrackShape> shapes = new ArrayList<>(lanes.size());
    for (TrackLane lane : lanes) {
      if (lane.rational() != null) {
        return null;
      }
      shapes.add(lane.stockShape());
    }
    if (shapes.size() == 1) {
      return shapes.getFirst();
    }
    boolean hasXO = shapes.contains(TrackShape.XO);
    boolean hasZO = shapes.contains(TrackShape.ZO);
    boolean hasPD = shapes.contains(TrackShape.PD);
    boolean hasND = shapes.contains(TrackShape.ND);
    if (hasXO && hasZO) return TrackShape.CR_O;
    if (hasPD && hasND) return TrackShape.CR_D;
    if (hasXO && hasPD) return TrackShape.CR_PDX;
    if (hasZO && hasPD) return TrackShape.CR_PDZ;
    if (hasXO && hasND) return TrackShape.CR_NDX;
    if (hasZO && hasND) return TrackShape.CR_NDZ;
    return null;
  }

  public static boolean clearance(
      Level level,
      BlockPos owner,
      Direction normal,
      RationalAxis axis,
      RationalTrackGeometry.Span span,
      TrackStyle style) {
    double reach =
        RationalTrackGeometry.horizontalReach(axis, style.halfWidth())
            + RationalTrackGeometry.maximumReach();
    Vec3 center = faceCenter(owner, normal);
    double bound = reach + 1.0;
    for (BlockPos pos :
        BlockPos.betweenClosed(
            BlockPos.containing(center.add(-bound, -bound, -bound)),
            BlockPos.containing(center.add(bound, bound, bound)))) {
      if (pos.equals(owner)) continue;
      BlockState state = level.getBlockState(pos);
      if (state.canBeReplaced()) continue;
      if (state.getBlock() instanceof ITrackBlock track) {
        if (!(state.getBlock() instanceof SpatialTrackBlock)
            || state.getValue(SpatialTrackBlock.NORMAL) != normal) {
          continue;
        }
        Vec3 delta = faceCenter(pos, normal).subtract(center);
        Vec3 localDelta = toLocalVector(normal, delta);
        if (Math.abs(localDelta.y) > 1e-6) {
          continue;
        }
        for (Vec3 otherWorldAxis : track.getTrackAxes(level, pos, state)) {
          Vec3 otherLocal = toLocalVector(normal, otherWorldAxis);
          if (Math.abs(otherLocal.y) > 1e-7 || otherLocal.horizontalDistanceSqr() < 1e-12) {
            continue;
          }
          Vec3 otherFlat = new Vec3(otherLocal.x, 0, otherLocal.z);
          if (Math.abs(axis.unit(1).dot(otherFlat.normalize())) < 1.0 - 1e-8) {
            continue;
          }
          TrackLane otherLane = TrackLane.from(otherFlat);
          if (otherLane == null) continue;
          for (var range : TrackBody.spatialRanges(level, pos, normal, otherLane)) {
            var otherSpan = range.span();
            Vec3 firstCenter = axis.unit(1).scale(span.offset());
            Vec3 secondCenter =
                new Vec3(localDelta.x, 0, localDelta.z)
                    .add(otherFlat.normalize().scale(otherSpan.offset()));
            if (RationalTrackGeometry.overlaps(
                axis.unit(1).scale(span.length()),
                secondCenter.subtract(firstCenter),
                otherFlat.normalize().scale(otherSpan.length()),
                style.halfWidth(),
                range.style().halfWidth())) {
              return false;
            }
          }
        }
        continue;
      }
      for (AABB box : state.getCollisionShape(level, pos).toAabbs()) {
        AABB rel = box.move(pos).move(-center.x, -center.y, -center.z);
        AABB localBox = toLocalBox(normal, rel);
        if (RationalTrackGeometry.intersects(axis, span, localBox, style)) {
          return false;
        }
      }
    }
    return true;
  }

  private static AABB toLocalBox(Direction normal, AABB worldRel) {
    double minX = Double.POSITIVE_INFINITY;
    double minY = Double.POSITIVE_INFINITY;
    double minZ = Double.POSITIVE_INFINITY;
    double maxX = Double.NEGATIVE_INFINITY;
    double maxY = Double.NEGATIVE_INFINITY;
    double maxZ = Double.NEGATIVE_INFINITY;
    for (int i = 0; i < 8; i++) {
      Vec3 c =
          toLocalVector(
              normal,
              new Vec3(
                  (i & 1) == 0 ? worldRel.minX : worldRel.maxX,
                  (i & 2) == 0 ? worldRel.minY : worldRel.maxY,
                  (i & 4) == 0 ? worldRel.minZ : worldRel.maxZ));
      if (c.x < minX) minX = c.x;
      if (c.y < minY) minY = c.y;
      if (c.z < minZ) minZ = c.z;
      if (c.x > maxX) maxX = c.x;
      if (c.y > maxY) maxY = c.y;
      if (c.z > maxZ) maxZ = c.z;
    }
    return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
  }

  public static VoxelShape rotateShape(VoxelShape groundShape, Direction normal) {
    if (groundShape.isEmpty() || normal == Direction.UP) {
      return groundShape;
    }
    List<VoxelShape> rotated = new ArrayList<>();
    groundShape.forAllBoxes(
        (minX, minY, minZ, maxX, maxY, maxZ) -> {
          Vec3 a =
              toWorldVector(normal, new Vec3(minX - 0.5, minY - 0.5, minZ - 0.5))
                  .add(0.5, 0.5, 0.5);
          Vec3 b =
              toWorldVector(normal, new Vec3(maxX - 0.5, maxY - 0.5, maxZ - 0.5))
                  .add(0.5, 0.5, 0.5);
          rotated.add(
              Shapes.box(
                  Math.min(a.x, b.x),
                  Math.min(a.y, b.y),
                  Math.min(a.z, b.z),
                  Math.max(a.x, b.x),
                  Math.max(a.y, b.y),
                  Math.max(a.z, b.z)));
        });
    if (rotated.isEmpty()) {
      return Shapes.empty();
    }
    return Shapes.or(
            rotated.getFirst(), rotated.subList(1, rotated.size()).toArray(VoxelShape[]::new))
        .optimize();
  }

  public static int shapeIndex(TrackShape shape) {
    return IN_PLANE_SHAPES.indexOf(shape);
  }

  public static TrackShape shapeByIndex(int index) {
    return index >= 0 && index < IN_PLANE_SHAPES.size() ? IN_PLANE_SHAPES.get(index) : null;
  }

  public static TrackShape resolveShapeFromLook(Direction normal, Vec3 worldLook) {
    Vec3 local = toLocalVector(normal, worldLook);
    double lx = local.x;
    double lz = local.z;
    if (lx * lx + lz * lz < 1e-4) {
      Vec3 fallback =
          normal == Direction.DOWN ? new Vec3(1, 0, 0) : toLocalVector(normal, new Vec3(0, 1, 0));
      lx = fallback.x;
      lz = fallback.z;
    }
    Vec3 projected = new Vec3(lx, 0, lz).normalize();
    TrackShape best = TrackShape.XO;
    double bestScore = Double.NEGATIVE_INFINITY;
    for (TrackShape shape : IN_PLANE_SHAPES) {
      double score = Math.abs(shape.getAxes().getFirst().normalize().dot(projected));
      if (score > bestScore) {
        bestScore = score;
        best = shape;
      }
    }
    return best;
  }

  public static boolean hasSupport(BlockGetter level, BlockPos pos, Direction face) {
    if (face == Direction.UP) {
      return true;
    }
    BlockPos support = pos.relative(face.getOpposite());
    BlockState state = level.getBlockState(support);
    if (state.getBlock() instanceof ITrackBlock) {
      return false;
    }
    return !state.getCollisionShape(level, support).isEmpty();
  }

  public static List<TrackShape> decomposeLanes(TrackShape shape) {
    return switch (shape) {
      case XO, ZO, PD, ND -> List.of(shape);
      case CR_O -> List.of(TrackShape.XO, TrackShape.ZO);
      case CR_D -> List.of(TrackShape.PD, TrackShape.ND);
      case CR_PDX -> List.of(TrackShape.XO, TrackShape.PD);
      case CR_PDZ -> List.of(TrackShape.ZO, TrackShape.PD);
      case CR_NDX -> List.of(TrackShape.XO, TrackShape.ND);
      case CR_NDZ -> List.of(TrackShape.ZO, TrackShape.ND);
      default -> List.of();
    };
  }

  public static boolean isInPlane(TrackShape shape) {
    return !decomposeLanes(shape).isEmpty();
  }

  public static TrackShape matchShape(Direction normal, Vec3 worldAxis) {
    Vec3 local = toLocalVector(normal, worldAxis);
    Vec3 flat = new Vec3(local.x, 0, local.z);
    if (flat.lengthSqr() < 1e-10) {
      return null;
    }
    flat = flat.normalize();
    TrackShape best = null;
    double bestDot = -1;
    for (TrackShape shape : IN_PLANE_SHAPES) {
      double dot = Math.abs(shape.getAxes().getFirst().normalize().dot(flat));
      if (dot > bestDot) {
        bestDot = dot;
        best = shape;
      }
    }
    return bestDot > 0.999 ? best : null;
  }

  public static Vec3 nearestAxis(List<Vec3> axes, Vec3 reference) {
    if (axes.isEmpty()) {
      return Vec3.ZERO;
    }
    Vec3 ref = reference.lengthSqr() > 1e-12 ? reference.normalize() : Vec3.ZERO;
    Vec3 best = axes.getFirst();
    double bestScore = Double.NEGATIVE_INFINITY;
    for (Vec3 candidate : axes) {
      double score = candidate.lengthSqr() > 1e-12 ? Math.abs(candidate.normalize().dot(ref)) : -1;
      if (score > bestScore) {
        bestScore = score;
        best = candidate;
      }
    }
    return best;
  }

  public static Direction normalFromVector(Vec3 vector) {
    if (vector == null || vector.lengthSqr() < 1e-10) {
      return null;
    }
    Vec3 n = vector.normalize();
    for (Direction d : Direction.values()) {
      if (n.distanceToSqr(Vec3.atLowerCornerOf(d.getNormal())) < 1e-6) {
        return d;
      }
    }
    return null;
  }
}
