/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

/** All measurements are GUI units; the font renderer performs wrapping first. */
public record PreviewHudLayout(int x, int y, int width, int height) {
  public static final int PADDING = 5;

  public static int textWidth(int screenWidth) {
    return Math.max(1, screenWidth - 18);
  }

  public static PreviewHudLayout fit(
      int screenWidth, int screenHeight, int textWidth, int textHeight) {
    int width = Math.min(Math.max(0, screenWidth), textWidth + 2 * PADDING);
    int height = Math.min(Math.max(0, screenHeight), textHeight + 2 * PADDING);
    return new PreviewHudLayout(
        Math.max(0, (screenWidth - width) / 2),
        Math.max(0, screenHeight - 90 - height),
        width,
        height);
  }
}
