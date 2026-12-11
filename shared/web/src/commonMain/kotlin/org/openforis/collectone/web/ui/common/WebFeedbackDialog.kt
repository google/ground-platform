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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.openforis.collectone.app.domain.model.CapturedScreenshot
import org.openforis.collectone.app.domain.model.DeviceDiagnostics
import org.openforis.collectone.app.domain.model.FeedbackCategory
import org.openforis.collectone.app.domain.model.FeedbackDraft
import org.openforis.collectone.app.domain.repository.DeviceInfoProvider
import org.openforis.collectone.app.domain.repository.FeedbackRepository
import org.openforis.collectone.app.ui.common.decodeScreenshotBitmap
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.FilterChip
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.Switch
import org.openforis.collectone.ui.controls.TextButton
import org.openforis.collectone.ui.controls.clickable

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
  screenshot: CapturedScreenshot? = null,
  reporterName: String = "",
  reporterEmail: String = "",
  onDismiss: () -> Unit,
  onSubmitted: () -> Unit,
) {
  val scope = rememberCoroutineScope()
  val diagnostics = remember(deviceInfoProvider) { deviceInfoProvider.diagnostics() }
  var category by remember { mutableStateOf(FeedbackCategory.BUG) }
  var description by remember { mutableStateOf("") }
  var attachScreenshot by remember(screenshot) { mutableStateOf(screenshot != null) }
  var submitAnonymously by remember { mutableStateOf(false) }
  var isSubmitting by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  val screenshotPreview =
    remember(screenshot) { screenshot?.let { decodeScreenshotBitmap(it.bytes) } }

  AlertDialog(
    onDismissRequest = { if (!isSubmitting) onDismiss() },
    modifier = Modifier.testTag(WEB_FEEDBACK_DIALOG_TAG),
    title = { Text(text = "Send feedback") },
    text = {
      WebFeedbackDialogBody(
        state =
          WebFeedbackDialogBodyState(
            category = category,
            description = description,
            hasScreenshot = screenshot != null,
            attachScreenshot = attachScreenshot,
            screenshotPreview = screenshotPreview,
            submitAnonymously = submitAnonymously,
            isSubmitting = isSubmitting,
            uiElementId = uiElementId,
            diagnostics = diagnostics,
            reporterName = reporterName,
            reporterEmail = reporterEmail,
            errorMessage = errorMessage,
          ),
        actions =
          WebFeedbackDialogBodyActions(
            onSelectCategory = { category = it },
            onDescriptionChange = { if (it.length <= MAX_DESCRIPTION_CHARS) description = it },
            onToggleScreenshot = { attachScreenshot = it },
            onToggleAnonymous = { submitAnonymously = it },
          ),
      )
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
                  diagnostics = diagnostics,
                  screenshot = if (attachScreenshot) screenshot else null,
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

private data class WebFeedbackDialogBodyState(
  val category: FeedbackCategory,
  val description: String,
  val hasScreenshot: Boolean,
  val attachScreenshot: Boolean,
  val screenshotPreview: ImageBitmap?,
  val submitAnonymously: Boolean,
  val isSubmitting: Boolean,
  val uiElementId: String,
  val diagnostics: DeviceDiagnostics,
  val reporterName: String,
  val reporterEmail: String,
  val errorMessage: String?,
)

private data class WebFeedbackDialogBodyActions(
  val onSelectCategory: (FeedbackCategory) -> Unit,
  val onDescriptionChange: (String) -> Unit,
  val onToggleScreenshot: (Boolean) -> Unit,
  val onToggleAnonymous: (Boolean) -> Unit,
)

@Composable
private fun WebFeedbackDialogBody(
  state: WebFeedbackDialogBodyState,
  actions: WebFeedbackDialogBodyActions,
) {
  Column(
    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    WebFeedbackCategoryRow(selected = state.category, onSelect = actions.onSelectCategory)

    OutlinedTextField(
      value = state.description,
      onValueChange = actions.onDescriptionChange,
      label = { Text("Description (required)") },
      placeholder = { Text("Describe what happened or how this could be improved") },
      minLines = 3,
      maxLines = 6,
      enabled = !state.isSubmitting,
      modifier = Modifier.fillMaxWidth().testTag("web_feedback_description_field"),
    )

    if (state.hasScreenshot) {
      WebFeedbackScreenshotRow(
        attached = state.attachScreenshot,
        enabled = !state.isSubmitting,
        onToggle = actions.onToggleScreenshot,
        preview = state.screenshotPreview,
      )
    }

    WebFeedbackAnonymousRow(
      anonymous = state.submitAnonymously,
      enabled = !state.isSubmitting,
      onToggle = actions.onToggleAnonymous,
    )

    WebFeedbackDiagnosticsCard(
      uiElementId = state.uiElementId,
      diagnostics = state.diagnostics,
      reporterName = state.reporterName,
      reporterEmail = state.reporterEmail,
      includeIdentity = !state.submitAnonymously,
    )

    state.errorMessage?.let {
      Text(
        text = it,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
      )
    }
  }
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
private fun WebFeedbackScreenshotRow(
  attached: Boolean,
  enabled: Boolean,
  onToggle: (Boolean) -> Unit,
  preview: ImageBitmap?,
) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(text = "Attach screenshot", style = MaterialTheme.typography.bodyMedium)
        Switch(
          checked = attached,
          onCheckedChange = onToggle,
          enabled = enabled,
          modifier = Modifier.testTag("web_feedback_screenshot_switch"),
        )
      }
      if (attached && preview != null) {
        Image(
          bitmap = preview,
          contentDescription = "Captured screenshot preview",
          contentScale = ContentScale.Fit,
          modifier =
            Modifier.fillMaxWidth()
              .height(140.dp)
              .clip(MaterialTheme.shapes.small)
              .border(
                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                MaterialTheme.shapes.small,
              )
              .testTag("web_feedback_screenshot_preview"),
        )
      }
    }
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
              "Your name and email will not be recorded with this report."
            } else {
              "Your name and email will be saved so we can follow up."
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

@Composable
private fun WebFeedbackDiagnosticsCard(
  uiElementId: String,
  diagnostics: DeviceDiagnostics,
  reporterName: String,
  reporterEmail: String,
  includeIdentity: Boolean,
) {
  var expanded by remember { mutableStateOf(false) }

  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier.fillMaxWidth().testTag("web_feedback_diagnostics_card"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(12.dp)
            .testTag("web_feedback_diagnostics_toggle"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Diagnostics included",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Icon(
          imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
          contentDescription = if (expanded) "Collapse diagnostics" else "Expand diagnostics",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(20.dp),
        )
      }
      if (expanded) {
        Column(
          modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (includeIdentity && reporterName.isNotBlank()) {
            WebDiagnosticLine(label = "Name", value = reporterName)
          }
          if (includeIdentity && reporterEmail.isNotBlank()) {
            WebDiagnosticLine(label = "Email", value = reporterEmail)
          }
          WebDiagnosticLine(label = "Element", value = uiElementId)
          diagnostics.platform?.let {
            WebDiagnosticLine(label = "Platform", value = it.displayName)
          }
          WebDiagnosticLine(label = "Device", value = diagnostics.deviceName)
          WebDiagnosticLine(label = "OS", value = diagnostics.osVersion)
          WebDiagnosticLine(label = "App version", value = diagnostics.appVersion)
          if (diagnostics.buildNumber.isNotBlank()) {
            WebDiagnosticLine(label = "Build", value = diagnostics.buildNumber)
          }
        }
      }
    }
  }
}

@Composable
private fun WebDiagnosticLine(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.width(12.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

private const val MAX_DESCRIPTION_CHARS = 4_000
