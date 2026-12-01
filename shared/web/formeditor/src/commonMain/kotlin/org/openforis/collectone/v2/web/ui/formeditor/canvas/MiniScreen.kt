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
package org.openforis.collectone.v2.web.ui.formeditor.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.EditorDataset
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_back
import org.openforis.collectone.v2.web.resources.formeditor_next
import org.openforis.collectone.v2.web.resources.formeditor_no_label
import org.openforis.collectone.v2.web.resources.formeditor_untitled_form
import org.openforis.collectone.v2.web.ui.formeditor.activeLanguage
import org.openforis.collectone.v2.web.ui.formeditor.defaultLanguage
import org.openforis.collectone.v2.web.ui.formeditor.text

/** Static, scaled-down mock of how the question screen looks on a device. */
@Composable
internal fun MiniScreen(
  question: EditorQuestion,
  formTitle: String,
  datasets: List<EditorDataset>,
  activeLanguage: String = "en",
  defaultLanguage: String = "en",
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val displayLabel = question.displayLabel(activeLanguage, defaultLanguage)
  val displayHint = question.displayHint(activeLanguage, defaultLanguage)
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(10.dp),
    color = colors.surfaceContainerLowest,
    contentColor = colors.onSurface,
    border = BorderStroke(1.dp, colors.outlineVariant),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .background(colors.primary)
            .padding(horizontal = 8.dp, vertical = 5.dp)
      ) {
        Text(
          text = formTitle.ifBlank { stringResource(Res.string.formeditor_untitled_form) },
          style = MaterialTheme.typography.labelSmall,
          color = colors.onPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Column(
        modifier = Modifier.weight(1f).fillMaxWidth().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text =
            displayLabel.ifBlank { stringResource(Res.string.formeditor_no_label) } +
              if (question.required) " *" else "",
          style = MaterialTheme.typography.labelLarge,
          color = colors.onSurface,
          fontWeight = FontWeight.Bold,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
        )
        if (displayHint.isNotBlank()) {
          Text(
            text = displayHint,
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Spacer(Modifier.height(2.dp))
        MiniWidget(question, datasets, activeLanguage, defaultLanguage)
      }
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        MiniButton(stringResource(Res.string.formeditor_back), filled = false)
        MiniButton(stringResource(Res.string.formeditor_next), filled = true)
      }
    }
  }
}

@Composable
private fun MiniButton(text: String, filled: Boolean) {
  val colors = MaterialTheme.colorScheme
  Box(
    modifier =
      Modifier.clip(RoundedCornerShape(50))
        .background(if (filled) colors.primary else Color.Transparent)
        .border(1.dp, if (filled) colors.primary else colors.outline, RoundedCornerShape(50))
        .padding(horizontal = 10.dp, vertical = 2.dp)
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = if (filled) colors.onPrimary else colors.primary,
    )
  }
}
