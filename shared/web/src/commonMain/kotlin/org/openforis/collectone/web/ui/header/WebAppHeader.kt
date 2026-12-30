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
package org.openforis.collectone.web.ui.header

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.resources.Res as AppRes
import org.openforis.collectone.app.resources.app_about
import org.openforis.collectone.app.resources.app_admin_panel
import org.openforis.collectone.app.resources.app_manage_organizations
import org.openforis.collectone.app.resources.app_send_feedback
import org.openforis.collectone.app.ui.common.CloudAcaciaLogo
import org.openforis.collectone.app.ui.common.DemoBadge
import org.openforis.collectone.app.ui.common.UserAvatarProfileMenu
import org.openforis.collectone.ui.LocalAppBrandFontFamily
import org.openforis.collectone.ui.controls.DropdownMenuItem
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.clickable
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_more_options
import org.openforis.collectone.web.ui.common.LocalOpenWebFeedback
import org.openforis.collectone.web.ui.common.WebAboutDialog
import org.openforis.collectone.web.ui.common.WebCompactLanguageSelector
import org.openforis.collectone.web.ui.common.WebHeaderContext

/** Drop shadow of [WebAppHeader]: X=0, Y=4, Blur=12, Spread=0, #000000 at 10% alpha. */
private val HeaderShadowOffsetY = 4.dp

private val HeaderShadowBlurRadius = 12.dp

private const val HEADER_SHADOW_ALPHA = 0.1f

private val HeaderShadow =
  Shadow(
    radius = HeaderShadowBlurRadius,
    spread = 0.dp,
    color = Color.Black,
    offset = DpOffset(x = 0.dp, y = HeaderShadowOffsetY),
    alpha = HEADER_SHADOW_ALPHA,
  )

/**
 * Header shared by every page of the Collect One Web application.
 *
 * Displays, left to right:
 * - An optional [navigationIcon] (e.g. a Close button)
 * - Brand section: Collect One logo ([CloudAcaciaLogo]) and app name
 * - Page [context], typically a [WebHeaderContext]
 * - Save status indicator ([WebSaveStatusIndicator]), when [showSaveStatus] is true
 * - Page [actions]
 * - Compact language selector, unless [showLanguageSelector] is false (e.g. when the page shows its
 *   own, like the sign-in page)
 * - User profile: clickable avatar opening the user profile card with About and sign out, shown
 *   only when [onSignOut] is given
 */
@Composable
internal fun WebAppHeader(
  uiState: WebAppHeaderUiState,
  headerActions: WebAppHeaderActions,
  onSignOut: (() -> Unit)?,
  modifier: Modifier = Modifier,
  onLogoClick: (() -> Unit)? = headerActions::openSurveys,
  showLanguageSelector: Boolean = true,
  showSaveStatus: Boolean = true,
  showAppOverflowMenu: Boolean = true,
  compactSpacing: Boolean = false,
  navigationIcon: (@Composable () -> Unit)? = null,
  context: @Composable () -> Unit = {},
  actions: (@Composable RowScope.() -> Unit)? = null,
  overflowActions: (@Composable ColumnScope.(dismiss: () -> Unit) -> Unit)? = null,
  overflowContentDescription: String? = null,
) {
  Surface(
    modifier =
      modifier.fillMaxWidth().zIndex(1f).dropShadow(shape = RectangleShape, shadow = HeaderShadow),
    color = MaterialTheme.colorScheme.surfaceContainer,
  ) {
    Box(modifier = Modifier.fillMaxWidth().height(60.dp)) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .height(60.dp)
            .padding(
              start = if (navigationIcon != null) 4.dp else 16.dp,
              end = if (compactSpacing) 36.dp else 48.dp,
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Left: optional navigation icon, logo, app name, divider, and page context.
        Row(
          modifier = Modifier.weight(1f, fill = false),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          navigationIcon?.invoke()
          WebAppHeaderBrand(onLogoClick = onLogoClick)
          VerticalDivider(
            modifier = Modifier.height(28.dp).padding(horizontal = 4.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
          )
          context()
        }

        Spacer(modifier = Modifier.width(if (compactSpacing) 10.dp else 16.dp))

        WebAppHeaderTrailingSection(
          uiState = uiState,
          headerActions = headerActions,
          onSignOut = onSignOut,
          showLanguageSelector = showLanguageSelector,
          showSaveStatus = showSaveStatus,
          showAppOverflowMenu = showAppOverflowMenu,
          compactSpacing = compactSpacing,
          actions = actions,
          overflowActions = overflowActions,
          overflowContentDescription = overflowContentDescription,
        )
      }

      DemoBadge(modifier = Modifier.align(Alignment.TopEnd))
    }
  }
}

@Composable
private fun WebAppHeaderTrailingSection(
  uiState: WebAppHeaderUiState,
  headerActions: WebAppHeaderActions,
  onSignOut: (() -> Unit)?,
  showLanguageSelector: Boolean,
  showSaveStatus: Boolean,
  showAppOverflowMenu: Boolean,
  compactSpacing: Boolean,
  actions: (@Composable RowScope.() -> Unit)?,
  overflowActions: (@Composable ColumnScope.(dismiss: () -> Unit) -> Unit)?,
  overflowContentDescription: String?,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(if (compactSpacing) 8.dp else 12.dp),
  ) {
    if (showSaveStatus) {
      WebSaveStatusIndicator(saveStatus = uiState.saveStatus)
    }

    if (actions != null) {
      actions()

      if (onSignOut != null || showLanguageSelector || overflowActions != null) {
        VerticalDivider(
          modifier = Modifier.height(24.dp),
          color = MaterialTheme.colorScheme.outlineVariant,
        )
      }
    }

    if (showLanguageSelector) {
      WebCompactLanguageSelector(
        currentLanguageCode = uiState.languageCode,
        onLanguageChange = headerActions::updateLanguage,
      )
    }

    if (onSignOut != null) {
      WebUserAvatarProfileWidget(uiState = uiState, onSignOut = onSignOut)
    }

    val showAppItems = showAppOverflowMenu && onSignOut != null
    if (showAppItems || overflowActions != null) {
      WebHeaderOverflowMenu(
        uiState = uiState,
        headerActions = headerActions,
        showAppItems = showAppItems,
        compact = compactSpacing,
        overflowActions = overflowActions,
        overflowContentDescription = overflowContentDescription,
      )
    }
  }
}

