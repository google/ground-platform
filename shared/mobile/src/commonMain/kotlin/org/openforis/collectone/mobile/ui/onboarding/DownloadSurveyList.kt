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
package org.openforis.collectone.mobile.ui.onboarding

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.UserDataSyncState
import org.openforis.collectone.app.resources.Res as AppRes
import org.openforis.collectone.app.resources.app_retry
import org.openforis.collectone.app.resources.app_user_data_sync_error_title
import org.openforis.collectone.app.ui.onboarding.OnboardingActions
import org.openforis.collectone.app.ui.onboarding.OnboardingUiState
import org.openforis.collectone.app.ui.text.ErrorMessages
import org.openforis.collectone.mobile.resources.Res
import org.openforis.collectone.mobile.resources.mobile_download_survey_directory_header
import org.openforis.collectone.mobile.resources.mobile_download_survey_empty
import org.openforis.collectone.mobile.resources.mobile_download_survey_empty_hint
import org.openforis.collectone.mobile.resources.mobile_download_survey_no_closed
import org.openforis.collectone.mobile.resources.mobile_download_survey_no_closed_hint
import org.openforis.collectone.mobile.resources.mobile_download_survey_no_match
import org.openforis.collectone.mobile.resources.mobile_download_survey_no_match_hint
import org.openforis.collectone.mobile.resources.mobile_download_survey_no_open
import org.openforis.collectone.mobile.resources.mobile_download_survey_no_open_hint
import org.openforis.collectone.mobile.resources.mobile_download_survey_public_section
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.TextButton
import org.openforis.collectone.ui.controls.clickable

/** Test tag of [DownloadSurveyLoadError]. */
internal const val DOWNLOAD_SURVEY_LOAD_ERROR_TAG = "download-survey-load-error"

/**
 * The failed sync Download survey reports, or null when [syncState] isn't a failure or the device
 * is offline: the screen's offline banner already explains why surveys can't load then.
 */
internal fun downloadSurveySyncFailure(
  syncState: UserDataSyncState,
  isOnline: Boolean,
): UserDataSyncState.Failed? = (syncState as? UserDataSyncState.Failed)?.takeIf { isOnline }

/**
 * Whether [DownloadSurveyEmptyState] shows the sync failure ([syncFailure]) in place of "No surveys
 * shared with you yet": the list is empty because it couldn't load, not because nothing is shared.
 * A search that matches nothing keeps its own message.
 */
internal fun showsDownloadSurveyLoadError(
  uiState: OnboardingUiState,
  syncFailure: UserDataSyncState.Failed?,
): Boolean = syncFailure != null && uiState.surveys.isEmpty() && uiState.searchQuery.isBlank()

/**
 * What the Download survey screen shows in place of the list: a progress indicator while the
 * surveys load, why they couldn't load ([syncFailure], with [onRetrySync]), or that there are no
 * surveys (or none that match the search).
 */
@Composable
internal fun DownloadSurveyEmptyState(
  uiState: OnboardingUiState,
  onSurfaceColor: Color,
  statusFilter: DownloadSurveyFilter = DownloadSurveyFilter.OPEN,
  syncFailure: UserDataSyncState.Failed? = null,
  onRetrySync: () -> Unit = {},
) {
  Box(
    modifier = Modifier.fillMaxSize().padding(32.dp),
    contentAlignment = Alignment.Center,
  ) {
    if (uiState.isLoadingSurveys && uiState.surveys.isEmpty() && uiState.searchQuery.isBlank()) {
      CircularProgressIndicator()
    } else if (syncFailure != null && showsDownloadSurveyLoadError(uiState, syncFailure)) {
      DownloadSurveyLoadError(syncFailure, onRetrySync)
    } else {
      val trimmedQuery = uiState.searchQuery.trim()
      val (headline, hint) =
        when {
          trimmedQuery.isNotEmpty() ->
            stringResource(Res.string.mobile_download_survey_no_match, trimmedQuery) to
              stringResource(Res.string.mobile_download_survey_no_match_hint)
          uiState.surveys.isNotEmpty() && statusFilter == DownloadSurveyFilter.OPEN ->
            stringResource(Res.string.mobile_download_survey_no_open) to
              stringResource(Res.string.mobile_download_survey_no_open_hint)
          uiState.surveys.isNotEmpty() && statusFilter == DownloadSurveyFilter.CLOSED ->
            stringResource(Res.string.mobile_download_survey_no_closed) to
              stringResource(Res.string.mobile_download_survey_no_closed_hint)
          else ->
            stringResource(Res.string.mobile_download_survey_empty) to
              stringResource(Res.string.mobile_download_survey_empty_hint)
        }
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Map,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(36.dp),
        )
        Text(
          text = headline,
          style = MaterialTheme.typography.titleSmall,
          color = onSurfaceColor,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
        )
        Text(
          text = hint,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
        if (uiState.isSearchingDirectory) {
          CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        }
      }
    }
  }
}

/** Test tag of the expand/collapse control on a section heading of the Download survey list. */
internal const val DOWNLOAD_SURVEY_SECTION_TOGGLE_TAG = "download-survey-section-toggle"

