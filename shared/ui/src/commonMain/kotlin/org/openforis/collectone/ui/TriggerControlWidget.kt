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
package org.openforis.collectone.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.model.ComponentState
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.FilledTonalButton
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.forms_trigger_acknowledge
import org.openforis.collectone.ui.resources.forms_trigger_acknowledged

@Composable
internal fun TriggerControlWidget(
  control: ComponentState.ControlState,
  controller: FormRunnerViewModel,
) {
  val path = control.canonicalPath
  val dense = isDenseDensity()
  val isAcknowledged = control.fieldState.value?.scalar_value?.string_value == "OK"
  val buttonModifier =
    if (dense) Modifier.fillMaxWidth().heightIn(min = 32.dp) else Modifier.fillMaxWidth()
  val buttonPadding =
    if (dense) PaddingValues(horizontal = 12.dp, vertical = 4.dp) else ButtonDefaults.ContentPadding

  if (isAcknowledged) {
    Button(
      onClick = { controller.clearField(path) },
      modifier = buttonModifier,
      contentPadding = buttonPadding,
    ) {
      Icon(
        imageVector = Icons.Default.Check,
        contentDescription = null,
        modifier = Modifier.size(if (dense) 16.dp else 18.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        stringResource(Res.string.forms_trigger_acknowledged),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        softWrap = false,
      )
    }
  } else {
    FilledTonalButton(
      onClick = { controller.updateString(path, "OK") },
      modifier = buttonModifier,
      contentPadding = buttonPadding,
    ) {
      Text(
        stringResource(Res.string.forms_trigger_acknowledge),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        softWrap = false,
      )
    }
  }
}
