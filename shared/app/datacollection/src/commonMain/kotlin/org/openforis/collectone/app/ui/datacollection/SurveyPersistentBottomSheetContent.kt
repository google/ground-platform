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
package org.openforis.collectone.app.ui.datacollection

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_back_to_searchable_list
import org.openforis.collectone.app.ui.datacollection.entity.EntityBottomSheetCard
import org.openforis.collectone.app.ui.datacollection.searchablelist.BottomSheetSearchableListContent
import org.openforis.collectone.app.ui.datacollection.submissions.SubmissionFullDetailsCard

/**
 * Persistent bottom sheet content for the mobile map screen (`SurveyMapView`):
 * - [SurveyBottomSheetUiState.EntityDetails]: renders [EntityBottomSheetCard] with a Close button
 *   that returns to the list, `simplestyle-spec` marker, baseline attributes, form launchers, and
 *   `1:N` submissions.
 * - [SurveyBottomSheetUiState.SubmissionDetails]: renders [SubmissionFullDetailsCard] for a
 *   standalone [SubmissionPreviewItem] with a back button calling [onReturnToList].
 * - [SurveyBottomSheetUiState.SearchableList]: renders [BottomSheetSearchableListContent], peeking
 *   at the bottom of the map with the survey title and area name (on mobile) or a search bar (in
 *   the web side panel), and expanding into the full grouped list.
 *
 * The sheet shows what [uiState] holds; the list and the details send their intents to
 * [listActions] and [detailsActions], and a standalone submission's back button calls
 * [onReturnToList]. The web dashboard shows the list in its left-hand panel
 * ([BottomSheetSearchableListContent]) and details in a floating card instead. When
 * [onCollapseList] is set (the list covers the screen), the list's heading shows a Close button to
 * the right of the survey title that calls it. A map feature's Close button shows only while
 * [showsRecordClose] (on mobile, once its details cover the screen too).
 */
@Composable
fun SurveyPersistentBottomSheetContent(
  uiState: SurveyBottomSheetUiState,
  listActions: SearchableListActions,
  detailsActions: EntityDetailsActions,
  onReturnToList: () -> Unit,
  modifier: Modifier = Modifier,
  onCollapseList: (() -> Unit)? = null,
  showsRecordClose: Boolean = true,
) {
  when (uiState) {
    is SurveyBottomSheetUiState.EntityDetails ->
      EntityBottomSheetCard(
        uiState = uiState.details,
        actions = detailsActions,
        onReturnToList = onReturnToList.takeIf { showsRecordClose },
        modifier = modifier,
      )
    is SurveyBottomSheetUiState.SubmissionDetails -> {
      val submissionId = uiState.details.submission.id
      Column(
        modifier =
          modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 6.dp)
      ) {
        SubmissionFullDetailsCard(
          uiState = uiState.details,
          backLabel = stringResource(Res.string.app_back_to_searchable_list),
          onBack = onReturnToList,
          onSharePdf = { detailsActions.shareSubmissionPdf(submissionId) },
          onCycleSyncStatus = { detailsActions.cycleSubmissionSyncStatus(submissionId) },
        )
      }
    }
    is SurveyBottomSheetUiState.SearchableList ->
      BottomSheetSearchableListContent(
        uiState = uiState.list,
        actions = listActions,
        modifier = modifier,
        onCollapse = onCollapseList,
      )
  }
}
