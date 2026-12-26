/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.track.spatial;

import com.simibubi.create.content.trains.graph.TrackEdge;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 3D carriage-envelope intersection detector for wall, ceiling, and twisting track edges. Keeps
 * grade-separated overpasses clear while registering same-wall crossings and spatial conflicts.
 */
public final class SpatialIntersections {
  private static final double LATERAL_CLEARANCE = 1.25;
  private static final double NORMAL_MIN = -0.5;
  private static final double NORMAL_MAX = 2.75;
  private static final double CENTER_CLEARANCE = 0.75;
  private static final double SHARED_NODE_MARGIN = 0.75;
  private static final double DEDUPE_DISTANCE = 1.5;

  private SpatialIntersections() {}

  public static Collection<double[]> find(TrackEdge a, TrackEdge b) {
    List<double[]> hits = new ArrayList<>();
    if (a.isInterDimensional() || b.isInterDimensional()) {
      return hits;
    }
    double lenA = a.getLength();
    double lenB = b.getLength();
    if (lenA < 1e-6 || lenB < 1e-6) {
      return hits;
    }
    AABB boxA = edgeBounds(a).inflate(2.75);
    AABB boxB = edgeBounds(b).inflate(2.75);
    if (!boxA.intersects(boxB)) {
      return hits;
    }

    int na = Math.max(1, (int) Math.ceil(lenA * 2.0));
    int nb = Math.max(1, (int) Math.ceil(lenB * 2.0));
    Vec3[] pa = samplePositions(a, na);
    Vec3[] pb = samplePositions(b, nb);
    Vec3[] normA = sampleNormals(a, na);
    Vec3[] normB = sampleNormals(b, nb);
    Vec3[] tanA = sampleTangents(pa);
    Vec3[] tanB = sampleTangents(pb);

    boolean shareStartA = a.node1 == b.node1 || a.node1 == b.node2;
    boolean shareEndA = a.node2 == b.node1 || a.node2 == b.node2;
    boolean shareStartB = b.node1 == a.node1 || b.node1 == a.node2;
    boolean shareEndB = b.node2 == a.node1 || b.node2 == a.node2;

    double bestDist = Double.POSITIVE_INFINITY;
    List<double[]> candidates = new ArrayList<>();
    for (int i = 0; i <= na; i++) {
      double da = (i / (double) na) * lenA;
      if ((shareStartA && da < SHARED_NODE_MARGIN)
          || (shareEndA && lenA - da < SHARED_NODE_MARGIN)) {
        continue;
      }
      for (int j = 0; j <= nb; j++) {
        double db = (j / (double) nb) * lenB;
        if ((shareStartB && db < SHARED_NODE_MARGIN)
            || (shareEndB && lenB - db < SHARED_NODE_MARGIN)) {
          continue;
        }
        Vec3 diff = pb[j].subtract(pa[i]);
        double distSq = diff.lengthSqr();
        if (distSq > 9.0) {
          continue;
        }
        if (distSq < CENTER_CLEARANCE * CENTER_CLEARANCE
            || (insideEnvelope(diff, tanA[i], normA[i])
                && insideEnvelope(diff.scale(-1.0), tanB[j], normB[j]))) {
          candidates.add(new double[] {da, db, distSq});
        }
      }
    }

    candidates.sort((x, y) -> Double.compare(x[2], y[2]));
    for (double[] candidate : candidates) {
      double da = candidate[0];
      double db = candidate[1];
      boolean duplicate = false;
      for (double[] existing : hits) {
        if (Math.abs(existing[0] - da) < DEDUPE_DISTANCE
            && Math.abs(existing[1] - db) < DEDUPE_DISTANCE) {
          duplicate = true;
          break;
        }
      }
      if (!duplicate) {
        hits.add(new double[] {da, db});
      }
    }
    return hits;
  }

  private static boolean insideEnvelope(Vec3 offset, Vec3 tangent, Vec3 normal) {
    double n = offset.dot(normal);
    if (n < NORMAL_MIN || n > NORMAL_MAX) {
      return false;
    }
    Vec3 lateral = normal.cross(tangent);
    double latLen = lateral.length();
    if (latLen < 1e-6) {
      return offset.lengthSqr() < CENTER_CLEARANCE * CENTER_CLEARANCE;
    }
    double l = Math.abs(offset.dot(lateral) / latLen);
    double f = Math.abs(offset.dot(tangent));
    return l < LATERAL_CLEARANCE && f < 0.75;
  }

  private static AABB edgeBounds(TrackEdge edge) {
    if (edge.isTurn()) {
      return edge.getTurn().getBounds();
    }
    return new AABB(edge.node1.getLocation().getLocation(), edge.node2.getLocation().getLocation());
  }

  private static Vec3[] samplePositions(TrackEdge edge, int segments) {
    Vec3[] pts = new Vec3[segments + 1];
    for (int i = 0; i <= segments; i++) {
      pts[i] = edge.getPosition(null, i / (double) segments);
    }
    return pts;
  }

  private static Vec3[] sampleNormals(TrackEdge edge, int segments) {
    Vec3[] normals = new Vec3[segments + 1];
    for (int i = 0; i <= segments; i++) {
      normals[i] = edge.getNormal(null, i / (double) segments).normalize();
    }
    return normals;
  }

  private static Vec3[] sampleTangents(Vec3[] pts) {
    Vec3[] tans = new Vec3[pts.length];
    for (int i = 0; i < pts.length; i++) {
      Vec3 prev = pts[Math.max(0, i - 1)];
      Vec3 next = pts[Math.min(pts.length - 1, i + 1)];
      Vec3 d = next.subtract(prev);
      tans[i] = d.lengthSqr() < 1e-12 ? new Vec3(1, 0, 0) : d.normalize();
    }
    return tans;
  }
}
