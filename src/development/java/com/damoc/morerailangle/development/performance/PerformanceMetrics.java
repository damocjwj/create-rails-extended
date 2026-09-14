/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.performance;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Opt-in, development-only counters. Samples never cross a world write or thread boundary. */
public final class PerformanceMetrics {
  public static final ThreadLocal<Sample> ACTIVE = new ThreadLocal<>();
  public static boolean rendering;
  public static long rangeCalls, rangeNanos, lightQueries, cacheHits, cacheMisses;
  public static long modelClears;
  private static final List<String> ROWS = new ArrayList<>();
  public static final List<String> RENDER_ROWS = new ArrayList<>();

  public static final class Sample {
    public long reads, entities, clips, candidates, links;
    public final long started = System.nanoTime();
    public long nanos;
  }

  public static Sample start() {
    var sample = new Sample();
    ACTIVE.set(sample);
    return sample;
  }

  public static Sample stop() {
    var sample = ACTIVE.get();
    sample.nanos = System.nanoTime() - sample.started;
    ACTIVE.remove();
    return sample;
  }

  public static void linkVisits(int count) {
    var sample = ACTIVE.get();
    if (sample != null) sample.links += count;
  }

  public static synchronized void row(
      String scene, String operation, int round, List<Sample> samples) {
    long[] ns = samples.stream().mapToLong(s -> s.nanos).sorted().toArray();
    ROWS.add(
        scene
            + ","
            + operation
            + ","
            + round
            + ","
            + ns.length
            + ","
            + ns[ns.length / 2]
            + ","
            + ns[Math.min(ns.length - 1, (int) Math.ceil(ns.length * .95) - 1)]
            + ","
            + samples.stream().mapToLong(s -> s.reads).sum() / (double) ns.length
            + ","
            + samples.stream().mapToLong(s -> s.entities).sum() / (double) ns.length
            + ","
            + samples.stream().mapToLong(s -> s.clips).sum() / (double) ns.length
            + ","
            + samples.stream().mapToLong(s -> s.candidates).sum() / (double) ns.length
            + ","
            + samples.stream().mapToLong(s -> s.links).sum() / (double) ns.length);
  }

  public static void save() throws IOException {
    Path file = Path.of(System.getProperty("morerailangle.performanceOutput") + ".csv");
    Files.createDirectories(file.getParent());
    var lines = new ArrayList<String>();
    lines.add(
        "scene,operation,round,samples,median_ns,p95_ns,state_reads,entity_reads,clip_calls,candidate_axes,legacy_link_visits");
    lines.addAll(ROWS);
    Files.write(file, lines);
    var render = new ArrayList<String>();
    render.add(
        "scene,round,frames,median_range_cpu_ns_per_frame,p95_range_cpu_ns_per_frame,range_calls,light_queries,model_builds,cache_hits,cache_misses");
    render.addAll(RENDER_ROWS);
    Files.write(
        Path.of(System.getProperty("morerailangle.performanceOutput") + "-render.csv"), render);
  }
}