/** Why the surveys couldn't load ([failure]), with a Retry action, in place of the list. */
@Composable
private fun DownloadSurveyLoadError(failure: UserDataSyncState.Failed, onRetry: () -> Unit) {
  Column(
    modifier = Modifier.testTag(DOWNLOAD_SURVEY_LOAD_ERROR_TAG),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(
      imageVector = Icons.Outlined.ErrorOutline,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.error,
      modifier = Modifier.size(36.dp),
    )
    Text(
      text = stringResource(AppRes.string.app_user_data_sync_error_title),
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.onSurface,
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
    )
    Text(
      text = ErrorMessages.reason(failure.error).resolve(),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    TextButton(onClick = onRetry) { Text(stringResource(AppRes.string.app_retry)) }
  }
}

/**
 * The survey list of the Download survey screen: one collapsible section per organization and the
 * public surveys ([filtered]), then the directory results of the search. A section's heading stays
 * at the top while its surveys scroll under it; it collapses the section only while it is at its
 * own place in the list ([isSectionHeaderPinned]).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ColumnScope.DownloadSurveyList(
  uiState: OnboardingUiState,
  actions: OnboardingActions,
  filtered: List<SurveyPreviewItem>,
  listState: LazyListState,
  currentSurveyId: String,
) {
  val publicSectionLabel = stringResource(Res.string.mobile_download_survey_public_section)
  val groupedSurveys =
    remember(filtered, uiState.organizationNames, publicSectionLabel) {
      downloadSurveySections(filtered, uiState.organizationNames, publicSectionLabel)
    }
  var collapsedGroups by remember { mutableStateOf(emptySet<String>()) }

  LazyColumn(
    state = listState,
    modifier =
      Modifier.weight(1f).fillMaxWidth().semantics {
        isTraversalGroup = true
        traversalIndex = 1f
      },
    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Index in the list of the next section's heading.
    var nextHeaderIndex = 0
    groupedSurveys.forEach { (groupTitle, groupSurveys) ->
      val isExpanded = groupTitle !in collapsedGroups
      val headerIndex = nextHeaderIndex
      nextHeaderIndex += 1 + if (isExpanded) groupSurveys.size else 0
      stickyHeader(key = "header-$groupTitle") {
        DownloadSurveySectionHeader(
          groupTitle = groupTitle,
          count = groupSurveys.size,
          listState = listState,
          headerIndex = headerIndex,
          isExpanded = isExpanded,
          onToggle = {
            collapsedGroups =
              if (isExpanded) collapsedGroups + groupTitle else collapsedGroups - groupTitle
          },
        )
      }
      if (isExpanded) {
        itemsIndexed(groupSurveys, key = { _, survey -> survey.id }) { index, survey ->
          SurveyListItemCard(
            survey = survey,
            organizationName = null,
            onDownloadClick = { actions.downloadSurvey(survey.id) },
            onRemoveClick = { actions.promptRemoveDownloadedSurvey(survey.id) },
            onOpenSurveyClick = { actions.openSurvey(survey.id) },
            traversalIndex = index.toFloat(),
            isCurrent = survey.id == currentSurveyId,
          )
        }
      }
    }
    if (uiState.directoryResults.isNotEmpty()) {
      item(key = "directory-header") {
        DownloadSurveyDirectoryHeader(resultCount = uiState.directoryResults.size)
      }
      itemsIndexed(
        uiState.directoryResults,
        key = { _, survey -> "dir-${survey.id}" },
      ) { _, survey ->
        SurveyListItemCard(
          survey = survey,
          organizationName = uiState.organizationNames[survey.organizationId],
          onDownloadClick = { actions.downloadDirectorySurvey(survey.id) },
          onRemoveClick = {},
          onOpenSurveyClick = { actions.downloadDirectorySurvey(survey.id) },
        )
      }
    }
    item(key = "bottom-spacer") { Spacer(modifier = Modifier.height(12.dp)) }
  }
}

@Composable
private fun DownloadSurveySectionHeader(
  groupTitle: String,
  count: Int,
  listState: LazyListState,
  headerIndex: Int,
  isExpanded: Boolean,
  onToggle: () -> Unit,
) {
  // While the heading of an expanded section is pinned over its surveys, it can't collapse
  // the section (which would remove the surveys on screen) and doesn't show the control.
  val isPinned by
    remember(listState, headerIndex, isExpanded) {
      derivedStateOf {
        isExpanded &&
          isSectionHeaderPinned(
            headerIndex = headerIndex,
            firstVisibleItemIndex = listState.firstVisibleItemIndex,
            firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
          )
      }
    }
  Surface(
    modifier = Modifier.fillMaxWidth().clickable(enabled = !isPinned, onClick = onToggle),
    color = MaterialTheme.colorScheme.surface,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = Icons.Outlined.Groups,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = "$groupTitle ($count)",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (!isPinned) {
        Icon(
          imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(20.dp).testTag(DOWNLOAD_SURVEY_SECTION_TOGGLE_TAG),
        )
      }
    }
  }
}

@Composable
private fun DownloadSurveyDirectoryHeader(resultCount: Int) {
  Text(
    text = stringResource(Res.string.mobile_download_survey_directory_header, resultCount),
    style =
      MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      ),
    modifier = Modifier.padding(start = 2.dp, top = 8.dp),
  )
}
