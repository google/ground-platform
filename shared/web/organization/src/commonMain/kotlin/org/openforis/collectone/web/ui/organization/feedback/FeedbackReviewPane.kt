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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import kotlin.time.Clock
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.FeedbackReportItem
import org.openforis.collectone.app.domain.model.FeedbackReviewStatus
import org.openforis.collectone.app.domain.model.FeedbackReviewUpdate
import org.openforis.collectone.app.domain.repository.FeedbackRepository
import org.openforis.collectone.app.ui.common.FlatFilterChip
import org.openforis.collectone.ui.controls.ElevatedCard
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.OutlinedButton
import org.openforis.collectone.ui.controls.TextButton
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.org_feedback_count_summary
import org.openforis.collectone.web.resources.org_feedback_date_cancel
import org.openforis.collectone.web.resources.org_feedback_date_ok
import org.openforis.collectone.web.resources.org_feedback_empty
import org.openforis.collectone.web.resources.org_feedback_filter_accepted
import org.openforis.collectone.web.resources.org_feedback_filter_all_dates
import org.openforis.collectone.web.resources.org_feedback_filter_all_status
import org.openforis.collectone.web.resources.org_feedback_filter_clear_date
import org.openforis.collectone.web.resources.org_feedback_filter_date_placeholder
import org.openforis.collectone.web.resources.org_feedback_filter_from_date
import org.openforis.collectone.web.resources.org_feedback_filter_last_30_days
import org.openforis.collectone.web.resources.org_feedback_filter_last_7_days
import org.openforis.collectone.web.resources.org_feedback_filter_pending
import org.openforis.collectone.web.resources.org_feedback_filter_pick_date
import org.openforis.collectone.web.resources.org_feedback_filter_rejected
import org.openforis.collectone.web.resources.org_feedback_filter_to_date
import org.openforis.collectone.web.resources.org_feedback_refresh
import org.openforis.collectone.web.resources.org_feedback_retry
import org.openforis.collectone.web.resources.org_feedback_unavailable
import org.openforis.collectone.web.ui.organization.OrganizationPaneMaxWidth

/** Provides the [FeedbackRepository] to the platform Admin Panel's User Feedback tab. */
val LocalFeedbackRepository = compositionLocalOf<FeedbackRepository?> { null }

private enum class DateRangePreset {
  ALL,
  LAST_7_DAYS,
  LAST_30_DAYS,
  CUSTOM,
}

private const val DAYS_7_MILLIS = 7L * 86_400_000L
private const val DAYS_30_MILLIS = 30L * 86_400_000L

/**
 * Platform admin pane for reviewing user feedback: lists reports, filters by date and triage
 * status, records admin notes and Accept/Reject decisions, sets priority (P0–P2) on accepted items,
 * and exports non-PII GitHub issues.
 */
