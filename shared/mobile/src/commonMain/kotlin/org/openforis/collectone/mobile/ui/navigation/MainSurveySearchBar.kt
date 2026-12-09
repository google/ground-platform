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
package org.openforis.collectone.mobile.ui.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.time.Instant
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.ui.common.UserAvatarButton
import org.openforis.collectone.app.ui.datacollection.SearchableListActions
import org.openforis.collectone.app.ui.datacollection.SearchableListUiState
import org.openforis.collectone.app.ui.datacollection.searchablelist.OfflineSearchBanner
import org.openforis.collectone.app.ui.datacollection.searchablelist.SearchableListResultsBody
import org.openforis.collectone.mobile.resources.Res
import org.openforis.collectone.mobile.resources.mobile_back
import org.openforis.collectone.mobile.resources.mobile_clear_search_content_description
import org.openforis.collectone.mobile.resources.mobile_open_navigation_drawer
import org.openforis.collectone.mobile.resources.mobile_retry_failed_uploads
import org.openforis.collectone.mobile.resources.mobile_search_placeholder
import org.openforis.collectone.mobile.resources.mobile_upload_status_all_saved
import org.openforis.collectone.mobile.resources.mobile_upload_status_failed
import org.openforis.collectone.mobile.resources.mobile_upload_status_last_synced_days_ago
import org.openforis.collectone.mobile.resources.mobile_upload_status_last_synced_hours_ago
import org.openforis.collectone.mobile.resources.mobile_upload_status_last_synced_just_now
import org.openforis.collectone.mobile.resources.mobile_upload_status_last_synced_minutes_ago
import org.openforis.collectone.mobile.resources.mobile_upload_status_summary
import org.openforis.collectone.mobile.resources.mobile_upload_status_syncing_now
import org.openforis.collectone.mobile.resources.mobile_upload_status_uploading
import org.openforis.collectone.mobile.resources.mobile_view_uploads
import org.openforis.collectone.mobile.ui.LocalClock
import org.openforis.collectone.mobile.ui.uploads.UploadStatusCounts
import org.openforis.collectone.ui.SurfaceAlphas
import org.openforis.collectone.ui.controls.DropdownMenuItem
import org.openforis.collectone.ui.controls.FilledTonalButton
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.OutlinedButton
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.clickable
import org.openforis.collectone.ui.feedback.feedbackTarget

/** Test tag of the full-screen mobile search overlay. */
internal const val FULL_SCREEN_SEARCH_TAG = "mobileFullScreenSearchOverlay"

/** Test tag of the search text input inside [MobileFullScreenSearchOverlay]. */
internal const val FULL_SCREEN_SEARCH_INPUT_TAG = "mobileFullScreenSearchInput"

/**
 * Floating search bar at the top of the mobile map screen containing the Hamburger navigation
 * drawer button on the left, the search input in the center, and the upload status and user avatar
 * account menu on the right.
 *
 * Focusing or typing into the search input opens [MobileFullScreenSearchOverlay] rather than
 * showing search results inside the persistent bottom sheet.
 */
