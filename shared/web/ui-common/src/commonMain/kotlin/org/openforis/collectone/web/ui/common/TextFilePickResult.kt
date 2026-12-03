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
package org.openforis.collectone.web.ui.common

import org.openforis.collectone.app.ui.text.UiText

/** Outcome of picking a text file (e.g. GeoJSON or KML) with [openPlatformTextFilePicker]. */
sealed interface TextFilePickResult {
  data class Picked(val fileName: String, val text: String) : TextFilePickResult

  data object Cancelled : TextFilePickResult

  /** The file couldn't be picked or read; [message] says why, in the user's language. */
  data class Failed(val message: UiText) : TextFilePickResult
}
