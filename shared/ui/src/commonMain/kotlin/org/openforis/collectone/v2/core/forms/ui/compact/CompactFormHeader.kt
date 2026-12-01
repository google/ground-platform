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
package org.openforis.collectone.v2.core.forms.ui.compact

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.ui.FormHeaderTitle
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.core.forms.ui.resources.Res
import org.openforis.collectone.v2.core.forms.ui.resources.forms_collapse_all
import org.openforis.collectone.v2.core.forms.ui.resources.forms_expand_all
import org.openforis.collectone.v2.core.forms.ui.resources.forms_progress_answered_of_total

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CompactFormHeader(
  title: String,
  progress: CompactFormProgress,
  languages: List<String>,
  activeLanguage: String,
  onLanguage: ((String) -> Unit)?,
  onExpandAll: () -> Unit,
  onCollapseAll: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FormHeaderTitle(
        title = title,
        subtitle =
          stringResource(
            Res.string.forms_progress_answered_of_total,
            progress.settled,
            progress.total,
          ),
        titleColor = colors.onSurface,
        subtitleColor = colors.onSurfaceVariant,
        modifier = Modifier.weight(1f),
      )
      TextButton(onClick = onExpandAll, contentPadding = PaddingValues(horizontal = 8.dp)) {
        Text(
          stringResource(Res.string.forms_expand_all),
          style = MaterialTheme.typography.labelSmall,
          softWrap = false,
        )
      }
      TextButton(onClick = onCollapseAll, contentPadding = PaddingValues(horizontal = 8.dp)) {
        Text(
          stringResource(Res.string.forms_collapse_all),
          style = MaterialTheme.typography.labelSmall,
          softWrap = false,
        )
      }
    }
    LinearProgressIndicator(
      progress = { progress.fraction.coerceIn(0f, 1f) },
      modifier = Modifier.fillMaxWidth().height(4.dp),
      color = colors.primary,
      trackColor = colors.surfaceContainerHighest,
    )
    if (languages.size > 1 && onLanguage != null) {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        languages.forEach { lang ->
          val active = lang == activeLanguage
          Surface(
            onClick = { onLanguage(lang) },
            shape = CircleShape,
            color = if (active) colors.primary else colors.surfaceContainerHigh,
            contentColor = if (active) colors.onPrimary else colors.onSurfaceVariant,
          ) {
            Text(
              text = lang,
              style = MaterialTheme.typography.labelSmall,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }
      }
    }
  }
}
