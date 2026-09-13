/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.client;

import java.util.Objects;

/** Session and single-result cache share one explicit lifetime. */
public final class PreviewSession<C, K, V> {
  private C context;
  private boolean rational;
  private K key;
  private V value;

  public boolean enter(C next, boolean nextRational) {
    if (Objects.equals(context, next) && rational == nextRational) return false;
    clear();
    context = next;
    rational = nextRational;
    return true;
  }

  public V get(K requested) {
    return Objects.equals(key, requested) ? value : null;
  }

  public void put(K key, V value) {
    this.key = key;
    this.value = value;
  }

  public void clear() {
    context = null;
    key = null;
    value = null;
    rational = false;
  }
}
