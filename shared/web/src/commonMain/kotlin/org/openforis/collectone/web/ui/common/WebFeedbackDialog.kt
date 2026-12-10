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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.openforis.collectone.app.domain.model.FeedbackCategory
import org.openforis.collectone.app.domain.model.FeedbackDraft
import org.openforis.collectone.app.domain.repository.DeviceInfoProvider
import org.openforis.collectone.app.domain.repository.FeedbackRepository
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.FilterChip
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.Switch
import org.openforis.collectone.ui.controls.TextButton

/** Test tag of the web console's Send feedback dialog. */
const val WEB_FEEDBACK_DIALOG_TAG = "web_feedback_dialog"

/**
 * Trigger provided by `WebConsoleApp` so the header overflow menu (`⋮`) can open the web console's
 * in-app feedback dialog from any page.
 */
val LocalOpenWebFeedback: ProvidableCompositionLocal<(() -> Unit)?> = compositionLocalOf { null }

/** Modal dialog for submitting a bug report or improvement suggestion from the web console. */
@Composable
internal fun WebFeedbackDialog(
  feedbackRepository: FeedbackRepository,
  deviceInfoProvider: DeviceInfoProvider,
  uiElementId: String,
  onDismiss: () -> Unit,
  onSubmitted: () -> Unit,
) {
  val scope = rememberCoroutineScope()
  var category by remember { mutableStateOf(FeedbackCategory.BUG) }
  var description by remember { mutableStateOf("") }
  var submitAnonymously by remember { mutableStateOf(false) }
  var isSubmitting by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = { if (!isSubmitting) onDismiss() },
    modifier = Modifier.testTag(WEB_FEEDBACK_DIALOG_TAG),
    title = { Text(text = "Send feedback") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        WebFeedbackCategoryRow(selected = category, onSelect = { category = it })

        OutlinedTextField(
          value = description,
          onValueChange = { if (it.length <= MAX_DESCRIPTION_CHARS) description = it },
          label = { Text("Description (required)") },
          placeholder = { Text("Describe what happened or how this could be improved") },
          minLines = 3,
          maxLines = 6,
          enabled = !isSubmitting,
          modifier = Modifier.fillMaxWidth().testTag("web_feedback_description_field"),
        )

        WebFeedbackAnonymousRow(
          anonymous = submitAnonymously,
          enabled = !isSubmitting,
          onToggle = { submitAnonymously = it },
        )

        errorMessage?.let {
          Text(
            text = it,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          scope.launch {
            isSubmitting = true
            errorMessage = null
            val result = runCatching {
              feedbackRepository.submit(
                FeedbackDraft(
                  category = category,
                  description = description.trim(),
                  uiElementId = uiElementId,
                  diagnostics = deviceInfoProvider.diagnostics(),
                  anonymous = submitAnonymously,
                )
              )
            }
            isSubmitting = false
            if (result.isSuccess) {
              onSubmitted()
            } else {
              errorMessage = "Couldn't save feedback. Please try again."
            }
          }
        },
        enabled = description.isNotBlank() && !isSubmitting,
        modifier = Modifier.testTag("web_feedback_submit_button"),
      ) {
        Text(if (isSubmitting) "Sending…" else "Submit")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("Cancel") }
    },
  )
}

@Composable
private fun WebFeedbackCategoryRow(
  selected: FeedbackCategory,
  onSelect: (FeedbackCategory) -> Unit,
) {
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    FilterChip(
      selected = selected == FeedbackCategory.BUG,
      onClick = { onSelect(FeedbackCategory.BUG) },
      label = { Text("Bug") },
      leadingIcon = {
        Icon(
          imageVector = Icons.Outlined.BugReport,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
      },
    )
    FilterChip(
      selected = selected == FeedbackCategory.IMPROVEMENT,
      onClick = { onSelect(FeedbackCategory.IMPROVEMENT) },
      label = { Text("Improvement") },
      leadingIcon = {
        Icon(
          imageVector = Icons.Outlined.Lightbulb,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
      },
    )
  }
}

@Composable
private fun WebFeedbackAnonymousRow(
  anonymous: Boolean,
  enabled: Boolean,
  onToggle: (Boolean) -> Unit,
) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(
        modifier = Modifier.weight(1f).padding(end = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(text = "Submit anonymously", style = MaterialTheme.typography.bodyMedium)
        Text(
          text =
            if (anonymous) {
              "Your email will not be recorded with this report."
            } else {
              "Your email will be saved so we can follow up."
            },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Switch(
        checked = anonymous,
        onCheckedChange = onToggle,
        enabled = enabled,
        modifier = Modifier.testTag("web_feedback_anonymous_switch"),
      )
    }
  }
}

private const val MAX_DESCRIPTION_CHARS = 4_000
