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
package org.openforis.collectone.web.ui.formeditor.properties

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Whether "Advanced" sections are expanded, shared by every Advanced section in the editor.
 *
 * Sections start collapsed (unless their settings are customized or have issues). Expanding or
 * collapsing one does the same to all of them for the rest of the session.
 */
object AdvancedDisclosure {
  /** Explicit choice, or `null` if the user hasn't toggled any Advanced section yet. */
  var expanded: Boolean? by mutableStateOf(null)

  /** Whether a section is expanded; [autoExpand] applies until the user toggles one. */
  fun isExpanded(autoExpand: Boolean): Boolean = expanded ?: autoExpand

  fun toggle(autoExpand: Boolean) {
    expanded = !isExpanded(autoExpand)
  }
}
