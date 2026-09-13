/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

/** A frame must publish again: early returns cannot leave a stale HUD behind. */
public final class PreviewState<T> {
  private T current;

  public void begin() {
    current = null;
  }

  public void publish(T snapshot) {
    current = snapshot;
  }

  public T current() {
    return current;
  }
}
