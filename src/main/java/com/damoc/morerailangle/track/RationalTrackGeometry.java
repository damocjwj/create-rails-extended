/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Physical rail, hit testing and graph ports share this exact primitive geometry. */
public final class RationalTrackGeometry {
  /** Immutable junction collar. Straight-link growth must never move these curve ports. */
  public static final double CORE_HALF_LENGTH = .5;

  public static double halfLength(RationalAxis axis) {
    return CORE_HALF_LENGTH;
  }

  public static double horizontalReach(RationalAxis axis) {
    return horizontalReach(axis, HALF_WIDTH);
  }

  public static double horizontalReach(RationalAxis axis, double halfWidth) {
    Vec3 side = new Vec3(-axis.unit(1).z, 0, axis.unit(1).x);
    return Math.max(
        Math.abs(axis.dx()) / 2.0 + Math.abs(side.x) * halfWidth,
        Math.abs(axis.dz()) / 2.0 + Math.abs(side.z) * halfWidth);
  }

  public static final double HALF_WIDTH = TrackStyle.STANDARD.halfWidth();
  public static final double HEIGHT = TrackStyle.STANDARD.height();
  private static final double MAXIMUM_REACH =
      java.util.Arrays.stream(RationalAxis.values())
          .mapToDouble(a -> horizontalReach(a, TrackStyle.MAX_HALF_WIDTH))
          .max()
          .orElse(2);

  public static double maximumReach() {
    return MAXIMUM_REACH;
  }

  public record Span(double negative, double positive) {
    public double length() {
      return negative + positive;
    }

    public double offset() {
      return (positive - negative) / 2;
    }
  }

  public static final Span CORE_SPAN = new Span(CORE_HALF_LENGTH, CORE_HALF_LENGTH);

  public static Span span(RationalAxis axis, int mask) {
    return new Span(
        (mask & 1) != 0 ? axis.length() / 2 : CORE_HALF_LENGTH,
        (mask & 2) != 0 ? axis.length() / 2 : CORE_HALF_LENGTH);
  }

  public static Span span(
      net.minecraft.world.level.BlockGetter level, BlockPos pos, RationalAxis axis) {
    return span(axis, RationalStraightLinks.mask(level, pos, axis));
  }

  public static Vec3 modelEnd(BlockPos pos, RationalAxis axis, Span span, int sign) {
    return Vec3.atBottomCenterOf(pos)
        .add(axis.unit(1).scale(sign < 0 ? -span.negative() : span.positive()));
  }

  private RationalTrackGeometry() {}

  /**
   * Oriented rail slab against real block collision boxes, excluding support touching its
   * underside.
   */
  public static boolean clearance(
      net.minecraft.world.level.Level level, BlockPos owner, RationalAxis axis) {
    // Another long node can cover our slab even when its owner is outside our own bounds.
    return clearance(level, owner, axis, span(level, owner, axis));
  }

  public static boolean clearance(
      net.minecraft.world.level.Level level, BlockPos owner, RationalAxis axis, Span span) {
    return clearance(
        level,
        owner,
        axis,
        span,
        TrackStyle.of(TrackStyle.materialAt(level, owner, axis.vector())));
  }

  public static boolean clearance(
      net.minecraft.world.level.Level level,
      BlockPos owner,
      RationalAxis axis,
      Span span,
      TrackStyle style) {
    double reach = horizontalReach(axis, style.halfWidth()) + maximumReach();
    var center = Vec3.atBottomCenterOf(owner);
    for (BlockPos pos :
        BlockPos.betweenClosed(
            BlockPos.containing(center.add(-reach, -1, -reach)),
            BlockPos.containing(center.add(reach, style.height(), reach)))) {
      if (pos.equals(owner)) continue;
      var state = level.getBlockState(pos);
      if (state.canBeReplaced()) continue;
      if (state.getBlock() instanceof com.simibubi.create.content.trains.track.ITrackBlock track) {
        if (pos.getY() != owner.getY()) continue;
        for (Vec3 otherAxis : track.getTrackAxes(level, pos, state)) {
          if (otherAxis.y != 0) continue; // Leave stock slope/curve intersection rules to Create.
          // Different horizontal lanes may cross anywhere, including between owners.
          if (Math.abs(axis.unit(1).dot(otherAxis.normalize())) < 1 - 1e-8) continue;
          var lane = TrackLane.from(otherAxis);
          if (lane == null) continue;
          for (var range : TrackBody.ranges(level, pos, lane)) {
            var otherSpan = range.span();
            Vec3 firstCenter = center.add(axis.unit(1).scale(span.offset()));
            Vec3 secondCenter =
                Vec3.atBottomCenterOf(pos).add(otherAxis.normalize().scale(otherSpan.offset()));
            if (overlaps(
                axis.unit(1).scale(span.length()),
                secondCenter.subtract(firstCenter),
                otherAxis.normalize().scale(otherSpan.length()),
                style.halfWidth(),
                range.style().halfWidth())) return false;
          }
        }
        continue;
      }
      for (var box : state.getCollisionShape(level, pos).toAabbs())
        if (intersects(axis, span, box.move(pos).move(-center.x, -center.y, -center.z), style))
          return false;
    }
    return true;
  }

