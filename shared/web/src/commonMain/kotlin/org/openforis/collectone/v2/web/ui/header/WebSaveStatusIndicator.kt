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
package org.openforis.collectone.v2.web.ui.header

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.SaveStatus
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.web_not_saved
import org.openforis.collectone.v2.web.resources.web_saved
import org.openforis.collectone.v2.web.resources.web_saving

/**
 * Small save status indicator: "Saving…" with a 14dp spinner while [saveStatus] is
 * [SaveStatus.SAVING], "Not saved" with an error icon while it is [SaveStatus.FAILED], "Saved" with
 * a check icon briefly (2.5s) after a save finishes without failing ([showsSavedConfirmation]), and
 * nothing otherwise.
 */
@Composable
fun WebSaveStatusIndicator(
  saveStatus: SaveStatus,
  modifier: Modifier = Modifier,
) {
  var showSaved by remember { mutableStateOf(false) }
  var previous by remember { mutableStateOf(saveStatus) }

  LaunchedEffect(saveStatus) {
    val finishedSaving = showsSavedConfirmation(previous, saveStatus)
    previous = saveStatus
    showSaved = finishedSaving
    if (finishedSaving) {
      delay(SAVED_CONFIRMATION_MILLIS)
      showSaved = false
    }
  }

  when {
    saveStatus == SaveStatus.SAVING ->
      SaveStatusRow(modifier, text = stringResource(Res.string.web_saving)) {
        CircularProgressIndicator(
          modifier = Modifier.size(14.dp),
          strokeWidth = 2.dp,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    saveStatus == SaveStatus.FAILED ->
      SaveStatusRow(
        modifier,
        text = stringResource(Res.string.web_not_saved),
        color = MaterialTheme.colorScheme.error,
      ) {
        Icon(
          imageVector = Icons.Outlined.ErrorOutline,
          contentDescription = null,
          modifier = Modifier.size(14.dp),
          tint = MaterialTheme.colorScheme.error,
        )
      }
    showSaved ->
      SaveStatusRow(modifier, text = stringResource(Res.string.web_saved)) {
        Icon(
          imageVector = Icons.Outlined.Check,
          contentDescription = null,
          modifier = Modifier.size(14.dp),
          tint = MaterialTheme.colorScheme.primary,
        )
      }
  }
}

/** How long the header confirms "Saved" after a save finishes. */
internal const val SAVED_CONFIRMATION_MILLIS = 2_500L

/** One [WebSaveStatusIndicator] state: a 14dp [icon] and its [text]. */
@Composable
private fun SaveStatusRow(
  modifier: Modifier,
  text: String,
  color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
  icon: @Composable () -> Unit,
) {
  Row(
    modifier = modifier.padding(horizontal = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    icon()
    Text(text = text, style = MaterialTheme.typography.labelSmall, color = color)
  }
}
