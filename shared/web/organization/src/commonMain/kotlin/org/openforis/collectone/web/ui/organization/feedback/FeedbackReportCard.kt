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
package org.openforis.collectone.web.ui.organization.feedback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.FeedbackCategory
import org.openforis.collectone.app.domain.model.FeedbackPriority
import org.openforis.collectone.app.domain.model.FeedbackReportItem
import org.openforis.collectone.app.domain.model.FeedbackReviewStatus
import org.openforis.collectone.app.domain.model.FeedbackReviewUpdate
import org.openforis.collectone.app.ui.common.FlatFilterChip
import org.openforis.collectone.ui.BadgeTone
import org.openforis.collectone.ui.TonalBadge
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.ElevatedCard
import org.openforis.collectone.ui.controls.OutlinedButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.org_feedback_category_bug
import org.openforis.collectone.web.resources.org_feedback_category_improvement
import org.openforis.collectone.web.resources.org_feedback_export_github
import org.openforis.collectone.web.resources.org_feedback_export_privacy_note
import org.openforis.collectone.web.resources.org_feedback_notes_label
import org.openforis.collectone.web.resources.org_feedback_notes_placeholder
import org.openforis.collectone.web.resources.org_feedback_priority_label
import org.openforis.collectone.web.resources.org_feedback_reporter_anonymous
import org.openforis.collectone.web.resources.org_feedback_reporter_label
import org.openforis.collectone.web.resources.org_feedback_review_saved
import org.openforis.collectone.web.resources.org_feedback_save_review
import org.openforis.collectone.web.resources.org_feedback_status_accepted
import org.openforis.collectone.web.resources.org_feedback_status_pending
import org.openforis.collectone.web.resources.org_feedback_status_rejected
import org.openforis.collectone.web.resources.org_feedback_view_screenshot

