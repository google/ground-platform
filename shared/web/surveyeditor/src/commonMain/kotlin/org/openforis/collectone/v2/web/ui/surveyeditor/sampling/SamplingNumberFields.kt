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
package org.openforis.collectone.v2.web.ui.surveyeditor.sampling

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.surveyeditor_sampling_enter_number_at_least
import org.openforis.collectone.v2.web.resources.surveyeditor_sampling_enter_whole_number_at_least
import org.openforis.collectone.v2.web.resources.surveyeditor_sampling_enter_whole_number_range
import org.openforis.collectone.v2.web.ui.surveyeditor.area.text

/** A text field for a decimal number ≥ [min]; invalid text is shown as an error and not applied. */
@Composable
internal fun DecimalField(
  label: String,
  value: Double,
  onValue: (Double) -> Unit,
  modifier: Modifier = Modifier,
  min: Double = 0.0,
  enabled: Boolean = true,
  supportingText: String? = null,
) {
  var text by remember { mutableStateOf(formatNumber(value)) }
  LaunchedEffect(value) { if (text.toDoubleOrNull() != value) text = formatNumber(value) }
  val parsed = text.toDoubleOrNull()
  val valid = parsed != null && parsed >= min
  val invalidText =
    stringResource(Res.string.surveyeditor_sampling_enter_number_at_least, formatNumber(min))
  OutlinedTextField(
    value = text,
    onValueChange = { t ->
      text = t
      t.toDoubleOrNull()?.takeIf { it >= min }?.let(onValue)
    },
    enabled = enabled,
    label = { Text(label) },
    singleLine = true,
    isError = enabled && !valid,
    supportingText =
      when {
        enabled && !valid -> ({ Text(invalidText) })
        supportingText != null -> ({ Text(supportingText) })
        else -> null
      },
    modifier = modifier.fillMaxWidth(),
  )
}

/** A text field for a whole number in [min]..[max]; invalid text isn't applied. */
@Composable
internal fun IntegerField(
  label: String,
  value: Long,
  onValue: (Long) -> Unit,
  modifier: Modifier = Modifier,
  min: Long = 0,
  max: Long = Long.MAX_VALUE,
  enabled: Boolean = true,
  supportingText: String? = null,
) {
  var text by remember { mutableStateOf(value.toString()) }
  LaunchedEffect(value) { if (text.toLongOrNull() != value) text = value.toString() }
  val parsed = text.toLongOrNull()
  val valid = parsed != null && parsed in min..max
  val invalidText =
    if (max == Long.MAX_VALUE) {
      stringResource(Res.string.surveyeditor_sampling_enter_whole_number_at_least, min.toString())
    } else {
      stringResource(
        Res.string.surveyeditor_sampling_enter_whole_number_range,
        min.toString(),
        max.toString(),
      )
    }
  OutlinedTextField(
    value = text,
    onValueChange = { t ->
      text = t
      t.toLongOrNull()?.takeIf { it in min..max }?.let(onValue)
    },
    enabled = enabled,
    label = { Text(label) },
    singleLine = true,
    isError = enabled && !valid,
    supportingText =
      when {
        enabled && !valid -> ({ Text(invalidText) })
        supportingText != null -> ({ Text(supportingText) })
        else -> null
      },
    modifier = modifier.fillMaxWidth(),
  )
}

internal fun formatNumber(v: Double): String =
  if (v == kotlin.math.floor(v) && kotlin.math.abs(v) < 1e15) v.toLong().toString()
  else v.toString()

/** Small info line used by the Add Map layer dialog and elsewhere. */
@Composable
internal fun InfoLine(text: String) {
  Row(verticalAlignment = Alignment.Top) {
    Icon(
      Icons.Outlined.Info,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(16.dp),
    )
    Spacer(Modifier.width(6.dp))
    Text(
      text,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
