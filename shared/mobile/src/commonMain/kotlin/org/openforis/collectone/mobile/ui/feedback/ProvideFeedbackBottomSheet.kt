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
package org.openforis.collectone.mobile.ui.feedback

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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openforis.collectone.app.domain.model.DeviceDiagnostics
import org.openforis.collectone.app.domain.model.FeedbackCategory
import org.openforis.collectone.app.domain.model.FeedbackDraft
import org.openforis.collectone.ui.ModalBottomSheetOverlay
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.FilterChip
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.Switch
import org.openforis.collectone.ui.controls.TextButton
import org.openforis.collectone.ui.controls.clickable

/**
 * Material 3 bottom sheet for submitting an in-app bug report or improvement suggestion. Displays
 * the tapped UI element identifier, device diagnostics, and an optional pre-captured screenshot.
 * Uses [ModalBottomSheetOverlay] so preview device frames (such as the mobile Wasm workbench) keep
 * the sheet clipped inside the device bezel.
 */
@Composable
fun ProvideFeedbackBottomSheet(
  session: FeedbackSession,
  isSubmitting: Boolean,
  onDismiss: () -> Unit,
  onSubmit: (FeedbackDraft) -> Unit,
) {
  var category by remember(session) { mutableStateOf(FeedbackCategory.BUG) }
  var description by remember(session) { mutableStateOf("") }
  var attachScreenshot by remember(session) { mutableStateOf(session.screenshot != null) }
  var submitAnonymously by remember(session) { mutableStateOf(false) }
  var expandSignal by remember(session) { mutableIntStateOf(0) }
  val screenshotPreview =
    remember(session.screenshot) { session.screenshot?.let { decodeScreenshotBitmap(it.bytes) } }

  ModalBottomSheetOverlay(
    onDismissRequest = { if (!isSubmitting) onDismiss() },
    maxHeight = Dp.Unspecified,
    skipPartiallyExpanded = false,
    expandSignal = expandSignal,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 8.dp)
          .testTag("provide_feedback_sheet"),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(text = "Provide feedback", style = MaterialTheme.typography.titleLarge)

      FeedbackCategoryRow(selected = category, onSelect = { category = it })

      FeedbackDescriptionField(
        description = description,
        enabled = !isSubmitting,
        onDescriptionChange = { if (it.length <= MAX_DESCRIPTION_CHARS) description = it },
        onFocused = { expandSignal++ },
      )

      if (session.screenshot != null) {
        ScreenshotAttachmentRow(
          attached = attachScreenshot,
          enabled = !isSubmitting,
          onToggle = { attachScreenshot = it },
          preview = screenshotPreview,
        )
      }

      AnonymousSubmissionRow(
        anonymous = submitAnonymously,
        enabled = !isSubmitting,
        onToggle = { submitAnonymously = it },
      )

      DiagnosticsCard(
        uiElementId = session.uiElementId,
        diagnostics = session.diagnostics,
        reporterName = session.reporterName,
        reporterEmail = session.reporterEmail,
        includeIdentity = !submitAnonymously,
      )

      FeedbackActionRow(
        canSubmit = description.isNotBlank() && !isSubmitting,
        isSubmitting = isSubmitting,
        onCancel = onDismiss,
        onSubmit = {
          onSubmit(
            FeedbackDraft(
              category = category,
              description = description.trim(),
              uiElementId = session.uiElementId,
              diagnostics = session.diagnostics,
              screenshot = if (attachScreenshot) session.screenshot else null,
              anonymous = submitAnonymously,
            )
          )
        },
      )
    }
  }
}

@Composable
private fun FeedbackDescriptionField(
  description: String,
  enabled: Boolean,
  onDescriptionChange: (String) -> Unit,
  onFocused: () -> Unit,
) {
  OutlinedTextField(
    value = description,
    onValueChange = onDescriptionChange,
    label = { Text("Description (required)") },
    placeholder = { Text("Describe what happened or how this could be improved") },
    minLines = 3,
    maxLines = 6,
    enabled = enabled,
    supportingText = {
      Text(
        text = "${description.length} / $MAX_DESCRIPTION_CHARS",
        style = MaterialTheme.typography.labelSmall,
      )
    },
    modifier =
      Modifier.fillMaxWidth()
        .onFocusChanged { if (it.isFocused) onFocused() }
        .testTag("feedback_description_field"),
  )
}

@Composable
private fun FeedbackCategoryRow(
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
      modifier = Modifier.testTag("feedback_category_bug"),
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
      modifier = Modifier.testTag("feedback_category_improvement"),
    )
  }
}

@Composable
private fun FeedbackActionRow(
  canSubmit: Boolean,
  isSubmitting: Boolean,
  onCancel: () -> Unit,
  onSubmit: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
    horizontalArrangement = Arrangement.End,
  ) {
    TextButton(
      onClick = onCancel,
      enabled = !isSubmitting,
      modifier = Modifier.testTag("feedback_cancel_button"),
    ) {
      Text("Cancel")
    }
    Spacer(Modifier.width(8.dp))
    Button(
      onClick = onSubmit,
      enabled = canSubmit,
      modifier = Modifier.testTag("feedback_submit_button"),
    ) {
      Text(if (isSubmitting) "Sending…" else "Submit")
    }
  }
}

@Composable
private fun ScreenshotAttachmentRow(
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
          modifier = Modifier.testTag("feedback_screenshot_switch"),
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
              .testTag("feedback_screenshot_preview"),
        )
      }
    }
  }
}

@Composable
private fun AnonymousSubmissionRow(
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
        modifier = Modifier.testTag("feedback_anonymous_switch"),
      )
    }
  }
}

@Composable
private fun DiagnosticsCard(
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
    modifier = Modifier.fillMaxWidth().testTag("feedback_diagnostics_card"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(12.dp)
            .testTag("feedback_diagnostics_toggle"),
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
            DiagnosticLine(label = "Name", value = reporterName)
          }
          if (includeIdentity && reporterEmail.isNotBlank()) {
            DiagnosticLine(label = "Email", value = reporterEmail)
          }
          DiagnosticLine(label = "Element", value = uiElementId)
          diagnostics.platform?.let { DiagnosticLine(label = "Platform", value = it.displayName) }
          DiagnosticLine(label = "Device", value = diagnostics.deviceName)
          DiagnosticLine(label = "OS", value = diagnostics.osVersion)
          DiagnosticLine(label = "App version", value = diagnostics.appVersion)
          if (diagnostics.buildNumber.isNotBlank()) {
            DiagnosticLine(label = "Build", value = diagnostics.buildNumber)
          }
        }
      }
    }
  }
}

@Composable
private fun DiagnosticLine(label: String, value: String) {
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
