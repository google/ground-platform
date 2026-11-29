/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package org.openforis.collectone.v2.app.domain.repository

import kotlinx.coroutines.flow.StateFlow

/**
 * The session's notice: one short message at a time (such as "Centered map on …" or a failed
 * sign-in), shown by whichever screen is visible until the next outcome replaces or clears it.
 *
 * Each client session has its own; it isn't stored.
 */
interface NoticeRepository {
  /** The message to show, or `null` when there is none. */
  val notice: StateFlow<String?>

  /** Shows [message], replacing the current notice (or clears it when `null`). */
  fun show(message: String?)

  /**
   * Shows the message [resolve] returns, replacing the current notice. [resolve] may finish after
   * this call returns (a message in the user's language is loaded first); a later [show],
   * [showResolved], or [clear] wins over a message still being resolved.
   */
  fun showResolved(resolve: suspend () -> String)

  /** Clears the current notice. */
  fun clear()
}