@Composable
internal fun FeedbackReviewPane(
  feedbackRepository: FeedbackRepository?,
  onOpenUri: ((String) -> Unit)? = null,
  clock: Clock = Clock.System,
) {
  if (feedbackRepository == null) {
    Text(
      text = stringResource(Res.string.org_feedback_unavailable),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    return
  }
  val uriHandler = LocalUriHandler.current
  val openUri = onOpenUri ?: { url -> uriHandler.openUri(url) }
  FeedbackReviewContent(
    feedbackRepository = feedbackRepository,
    onOpenUri = openUri,
    clock = clock,
  )
}

@Composable
private fun FeedbackReviewContent(
  feedbackRepository: FeedbackRepository,
  onOpenUri: (String) -> Unit,
  clock: Clock,
) {
  var reports by remember { mutableStateOf<List<FeedbackReportItem>>(emptyList()) }
  var isLoading by remember { mutableStateOf(true) }
  var loadError by remember { mutableStateOf<String?>(null) }
  var datePreset by remember { mutableStateOf(DateRangePreset.ALL) }
  var fromDateIso by remember { mutableStateOf("") }
  var toDateIso by remember { mutableStateOf("") }
  var statusFilter by remember { mutableStateOf<FeedbackReviewStatus?>(null) }
  val scope = rememberCoroutineScope()

  fun loadReports() {
    isLoading = true
    loadError = null
    scope.launch {
      val result = feedbackRepository.listReports()
      isLoading = false
      result.fold(
        onSuccess = { reports = it },
        onFailure = { loadError = it.message ?: "Failed to load user feedback" },
      )
    }
  }

  LaunchedEffect(feedbackRepository) { loadReports() }

  val dateFiltered =
    remember(reports, fromDateIso, toDateIso) {
      filterReportsByDate(reports, fromDateIso, toDateIso)
    }
  val visibleReports =
    remember(dateFiltered, statusFilter) {
      if (statusFilter == null) dateFiltered
      else dateFiltered.filter { it.reviewStatus == statusFilter }
    }

  Column(
    modifier = Modifier.fillMaxWidth().widthIn(max = OrganizationPaneMaxWidth),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    FeedbackFilterCard(
      state =
        FeedbackFilterState(
          datePreset = datePreset,
          fromDateIso = fromDateIso,
          toDateIso = toDateIso,
          statusFilter = statusFilter,
          dateFilteredReports = dateFiltered,
          totalCount = reports.size,
          visibleCount = visibleReports.size,
          isLoading = isLoading,
        ),
      actions =
        FeedbackFilterActions(
          onSelectPreset = { preset ->
            datePreset = preset
            val (from, to) = dateRangeForPreset(preset, clock.now().toEpochMilliseconds())
            if (preset != DateRangePreset.CUSTOM) {
              fromDateIso = from
              toDateIso = to
            }
          },
          onFromDateChange = { iso ->
            fromDateIso = iso
            datePreset =
              if (iso.isEmpty() && toDateIso.isEmpty()) DateRangePreset.ALL
              else DateRangePreset.CUSTOM
          },
          onToDateChange = { iso ->
            toDateIso = iso
            datePreset =
              if (fromDateIso.isEmpty() && iso.isEmpty()) DateRangePreset.ALL
              else DateRangePreset.CUSTOM
          },
          onStatusFilterChange = { statusFilter = it },
          onRefresh = ::loadReports,
        ),
    )

    FeedbackReportListBody(
      isLoading = isLoading,
      loadError = loadError,
      reports = visibleReports,
      onRetry = ::loadReports,
      onSaveReview = { feedbackId, update ->
        val result = feedbackRepository.updateReview(feedbackId, update)
        result.onSuccess { updated ->
          reports = reports.map { if (it.feedbackId == updated.feedbackId) updated else it }
        }
        result
      },
      onOpenUri = onOpenUri,
    )
  }
}

private fun dateRangeForPreset(preset: DateRangePreset, nowMs: Long): Pair<String, String> =
  when (preset) {
    DateRangePreset.ALL,
    DateRangePreset.CUSTOM -> "" to ""
    DateRangePreset.LAST_7_DAYS ->
      utcMillisToIsoDate(nowMs - DAYS_7_MILLIS) to utcMillisToIsoDate(nowMs)
    DateRangePreset.LAST_30_DAYS ->
      utcMillisToIsoDate(nowMs - DAYS_30_MILLIS) to utcMillisToIsoDate(nowMs)
  }

internal fun filterReportsByDate(
  reports: List<FeedbackReportItem>,
  fromDateIso: String,
  toDateIso: String,
): List<FeedbackReportItem> {
  val afterMs = isoDateToStartOfDayUtcMillis(fromDateIso)
  val beforeMs = isoDateToEndOfDayUtcMillis(toDateIso)
  if (afterMs == null && beforeMs == null) return reports
  return reports.filter { report ->
    val ts = report.submittedAtEpochMillis
    val afterOk = afterMs == null || ts >= afterMs
    val beforeOk = beforeMs == null || ts <= beforeMs
    afterOk && beforeOk
  }
}

private data class FeedbackFilterState(
  val datePreset: DateRangePreset,
  val fromDateIso: String,
  val toDateIso: String,
  val statusFilter: FeedbackReviewStatus?,
  val dateFilteredReports: List<FeedbackReportItem>,
  val totalCount: Int,
  val visibleCount: Int,
  val isLoading: Boolean,
)

private data class FeedbackFilterActions(
  val onSelectPreset: (DateRangePreset) -> Unit,
  val onFromDateChange: (String) -> Unit,
  val onToDateChange: (String) -> Unit,
  val onStatusFilterChange: (FeedbackReviewStatus?) -> Unit,
  val onRefresh: () -> Unit,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedbackFilterCard(state: FeedbackFilterState, actions: FeedbackFilterActions) {
  ElevatedCard(modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      FeedbackDatePresetRow(
        selected = state.datePreset,
        isLoading = state.isLoading,
        onSelectPreset = actions.onSelectPreset,
        onRefresh = actions.onRefresh,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FeedbackDateField(
          label = stringResource(Res.string.org_feedback_filter_from_date),
          iso = state.fromDateIso,
          onPick = actions.onFromDateChange,
        )
        FeedbackDateField(
          label = stringResource(Res.string.org_feedback_filter_to_date),
          iso = state.toDateIso,
          onPick = actions.onToDateChange,
        )
      }
      FeedbackStatusFilterRow(
        reports = state.dateFilteredReports,
        selected = state.statusFilter,
        onSelect = actions.onStatusFilterChange,
      )
      Text(
        text =
          stringResource(
            Res.string.org_feedback_count_summary,
            state.visibleCount,
            state.totalCount,
          ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedbackDatePresetRow(
  selected: DateRangePreset,
  isLoading: Boolean,
  onSelectPreset: (DateRangePreset) -> Unit,
  onRefresh: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.weight(1f),
    ) {
      FlatFilterChip(
        selected = selected == DateRangePreset.ALL,
        onClick = { onSelectPreset(DateRangePreset.ALL) },
        label = { Text(stringResource(Res.string.org_feedback_filter_all_dates)) },
      )
      FlatFilterChip(
        selected = selected == DateRangePreset.LAST_7_DAYS,
        onClick = { onSelectPreset(DateRangePreset.LAST_7_DAYS) },
        label = { Text(stringResource(Res.string.org_feedback_filter_last_7_days)) },
      )
      FlatFilterChip(
        selected = selected == DateRangePreset.LAST_30_DAYS,
        onClick = { onSelectPreset(DateRangePreset.LAST_30_DAYS) },
        label = { Text(stringResource(Res.string.org_feedback_filter_last_30_days)) },
      )
    }
    IconButton(onClick = onRefresh, enabled = !isLoading) {
      Icon(
        Icons.Outlined.Refresh,
        contentDescription = stringResource(Res.string.org_feedback_refresh),
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedbackStatusFilterRow(
  reports: List<FeedbackReportItem>,
  selected: FeedbackReviewStatus?,
  onSelect: (FeedbackReviewStatus?) -> Unit,
) {
  val pendingCount = reports.count { it.reviewStatus == FeedbackReviewStatus.PENDING }
  val acceptedCount = reports.count { it.reviewStatus == FeedbackReviewStatus.ACCEPTED }
  val rejectedCount = reports.count { it.reviewStatus == FeedbackReviewStatus.REJECTED }
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    FlatFilterChip(
      selected = selected == null,
      onClick = { onSelect(null) },
      label = { Text(stringResource(Res.string.org_feedback_filter_all_status, reports.size)) },
    )
    FlatFilterChip(
      selected = selected == FeedbackReviewStatus.PENDING,
      onClick = { onSelect(FeedbackReviewStatus.PENDING) },
      label = { Text(stringResource(Res.string.org_feedback_filter_pending, pendingCount)) },
    )
    FlatFilterChip(
      selected = selected == FeedbackReviewStatus.ACCEPTED,
      onClick = { onSelect(FeedbackReviewStatus.ACCEPTED) },
      label = { Text(stringResource(Res.string.org_feedback_filter_accepted, acceptedCount)) },
    )
    FlatFilterChip(
      selected = selected == FeedbackReviewStatus.REJECTED,
      onClick = { onSelect(FeedbackReviewStatus.REJECTED) },
      label = { Text(stringResource(Res.string.org_feedback_filter_rejected, rejectedCount)) },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedbackDateField(label: String, iso: String, onPick: (String) -> Unit) {
  var open by remember { mutableStateOf(false) }
  OutlinedTextField(
    value = iso,
    onValueChange = {},
    readOnly = true,
    singleLine = true,
    label = { Text(label) },
    placeholder = { Text(stringResource(Res.string.org_feedback_filter_date_placeholder)) },
    trailingIcon = {
      Row {
        if (iso.isNotEmpty()) {
          IconButton(onClick = { onPick("") }) {
            Icon(
              Icons.Outlined.Close,
              contentDescription = stringResource(Res.string.org_feedback_filter_clear_date, label),
            )
          }
        }
        IconButton(onClick = { open = true }) {
          Icon(
            Icons.Outlined.DateRange,
            contentDescription = stringResource(Res.string.org_feedback_filter_pick_date, label),
          )
        }
      }
    },
    modifier = Modifier.width(220.dp),
  )
  if (open) {
    val pickerState =
      rememberDatePickerState(initialSelectedDateMillis = isoDateToStartOfDayUtcMillis(iso))
    DatePickerDialog(
      onDismissRequest = { open = false },
      confirmButton = {
        TextButton(
          onClick = {
            pickerState.selectedDateMillis?.let { onPick(utcMillisToIsoDate(it)) }
            open = false
          },
          enabled = pickerState.selectedDateMillis != null,
        ) {
          Text(stringResource(Res.string.org_feedback_date_ok))
        }
      },
      dismissButton = {
        TextButton(onClick = { open = false }) {
          Text(stringResource(Res.string.org_feedback_date_cancel))
        }
      },
    ) {
      DatePicker(state = pickerState)
    }
  }
}

@Composable
private fun FeedbackReportListBody(
  isLoading: Boolean,
  loadError: String?,
  reports: List<FeedbackReportItem>,
  onRetry: () -> Unit,
  onSaveReview: suspend (String, FeedbackReviewUpdate) -> Result<FeedbackReportItem>,
  onOpenUri: (String) -> Unit,
) {
  when {
    isLoading && reports.isEmpty() -> {
      Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
      }
    }
    loadError != null && reports.isEmpty() -> {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = loadError,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.error,
        )
        OutlinedButton(onClick = onRetry) {
          Text(stringResource(Res.string.org_feedback_retry))
        }
      }
    }
    reports.isEmpty() -> {
      Text(
        text = stringResource(Res.string.org_feedback_empty),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    else -> {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (report in reports) {
          FeedbackReportCard(
            report = report,
            onSaveReview = { update -> onSaveReview(report.feedbackId, update) },
            onOpenUri = onOpenUri,
          )
        }
      }
    }
  }
}
