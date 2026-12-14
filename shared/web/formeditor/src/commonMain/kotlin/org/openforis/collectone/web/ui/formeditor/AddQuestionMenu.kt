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
package org.openforis.collectone.web.ui.formeditor

import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.ui.text.labelRes
import org.openforis.collectone.ui.SurfaceAlphas
import org.openforis.collectone.ui.controls.DropdownMenuItem

/**
 * Question types that cannot be added to the current form (for example, geometry and media types
 * when **Open in Google Earth** is enabled).
 */
internal val LocalDisabledQuestionTypes = compositionLocalOf { emptySet<EditorQuestionType>() }

/** Dropdown menu listing all question types with their icons for insertion at [atIndex]. */
@Composable
internal fun AddQuestionMenu(
  expanded: Boolean,
  onDismiss: () -> Unit,
  onAdd: (EditorQuestionType, Int?) -> Unit,
  atIndex: Int? = null,
  disabledTypes: Set<EditorQuestionType> = LocalDisabledQuestionTypes.current,
) {
  DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
    EditorQuestionType.entries.forEach { type ->
      val enabled = type !in disabledTypes
      DropdownMenuItem(
        text = { Text(stringResource(type.labelRes)) },
        enabled = enabled,
        leadingIcon = {
          Icon(
            questionTypeIcon(type),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint =
              if (enabled) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = SurfaceAlphas.DISABLED)
              },
          )
        },
        onClick = {
          onAdd(type, atIndex)
          onDismiss()
        },
      )
    }
  }
}