@Composable
internal fun MobileMapSearchBar(
  uiState: MainSurveyUiState,
  actions: MainSurveyActions,
  listActions: SearchableListActions,
  onOpenSearch: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val query = uiState.listSearchQuery
  Surface(
    modifier = modifier.fillMaxWidth().feedbackTarget("mobile.map.search_bar"),
    shape = MaterialTheme.shapes.extraLarge,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor = MaterialTheme.colorScheme.onSurface,
    shadowElevation = 4.dp,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().height(48.dp).padding(start = 4.dp, end = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = { actions.updateDrawerOpen(true) },
        modifier = Modifier.size(40.dp).feedbackTarget("mobile.map.drawer_button"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Menu,
          contentDescription = stringResource(Res.string.mobile_open_navigation_drawer),
          tint = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.size(22.dp),
        )
      }

      Box(
        modifier =
          Modifier.weight(1f)
            .height(40.dp)
            .feedbackTarget("mobile.map.search_input")
            .clickable(onClick = onOpenSearch)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.CenterStart,
      ) {
        Text(
          text = query.ifEmpty { stringResource(Res.string.mobile_search_placeholder) },
          style =
            if (query.isEmpty()) MaterialTheme.typography.bodyMedium
            else MaterialTheme.typography.bodyLarge,
          color =
            if (query.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (query.isNotEmpty()) {
        IconButton(
          onClick = { listActions.clearListSearchQuery() },
          modifier = Modifier.size(36.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = stringResource(Res.string.mobile_clear_search_content_description),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      MobileUploadStatusButton(
        counts = uiState.uploadStatusCounts,
        lastSyncedAt = uiState.lastSyncedAt,
        onRetryFailedUploads = actions::retryFailedUploads,
        onOpenUploads = actions::drawerOpenUploads,
        modifier = Modifier.padding(end = 4.dp),
      )

      UserAvatarButton(
        userName = uiState.userProfile.name,
        userInitials = uiState.userProfile.initials,
        onClick = { actions.updateUserProfileOpen(true) },
        userPhotoUrl = uiState.userProfile.photoUrl,
        avatarSize = 32.dp,
        modifier = Modifier.padding(start = 2.dp),
      )
    }
  }
}

/**
 * Full-screen Google Maps-style search overlay shown when the user taps or types into
 * [MobileMapSearchBar]. Displays matching map layers, data tables, and (while online) places, and
 * closes back to the map when a result is chosen or Back is tapped.
 */
@Composable
internal fun MobileFullScreenSearchOverlay(
  searchList: SearchableListUiState,
  listActions: SearchableListActions,
  topInset: Dp,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val focusRequester = remember { FocusRequester() }
  LaunchedEffect(Unit) { focusRequester.requestFocus() }

  val searchActions =
    remember(listActions, onClose) {
      object : SearchableListActions by listActions {
        override fun selectEntityFromList(entityId: String) {
          listActions.selectEntityFromList(entityId)
          onClose()
        }

        override fun selectPlace(placeId: String) {
          listActions.selectPlace(placeId)
          onClose()
        }

        override fun toggleNavigationToPlace(placeId: String) {
          listActions.toggleNavigationToPlace(placeId)
          onClose()
        }
      }
    }

  Surface(
    modifier = modifier.fillMaxSize().testTag(FULL_SCREEN_SEARCH_TAG),
    color = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(modifier = Modifier.fillMaxSize().padding(top = topInset)) {
      FullScreenSearchTopBar(
        query = searchList.query,
        onQueryChange = listActions::updateListSearchQuery,
        onClear = listActions::clearListSearchQuery,
        onClose = onClose,
        focusRequester = focusRequester,
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      if (!searchList.isOnline) {
        OfflineSearchBanner(
          entitiesCountNoun = searchList.entitiesCountNoun,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
      }

      SearchableListResultsBody(
        uiState = searchList,
        actions = searchActions,
        isSidePanel = false,
        showPlaces = true,
        modifier = Modifier.weight(1f).fillMaxWidth(),
      )
    }
  }
}

@Composable
private fun FullScreenSearchTopBar(
  query: String,
  onQueryChange: (String) -> Unit,
  onClear: () -> Unit,
  onClose: () -> Unit,
  focusRequester: FocusRequester,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  Surface(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
    shape = MaterialTheme.shapes.extraLarge,
    color =
      if (isFocused) MaterialTheme.colorScheme.surfaceContainerLowest
      else MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor = MaterialTheme.colorScheme.onSurface,
    border =
      if (isFocused) BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
      else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().height(48.dp).padding(start = 4.dp, end = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
          contentDescription = stringResource(Res.string.mobile_back),
          tint = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.size(22.dp),
        )
      }

      Box(
        modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
        contentAlignment = Alignment.CenterStart,
      ) {
        if (query.isEmpty()) {
          Text(
            text = stringResource(Res.string.mobile_search_placeholder),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        @Suppress("DEPRECATION")
        BasicTextField(
          value = query,
          onValueChange = onQueryChange,
          singleLine = true,
          textStyle =
            MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
          cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
          interactionSource = interactionSource,
          modifier =
            Modifier.fillMaxWidth()
              .focusRequester(focusRequester)
              .testTag(FULL_SCREEN_SEARCH_INPUT_TAG),
        )
      }

      if (query.isNotEmpty()) {
        IconButton(onClick = onClear, modifier = Modifier.size(36.dp)) {
          Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription = stringResource(Res.string.mobile_clear_search_content_description),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

/**
 * Single subtle upload status icon button (Google apps style: Drive/Docs/Photos). Muted cloud-done
 * when fully synced, primary cloud-upload when uploading, error cloud-off when failed. Clicking
 * opens a popup showing upload statistics ([counts], [lastSyncedAt]) and a retry button for failed
 * uploads.
 */
@Composable
internal fun MobileUploadStatusButton(
  counts: UploadStatusCounts,
  lastSyncedAt: Instant?,
  onRetryFailedUploads: () -> Unit,
  onOpenUploads: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val uploadingCount = counts.uploading
  val failedCount = counts.failed
  var showDetails by remember { mutableStateOf(false) }

  val (icon, tint, desc) =
    when {
      failedCount > 0 ->
        Triple(
          Icons.Outlined.CloudOff,
          MaterialTheme.colorScheme.error,
          pluralStringResource(Res.plurals.mobile_upload_status_failed, failedCount, failedCount),
        )
      uploadingCount > 0 ->
        Triple(
          Icons.Outlined.CloudUpload,
          MaterialTheme.colorScheme.primary,
          pluralStringResource(
            Res.plurals.mobile_upload_status_uploading,
            uploadingCount,
            uploadingCount,
          ),
        )
      else ->
        Triple(
          Icons.Outlined.CloudDone,
          MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = SurfaceAlphas.HIGH),
          stringResource(Res.string.mobile_upload_status_all_saved),
        )
    }

  Box(modifier = modifier) {
    IconButton(onClick = { showDetails = true }, modifier = Modifier.size(36.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = desc,
          tint = tint,
          modifier = Modifier.size(18.dp),
        )
        if (failedCount > 0 || uploadingCount > 0) {
          val count = if (failedCount > 0) failedCount else uploadingCount
          Text(
            text = "$count",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = tint,
          )
        }
      }
    }

    if (showDetails) {
      UploadStatusDetailsMenu(
        description = desc,
        counts = counts,
        lastSyncedAt = lastSyncedAt,
        onDismiss = { showDetails = false },
        onRetryFailedUploads = {
          showDetails = false
          onRetryFailedUploads()
        },
        onOpenUploads = {
          showDetails = false
          onOpenUploads()
        },
      )
    }
  }
}

@Composable
private fun UploadStatusDetailsMenu(
  description: String,
  counts: UploadStatusCounts,
  lastSyncedAt: Instant?,
  onDismiss: () -> Unit,
  onRetryFailedUploads: () -> Unit,
  onOpenUploads: () -> Unit,
) {
  val clock = LocalClock.current
  DropdownMenu(expanded = true, onDismissRequest = onDismiss) {
    DropdownMenuItem(
      text = {
        Column(modifier = Modifier.padding(4.dp)) {
          Text(
            text = description,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Spacer(Modifier.height(4.dp))
          Text(
            text =
              stringResource(
                Res.string.mobile_upload_status_summary,
                counts.synced,
                counts.uploading,
                counts.failed,
              ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(2.dp))
          val syncTimeText =
            if (counts.uploading > 0) {
              stringResource(Res.string.mobile_upload_status_syncing_now)
            } else {
              lastSyncedAt?.let { lastSyncedText(lastSyncedAge(it, clock.now())) }
            }
          if (syncTimeText != null) {
            Text(
              text = syncTimeText,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (counts.failed > 0) {
            Spacer(Modifier.height(8.dp))
            FilledTonalButton(onClick = onRetryFailedUploads, modifier = Modifier.fillMaxWidth()) {
              Text(
                stringResource(Res.string.mobile_retry_failed_uploads),
                style = MaterialTheme.typography.labelSmall,
              )
            }
          }
          Spacer(Modifier.height(8.dp))
          OutlinedButton(onClick = onOpenUploads, modifier = Modifier.fillMaxWidth()) {
            Text(
              stringResource(Res.string.mobile_view_uploads),
              style = MaterialTheme.typography.labelSmall,
            )
          }
        }
      },
      onClick = {},
    )
  }
}

/** "Last synced …" text for a sync that finished [age] ago. */
@Composable
private fun lastSyncedText(age: LastSyncedAge): String =
  when (age) {
    LastSyncedAge.JustNow -> stringResource(Res.string.mobile_upload_status_last_synced_just_now)
    is LastSyncedAge.Minutes ->
      pluralStringResource(
        Res.plurals.mobile_upload_status_last_synced_minutes_ago,
        age.count,
        age.count,
      )
    is LastSyncedAge.Hours ->
      pluralStringResource(
        Res.plurals.mobile_upload_status_last_synced_hours_ago,
        age.count,
        age.count,
      )
    is LastSyncedAge.Days ->
      pluralStringResource(
        Res.plurals.mobile_upload_status_last_synced_days_ago,
        age.count,
        age.count,
      )
  }
