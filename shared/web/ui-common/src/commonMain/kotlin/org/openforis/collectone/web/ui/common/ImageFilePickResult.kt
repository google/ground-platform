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

/**
 * Outcome of picking an image file (e.g. an organization logo) with [openPlatformImageFilePicker].
 */
sealed interface ImageFilePickResult {
  /** The chosen image, resized and encoded as a `data:image/...;base64,...` URI. */
  data class Picked(val fileName: String, val dataUrl: String) : ImageFilePickResult

  data object Cancelled : ImageFilePickResult

  /** The file couldn't be picked or decoded; [message] says why, in the user's language. */
  data class Failed(val message: UiText) : ImageFilePickResult
}
