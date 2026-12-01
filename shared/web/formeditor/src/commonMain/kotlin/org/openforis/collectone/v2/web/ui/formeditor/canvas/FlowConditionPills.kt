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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.editor.FlowEdge
import org.openforis.collectone.v2.app.domain.model.editor.FlowEdgeKind
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_condition_pill
import org.openforis.collectone.v2.web.ui.formeditor.FormEditorUiState
import org.openforis.collectone.v2.web.ui.formeditor.form
import org.openforis.collectone.v2.web.ui.formeditor.text

/** The condition of each conditional flow edge, on a pill halfway along the edge. */
@Composable
internal fun FlowConditionPills(
  uiState: FormEditorUiState,
  edges: List<FlowEdge>,
  layout: FlowLayout,
) {
  val form = uiState.form
  val colors = MaterialTheme.colorScheme
  edges
    .filter { it.kind == FlowEdgeKind.CONDITIONAL }
    .forEach { edge ->
      val targetQ = form.questions.getOrNull(edge.to - 1)
      val section = targetQ?.let { form.section(it.sectionId) }
      val relevance = targetQ?.relevance ?: section?.relevance
      if (relevance != null) {
        val pillText =
          if (relevance.value.isNotBlank()) {
            stringResource(
              Res.string.formeditor_condition_pill,
              stringResource(relevance.operator.labelRes),
              relevance.value,
            )
          } else stringResource(relevance.operator.labelRes)
        val pillX =
          (layout.slotX(edge.from) + layout.width(edge.from) + layout.slotX(edge.to)) / 2 - 32.dp
        val pillY = (layout.slotY(edge.from) + layout.slotY(edge.to)) / 2 + (CardHeight / 2) - 12.dp
        Surface(
          modifier = Modifier.offset(pillX, pillY),
          shape = RoundedCornerShape(12.dp),
          color = colors.surfaceContainerHighest,
          border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.7f)),
          shadowElevation = 2.dp,
        ) {
          Text(
            text = pillText,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.primary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
          )
        }
      }
    }
}
