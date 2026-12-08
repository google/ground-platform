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
package org.openforis.collectone.core.forms.ui.compact

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.ui.resources.Res
import org.openforis.collectone.core.forms.ui.resources.forms_status_answered
import org.openforis.collectone.core.forms.ui.resources.forms_status_needs_attention
import org.openforis.collectone.core.forms.ui.resources.forms_status_pending
import org.openforis.collectone.core.forms.ui.resources.forms_status_skipped

/**
 * Status icon at the left of a [CompactQuestionCard]. Unanswered (`PENDING`) cards render a filled
 * neutral circle displaying the 1-based [questionNumber] (when supplied) so it reads as a step
 * badge instead of an unchecked radio button; answered cards keep the filled checkmark circle.
 */
@Composable
fun CompactStatusIcon(
  status: CompactQuestionStatus,
  size: Dp = 20.dp,
  questionNumber: Int? = null,
) {
  val colors = MaterialTheme.colorScheme
  val description =
    when (status) {
      CompactQuestionStatus.ANSWERED -> stringResource(Res.string.forms_status_answered)
      CompactQuestionStatus.SKIPPED -> stringResource(Res.string.forms_status_skipped)
      CompactQuestionStatus.PENDING -> stringResource(Res.string.forms_status_pending)
      CompactQuestionStatus.INVALID -> stringResource(Res.string.forms_status_needs_attention)
    }
  when (status) {
    CompactQuestionStatus.ANSWERED ->
      Icon(
        imageVector = Icons.Filled.CheckCircle,
        contentDescription = description,
        tint = colors.primary,
        modifier = Modifier.size(size),
      )
    CompactQuestionStatus.INVALID ->
      Icon(
        imageVector = Icons.Filled.Warning,
        contentDescription = description,
        tint = colors.error,
        modifier = Modifier.size(size),
      )
    CompactQuestionStatus.SKIPPED -> StatusRing(colors.outline, size, description, slashed = true)
    CompactQuestionStatus.PENDING ->
      if (questionNumber != null) {
        QuestionNumberBadge(number = questionNumber, size = size, description = description)
      } else {
        StatusRing(colors.outline, size, description, slashed = false)
      }
  }
}

/** Filled grey circle displaying the centered 1-based question [number] for unanswered cards. */
@Composable
private fun QuestionNumberBadge(number: Int, size: Dp, description: String) {
  val colors = MaterialTheme.colorScheme
  val label = number.toString()
  // Intentional micro-badge sizing: 1–3 digit numbers must stay centered inside a 20dp circle.
  val fontSize =
    when {
      label.length >= 3 -> 8.5.sp
      label.length == 2 -> 9.5.sp
      else -> 11.sp
    }
  val horizontalPadding = if (label.length >= 3) 4.dp else 0.dp
  Box(
    modifier =
      Modifier.height(size)
        .widthIn(min = size)
        .background(color = colors.surfaceContainerHighest, shape = CircleShape)
        .padding(horizontal = horizontalPadding)
        .testTag("compact_question_number_$number")
        .semantics { contentDescription = description },
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style =
        MaterialTheme.typography.labelSmall.copy(
          fontSize = fontSize,
          lineHeight = fontSize,
          fontWeight = FontWeight.Bold,
        ),
      color = colors.onSurfaceVariant,
      textAlign = TextAlign.Center,
      maxLines = 1,
      softWrap = false,
    )
  }
}

/** Ring for skipped questions (diagonal bar) and fallback when no question number is given. */
@Composable
private fun StatusRing(color: Color, size: Dp, description: String, slashed: Boolean) {
  Canvas(modifier = Modifier.size(size).semantics { contentDescription = description }) {
    val stroke = 2.dp.toPx()
    val radius = (this.size.minDimension - stroke) / 2f
    drawCircle(color = color, radius = radius, style = Stroke(width = stroke))
    if (slashed) {
      val inset = radius * 0.42f
      drawLine(
        color = color,
        start = Offset(center.x - inset, center.y + inset),
        end = Offset(center.x + inset, center.y - inset),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
      )
    }
  }
}
