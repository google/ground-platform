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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.UserDataSyncState
import org.openforis.collectone.app.ui.common.FlatFilterChip
import org.openforis.collectone.app.ui.common.UserAvatarButton
import org.openforis.collectone.app.ui.common.UserProfileSidePanelOverlay
import org.openforis.collectone.app.ui.onboarding.OnboardingActions
import org.openforis.collectone.app.ui.onboarding.OnboardingUiState
import org.openforis.collectone.app.ui.session.UserDataSyncErrorBanner
import org.openforis.collectone.mobile.resources.Res
import org.openforis.collectone.mobile.resources.mobile_back
import org.openforis.collectone.mobile.resources.mobile_download_survey_filter_all
import org.openforis.collectone.mobile.resources.mobile_download_survey_filter_closed
import org.openforis.collectone.mobile.resources.mobile_download_survey_filter_open
import org.openforis.collectone.mobile.resources.mobile_download_survey_subtitle
import org.openforis.collectone.mobile.resources.mobile_download_survey_title
import org.openforis.collectone.mobile.ui.common.SignOutConfirmationDialog
import org.openforis.collectone.mobile.ui.common.SignOutConfirmationStep
import org.openforis.collectone.ui.controls.IconButton

/**
 * Download survey: the surveys shared with the user, in one section per organization and then the
 * public ones ([downloadSurveySections]), filtered by the search query on name, description,
 * location, coordinates, or organization. A query also looks up matching surveys not shared with
 * the user (public surveys, or the survey a pasted share link points to). Offline, it shows its own
 * banner rather than the app's offline notice.
 *
 * A failed sync ([syncState], retried with [onRetrySync]) shows in the screen rather than in the
 * app's floating banner, which would cover the search field: in place of the list when there are no
 * surveys to show, since that is why, and above the list otherwise.
 *
 * [notice] (the outcome of downloading or removing a survey) shows in a snackbar; [onNoticeShown]
 * is called once it has gone, so the same notice isn't shown again. The survey with
 * [currentSurveyId] (the one the user has open, if any) is marked "Current survey".
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DownloadSurveyScreen(
  uiState: OnboardingUiState,
  actions: OnboardingActions,
  notice: String?,
  currentSurveyId: String = "",
  onNoticeShown: () -> Unit = {},
  syncState: UserDataSyncState = UserDataSyncState.Synced,
  onRetrySync: () -> Unit = {},
) {
  var statusFilter by remember { mutableStateOf(DownloadSurveyFilter.OPEN) }
  val filtered =
    remember(uiState.filteredSurveys, statusFilter) {
      uiState.filteredSurveys.matchingStatusFilter(statusFilter)
    }
  val syncFailure = downloadSurveySyncFailure(syncState, uiState.isOnline)
  val showsLoadError = showsDownloadSurveyLoadError(uiState, syncFailure)
  var isUserProfileOpen by remember { mutableStateOf(false) }
  val searchBarState = remember { CollapsingSearchBarState() }
  val listState = rememberLazyListState()
  // The top of the list always shows the search field, also when the list has just changed.
  LaunchedEffect(listState, searchBarState) {
    snapshotFlow { listState.canScrollBackward }
      .collect { canScrollBackward -> if (!canScrollBackward) searchBarState.expand() }
  }

  val snackbarHostState = remember { SnackbarHostState() }
  LaunchedEffect(notice) {
    if (!notice.isNullOrBlank()) {
      snackbarHostState.showSnackbar(message = notice, duration = SnackbarDuration.Short)
      onNoticeShown()
    }
  }

  var signOutStep by remember { mutableStateOf(SignOutConfirmationStep.NONE) }

  Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
      topBar = {
        DownloadSurveyTopBar(
          uiState = uiState,
          onBack = actions::navigateBackFromDownloadSurvey,
          onOpenUserProfile = { isUserProfileOpen = true },
        )
      },
      snackbarHost = { SnackbarHost(snackbarHostState) },
      containerColor = MaterialTheme.colorScheme.surface,
    ) { innerPadding ->
      DownloadSurveyScaffoldBody(
        uiState = uiState,
        actions = actions,
        filtered = filtered,
        statusFilter = statusFilter,
        onStatusFilterSelect = { statusFilter = it },
        listState = listState,
        searchBarState = searchBarState,
        syncFailure = syncFailure,
        showsLoadError = showsLoadError,
        currentSurveyId = currentSurveyId,
        onRetrySync = onRetrySync,
        modifier = Modifier.fillMaxSize().padding(innerPadding),
      )
    }

    DownloadSurveyOverlays(
      uiState = uiState,
      actions = actions,
      isUserProfileOpen = isUserProfileOpen,
      onCloseUserProfile = { isUserProfileOpen = false },
      signOutStep = signOutStep,
      onSignOutStepChange = { signOutStep = it },
    )
  }
}

@Composable
private fun DownloadSurveyScaffoldBody(
  uiState: OnboardingUiState,
  actions: OnboardingActions,
  filtered: List<org.openforis.collectone.app.domain.model.SurveyPreviewItem>,
  statusFilter: DownloadSurveyFilter,
  onStatusFilterSelect: (DownloadSurveyFilter) -> Unit,
  listState: androidx.compose.foundation.lazy.LazyListState,
  searchBarState: CollapsingSearchBarState,
  syncFailure: UserDataSyncState.Failed?,
  showsLoadError: Boolean,
  currentSurveyId: String,
  onRetrySync: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val onSurfaceColor = MaterialTheme.colorScheme.onSurface
  Column(
    modifier =
      modifier.nestedScroll(searchBarState.nestedScrollConnection).semantics {
        isTraversalGroup = true
      }
  ) {
    if (!uiState.isOnline) {
      DownloadSurveyOfflineBanner(
        modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp)
      )
    }
    if (syncFailure != null && !showsLoadError) {
      UserDataSyncErrorBanner(
        state = syncFailure,
        onRetry = onRetrySync,
        modifier = Modifier.align(Alignment.CenterHorizontally),
      )
    }
    DownloadSurveySearchField(
      query = uiState.searchQuery,
      onQueryChange = actions::updateSearchQuery,
      onClear = actions::clearSearchQuery,
      modifier =
        Modifier.collapsedBy(searchBarState, isPinned = uiState.searchQuery.isNotEmpty())
          .padding(horizontal = 16.dp, vertical = 6.dp),
    )
    DownloadSurveyFilterChipRow(selected = statusFilter, onSelect = onStatusFilterSelect)
    if (filtered.isEmpty() && uiState.directoryResults.isEmpty()) {
      DownloadSurveyEmptyState(
        uiState = uiState,
        onSurfaceColor = onSurfaceColor,
        statusFilter = statusFilter,
        syncFailure = syncFailure,
        onRetrySync = onRetrySync,
      )
    } else {
      DownloadSurveyList(uiState, actions, filtered, listState, currentSurveyId)
    }
  }
}

@Composable
private fun DownloadSurveyOverlays(
  uiState: OnboardingUiState,
  actions: OnboardingActions,
  isUserProfileOpen: Boolean,
  onCloseUserProfile: () -> Unit,
  signOutStep: SignOutConfirmationStep,
  onSignOutStepChange: (SignOutConfirmationStep) -> Unit,
) {
  if (isUserProfileOpen) {
    UserProfileSidePanelOverlay(
      userName = uiState.profile.displayName,
      userEmail = uiState.profile.email,
      userInitials = uiState.profile.initials,
      organization = uiState.userOrganization,
      userPhotoUrl = uiState.profile.photoUrl,
      onDismissRequest = onCloseUserProfile,
      onSignOut = { onSignOutStepChange(SignOutConfirmationStep.WARNING) },
    )
  }

  SignOutConfirmationDialog(
    step = signOutStep,
    isOnline = uiState.isOnline,
    onStepChange = onSignOutStepChange,
    onConfirmSignOut = actions::confirmSignOut,
  )

  if (uiState.isSignOutPromptOpen) {
    DownloadSurveySignOutPromptDialog(uiState, actions)
  }

  if (uiState.pendingRemovalSurveyId != null) {
    RemoveDownloadedSurveyConfirmationDialog(uiState, actions)
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadSurveyTopBar(
  uiState: OnboardingUiState,
  onBack: () -> Unit,
  onOpenUserProfile: () -> Unit,
) {
  TopAppBar(
    title = {
      Column {
        Text(
          text = stringResource(Res.string.mobile_download_survey_title),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text =
            stringResource(
              Res.string.mobile_download_survey_subtitle,
              uiState.surveys.size,
              uiState.downloadedSurveyCount,
            ),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    navigationIcon = {
      IconButton(onClick = onBack) {
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
          contentDescription = stringResource(Res.string.mobile_back),
        )
      }
    },
    actions = {
      UserAvatarButton(
        userName = uiState.profile.displayName,
        userInitials = uiState.profile.initials,
        onClick = onOpenUserProfile,
        userPhotoUrl = uiState.profile.photoUrl,
        modifier = Modifier.padding(end = 12.dp),
      )
    },
    colors =
      TopAppBarDefaults.topAppBarColors(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
      ),
  )
}

private val DownloadSurveyFilter.labelRes: StringResource
  get() =
    when (this) {
      DownloadSurveyFilter.ALL -> Res.string.mobile_download_survey_filter_all
      DownloadSurveyFilter.OPEN -> Res.string.mobile_download_survey_filter_open
      DownloadSurveyFilter.CLOSED -> Res.string.mobile_download_survey_filter_closed
    }

@Composable
private fun DownloadSurveyFilterChipRow(
  selected: DownloadSurveyFilter,
  onSelect: (DownloadSurveyFilter) -> Unit,
) {
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      DownloadSurveyFilter.entries.forEach { filter ->
        FlatFilterChip(
          selected = filter == selected,
          onClick = { onSelect(filter) },
          label = stringResource(filter.labelRes),
          containerColor = Color.Transparent,
        )
      }
    }
  }
}