  /** Positive-area rail overlap; exactly touching end faces are permitted. */
  public static boolean overlaps(Vec3 firstAxis, Vec3 delta, Vec3 secondAxis) {
    return overlaps(firstAxis, delta, secondAxis, HALF_WIDTH, HALF_WIDTH);
  }

  public static boolean overlaps(
      Vec3 firstAxis, Vec3 delta, Vec3 secondAxis, double firstWidth, double secondWidth) {
    Vec3 a = firstAxis.normalize(), b = secondAxis.normalize();
    Vec3 sa = new Vec3(-a.z, 0, a.x), sb = new Vec3(-b.z, 0, b.x);
    for (Vec3 normal : new Vec3[] {a, sa, b, sb}) {
      double extent =
          firstAxis.length() / 2 * Math.abs(a.dot(normal))
              + firstWidth * Math.abs(sa.dot(normal))
              + secondAxis.length() / 2 * Math.abs(b.dot(normal))
              + secondWidth * Math.abs(sb.dot(normal));
      if (Math.abs(delta.dot(normal)) >= extent - 1e-7) return false;
    }
    return true;
  }

  public static boolean intersects(RationalAxis axis, net.minecraft.world.phys.AABB box) {
    return intersects(axis, CORE_SPAN, box);
  }

  public static boolean intersects(
      RationalAxis axis, Span span, net.minecraft.world.phys.AABB box) {
    return intersects(axis, span, box, TrackStyle.STANDARD);
  }

  public static boolean intersects(
      RationalAxis axis, Span span, net.minecraft.world.phys.AABB box, TrackStyle style) {
    Vec3 shift = axis.unit(1).scale(span.offset());
    box = box.move(-shift.x, 0, -shift.z);
    final double epsilon = 1e-7;
    if (box.maxY <= epsilon || box.minY >= style.height() - epsilon) return false;
    Vec3 along = axis.unit(1), side = new Vec3(-along.z, 0, along.x);
    Vec3 center = box.getCenter();
    double ex = box.getXsize() / 2, ez = box.getZsize() / 2, half = span.length() / 2;
    if (Math.abs(center.dot(along))
        >= half + ex * Math.abs(along.x) + ez * Math.abs(along.z) - epsilon) return false;
    if (Math.abs(center.dot(side))
        >= style.halfWidth() + ex * Math.abs(side.x) + ez * Math.abs(side.z) - epsilon)
      return false;
    if (Math.abs(center.x)
        >= ex + half * Math.abs(along.x) + style.halfWidth() * Math.abs(side.x) - epsilon)
      return false;
    return Math.abs(center.z)
        < ez + half * Math.abs(along.z) + style.halfWidth() * Math.abs(side.z) - epsilon;
  }

  public static Vec3 port(BlockPos pos, RationalAxis axis, int sign) {
    return modelEnd(pos, axis, CORE_SPAN, sign);
  }

  /** Axis magnitude may be a primitive vector or a unit tangent; neither changes the core. */
  public static Vec3 corePort(BlockPos pos, Vec3 direction) {
    return Vec3.atBottomCenterOf(pos).add(direction.normalize().scale(CORE_HALF_LENGTH));
  }

  public static Integer primitiveCount(BlockPos start, BlockPos target, RationalAxis axis) {
    int dx = target.getX() - start.getX();
    int dz = target.getZ() - start.getZ();
    if (start.getY() != target.getY() || dx % axis.dx() != 0) return null;
    int k = dx / axis.dx();
    return dz == k * axis.dz() ? k : null;
  }
}