@Composable
private fun WebAppHeaderBrand(onLogoClick: (() -> Unit)?) {
  val brandFont = LocalAppBrandFontFamily.current
  val brandModifier =
    if (onLogoClick != null) {
      Modifier.clip(MaterialTheme.shapes.small)
        .clickable(onClick = onLogoClick)
        .padding(horizontal = 4.dp, vertical = 2.dp)
    } else {
      Modifier
    }
  Row(
    modifier = brandModifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    CloudAcaciaLogo(modifier = Modifier.size(32.dp))
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
      Text(
        text = "OPEN FORIS",
        style =
          MaterialTheme.typography.labelSmall.copy(
            fontSize = 9.sp,
            lineHeight = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.1.sp,
          ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = "Collect One",
        style =
          MaterialTheme.typography.titleMedium.copy(
            fontFamily = brandFont,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.4.sp,
            lineHeight = 20.sp,
          ),
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

/**
 * Overflow menu (`⋮`) in the top-right of [WebAppHeader] holding page-specific [overflowActions]
 * (e.g. Manage survey), Manage organizations, Admin panel (for platform admins), and About.
 */
@Composable
private fun WebHeaderOverflowMenu(
  uiState: WebAppHeaderUiState,
  headerActions: WebAppHeaderActions,
  showAppItems: Boolean,
  compact: Boolean,
  overflowActions: (@Composable ColumnScope.(dismiss: () -> Unit) -> Unit)?,
  overflowContentDescription: String?,
) {
  var expanded by remember(overflowContentDescription) { mutableStateOf(false) }
  var isAboutOpen by remember { mutableStateOf(false) }
  Box {
    IconButton(
      onClick = { expanded = true },
      modifier = if (compact) Modifier.size(36.dp) else Modifier,
    ) {
      Icon(
        imageVector = Icons.Outlined.MoreVert,
        contentDescription =
          overflowContentDescription ?: stringResource(Res.string.formeditor_more_options),
      )
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      if (overflowActions != null) {
        overflowActions { expanded = false }
        if (showAppItems) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
      }
      if (showAppItems) {
        WebOverflowAppMenuItems(
          isPlatformAdmin = uiState.isPlatformAdmin,
          headerActions = headerActions,
          onDismiss = { expanded = false },
          onOpenAbout = { isAboutOpen = true },
        )
      }
    }
  }
  if (isAboutOpen) {
    WebAboutDialog(
      onDismiss = { isAboutOpen = false },
      onOpenLiveMetrics = headerActions::openImpact,
    )
  }
}

@Composable
private fun WebOverflowAppMenuItems(
  isPlatformAdmin: Boolean,
  headerActions: WebAppHeaderActions,
  onDismiss: () -> Unit,
  onOpenAbout: () -> Unit,
) {
  DropdownMenuItem(
    text = { Text(stringResource(AppRes.string.app_manage_organizations)) },
    leadingIcon = {
      Icon(
        imageVector = Icons.Outlined.Groups,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
    },
    onClick = {
      onDismiss()
      headerActions.openOrganizations()
    },
  )
  if (isPlatformAdmin) {
    DropdownMenuItem(
      text = { Text(stringResource(AppRes.string.app_admin_panel)) },
      leadingIcon = {
        Icon(
          imageVector = Icons.Outlined.AdminPanelSettings,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
      },
      onClick = {
        onDismiss()
        headerActions.openAdminPanel()
      },
    )
  }
  HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
  val openWebFeedback = LocalOpenWebFeedback.current
  if (openWebFeedback != null) {
    DropdownMenuItem(
      text = { Text(stringResource(AppRes.string.app_send_feedback)) },
      leadingIcon = {
        Icon(
          imageVector = Icons.Outlined.Feedback,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
      },
      onClick = {
        onDismiss()
        openWebFeedback()
      },
    )
  }
  DropdownMenuItem(
    text = { Text(stringResource(AppRes.string.app_about)) },
    leadingIcon = {
      Icon(
        imageVector = Icons.Outlined.Info,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
    },
    onClick = {
      onDismiss()
      onOpenAbout()
    },
  )
}

/**
 * Clickable user avatar icon that anchors and toggles the standard user profile card popup (user
 * info and sign out).
 */
@Composable
internal fun WebUserAvatarProfileWidget(
  uiState: WebAppHeaderUiState,
  onSignOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  UserAvatarProfileMenu(
    userName = uiState.userName,
    userEmail = uiState.userEmail,
    userInitials = uiState.userInitials,
    organization = uiState.userOrganizations,
    onSignOut = onSignOut,
    modifier = modifier,
    userPhotoUrl = uiState.userPhotoUrl,
    avatarSize = 36.dp,
    dropdownWidth = 320.dp,
  )
}
