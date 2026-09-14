/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.development.performance;

import java.nio.file.Path;
import java.util.*;
import jdk.jfr.consumer.RecordingFile;

/** Offline sampled-allocation attribution; weights are estimates, not exact allocation counts. */
public final class AllocationSummary {
  public static void main(String[] args) throws Exception {
    for (String path : args) {
      Map<String, long[]> groups = new HashMap<>();
      try (var recording = new RecordingFile(Path.of(path))) {
        while (recording.hasMoreEvents()) {
          var event = recording.readEvent();
          if (!event.getEventType().getName().equals("jdk.ObjectAllocationSample")
              || event.getStackTrace() == null) continue;
          for (var frame : event.getStackTrace().getFrames()) {
            var method = frame.getMethod();
            String type = method.getType().getName();
            if (!type.startsWith("com.damoc.morerailangle.")
                || type.contains(".development.")
                || type.contains(".validation.")) continue;
            String key =
                type + "." + method.getName() + " -> " + event.getClass("objectClass").getName();
            var stats = groups.computeIfAbsent(key, k -> new long[2]);
            stats[0]++;
            stats[1] += event.getLong("weight");
            break;
          }
        }
      }
      System.out.println(path + " (sample count / estimated weight bytes)");
      groups.entrySet().stream()
          .sorted((a, b) -> Long.compare(b.getValue()[1], a.getValue()[1]))
          .limit(15)
          .forEach(e -> System.out.println(Arrays.toString(e.getValue()) + " " + e.getKey()));
    }
  }
}