@Composable
internal fun FeedbackReportCard(
  report: FeedbackReportItem,
  onSaveReview: suspend (FeedbackReviewUpdate) -> Result<FeedbackReportItem>,
  onOpenUri: (String) -> Unit,
) {
  var draftStatus by remember(report) { mutableStateOf(report.reviewStatus) }
  var draftPriority by remember(report) { mutableStateOf(report.priority) }
  var draftNotes by remember(report) { mutableStateOf(report.adminNotes) }
  var isSaving by remember(report.feedbackId) { mutableStateOf(false) }
  var statusMessage by remember(report) { mutableStateOf<String?>(null) }
  var isError by remember(report) { mutableStateOf(false) }
  val scope = rememberCoroutineScope()
  val savedText = stringResource(Res.string.org_feedback_review_saved)

  val effectivePriority = if (draftStatus == FeedbackReviewStatus.ACCEPTED) draftPriority else null
  val isDirty =
    draftStatus != report.reviewStatus ||
      effectivePriority != report.priority ||
      draftNotes.trim() != report.adminNotes.trim()

  fun saveReview() {
    isSaving = true
    statusMessage = null
    isError = false
    scope.launch {
      val update = FeedbackReviewUpdate(draftStatus, effectivePriority, draftNotes.trim())
      val result = onSaveReview(update)
      isSaving = false
      result.fold(
        onSuccess = {
          statusMessage = savedText
          isError = false
        },
        onFailure = { error ->
          statusMessage = error.message ?: "Failed to save review"
          isError = true
        },
      )
    }
  }

  ElevatedCard(modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      FeedbackCardHeader(report = report, status = draftStatus, priority = effectivePriority)
      FeedbackCardBody(report = report, onOpenUri = onOpenUri)
      HorizontalDivider()
      FeedbackTriageControls(
        status = draftStatus,
        priority = effectivePriority,
        notes = draftNotes,
        onStatusChange = { next ->
          draftStatus = next
          if (next != FeedbackReviewStatus.ACCEPTED) draftPriority = null
          statusMessage = null
        },
        onPriorityChange = { next ->
          draftPriority = next
          statusMessage = null
        },
        onNotesChange = { next ->
          draftNotes = next
          statusMessage = null
        },
      )
      statusMessage?.let { message ->
        Text(
          text = message,
          style = MaterialTheme.typography.bodySmall,
          color =
            if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
      }
      FeedbackCardActions(
        isAccepted = draftStatus == FeedbackReviewStatus.ACCEPTED,
        isDirty = isDirty,
        isSaving = isSaving,
        onSave = ::saveReview,
        onExportGitHub = {
          onOpenUri(buildGitHubFeedbackIssueUrl(report, effectivePriority, draftNotes))
        },
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedbackCardHeader(
  report: FeedbackReportItem,
  status: FeedbackReviewStatus,
  priority: FeedbackPriority?,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.weight(1f),
    ) {
      val (categoryLabel, categoryTone) =
        when (report.category) {
          FeedbackCategory.BUG ->
            stringResource(Res.string.org_feedback_category_bug) to BadgeTone.ERROR
          FeedbackCategory.IMPROVEMENT ->
            stringResource(Res.string.org_feedback_category_improvement) to BadgeTone.PRIMARY
        }
      TonalBadge(text = categoryLabel, tone = categoryTone)

      val (statusLabel, statusTone) =
        when (status) {
          FeedbackReviewStatus.PENDING ->
            stringResource(Res.string.org_feedback_status_pending) to BadgeTone.NEUTRAL
          FeedbackReviewStatus.ACCEPTED ->
            stringResource(Res.string.org_feedback_status_accepted) to BadgeTone.SECONDARY
          FeedbackReviewStatus.REJECTED ->
            stringResource(Res.string.org_feedback_status_rejected) to BadgeTone.ERROR
        }
      TonalBadge(text = statusLabel, tone = statusTone)

      if (priority != null) {
        val priorityTone =
          when (priority) {
            FeedbackPriority.P0 -> BadgeTone.ERROR
            FeedbackPriority.P1 -> BadgeTone.WARNING
            FeedbackPriority.P2 -> BadgeTone.PRIMARY
          }
        TonalBadge(text = priority.name, tone = priorityTone)
      }
    }
    if (report.submittedAtEpochMillis > 0L) {
      Text(
        text = formatUtcDateTime(report.submittedAtEpochMillis),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedbackCardBody(report: FeedbackReportItem, onOpenUri: (String) -> Unit) {
  Text(
    text = report.description,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurface,
  )

  val reporterDisplay =
    if (report.anonymous || (report.reporterName.isBlank() && report.reporterEmail.isBlank())) {
      stringResource(Res.string.org_feedback_reporter_anonymous)
    } else {
      listOf(report.reporterName.trim(), report.reporterEmail.trim())
        .filter { it.isNotEmpty() }
        .joinToString(" · ")
    }
  val metadataParts = buildList {
    add(stringResource(Res.string.org_feedback_reporter_label, reporterDisplay))
    report.diagnostics.platform?.let { add("Platform: ${it.displayName}") }
    if (report.uiElementId.isNotBlank()) add("UI: ${report.uiElementId}")
    val appDisplay = report.diagnostics.formattedAppVersion()
    if (appDisplay.isNotBlank()) add("App: $appDisplay")
    if (report.diagnostics.osVersion.isNotBlank()) add("OS: ${report.diagnostics.osVersion}")
    if (report.diagnostics.deviceName.isNotBlank()) add("Device: ${report.diagnostics.deviceName}")
  }
  Text(
    text = metadataParts.joinToString(" · "),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )

  if (report.screenshotDownloadUrl.isNotBlank()) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton(onClick = { onOpenUri(report.screenshotDownloadUrl) }) {
        Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(Res.string.org_feedback_view_screenshot))
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedbackTriageControls(
  status: FeedbackReviewStatus,
  priority: FeedbackPriority?,
  notes: String,
  onStatusChange: (FeedbackReviewStatus) -> Unit,
  onPriorityChange: (FeedbackPriority?) -> Unit,
  onNotesChange: (String) -> Unit,
) {
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    FlatFilterChip(
      selected = status == FeedbackReviewStatus.PENDING,
      onClick = { onStatusChange(FeedbackReviewStatus.PENDING) },
      label = { Text(stringResource(Res.string.org_feedback_status_pending)) },
    )
    FlatFilterChip(
      selected = status == FeedbackReviewStatus.ACCEPTED,
      onClick = { onStatusChange(FeedbackReviewStatus.ACCEPTED) },
      label = { Text(stringResource(Res.string.org_feedback_status_accepted)) },
    )
    FlatFilterChip(
      selected = status == FeedbackReviewStatus.REJECTED,
      onClick = { onStatusChange(FeedbackReviewStatus.REJECTED) },
      label = { Text(stringResource(Res.string.org_feedback_status_rejected)) },
    )
  }

  if (status == FeedbackReviewStatus.ACCEPTED) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = stringResource(Res.string.org_feedback_priority_label),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      for (candidate in FeedbackPriority.entries) {
        FlatFilterChip(
          selected = priority == candidate,
          onClick = { onPriorityChange(if (priority == candidate) null else candidate) },
          label = { Text(candidate.name) },
        )
      }
    }
  }

  OutlinedTextField(
    value = notes,
    onValueChange = onNotesChange,
    label = { Text(stringResource(Res.string.org_feedback_notes_label)) },
    placeholder = { Text(stringResource(Res.string.org_feedback_notes_placeholder)) },
    minLines = 2,
    maxLines = 5,
    modifier = Modifier.fillMaxWidth(),
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedbackCardActions(
  isAccepted: Boolean,
  isDirty: Boolean,
  isSaving: Boolean,
  onSave: () -> Unit,
  onExportGitHub: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (isAccepted) {
        OutlinedButton(onClick = onExportGitHub) {
          Icon(
            Icons.AutoMirrored.Outlined.OpenInNew,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text(stringResource(Res.string.org_feedback_export_github))
        }
      }
      Button(onClick = onSave, enabled = isDirty && !isSaving) {
        if (isSaving) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
          Text(stringResource(Res.string.org_feedback_save_review))
        }
      }
    }
    if (isAccepted) {
      Text(
        text = stringResource(Res.string.org_feedback_export_privacy_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
