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
package org.openforis.collectone.v2.web.ui.header

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Smartphone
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.ui.common.CloudAcaciaLogo
import org.openforis.collectone.v2.app.ui.common.DemoBadge
import org.openforis.collectone.v2.app.ui.common.UserAvatarProfileMenu
import org.openforis.collectone.v2.app.ui.common.platformAppEnvironment
import org.openforis.collectone.v2.core.forms.ui.LocalAppBrandFontFamily
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.web_open_mobile_app
import org.openforis.collectone.v2.web.ui.common.WebAboutDialog
import org.openforis.collectone.v2.web.ui.common.WebCompactLanguageSelector
import org.openforis.collectone.v2.web.ui.common.WebHeaderButton
import org.openforis.collectone.v2.web.ui.common.WebHeaderContext
import org.openforis.collectone.v2.web.ui.common.openExternalUrl
import org.openforis.collectone.v2.web.ui.common.platformMobileWebUrl

/** Test tag on the non-production header button that opens the mobile web app. */
internal const val WEB_HEADER_MOBILE_LINK_TAG = "web_header_mobile_link"

/** Drop shadow of [WebAppHeader]: X=0, Y=4, Blur=12, Spread=0, #000000 at 10% alpha. */
private val HeaderShadowOffsetY = 4.dp

private val HeaderShadowBlurRadius = 12.dp

private const val HEADER_SHADOW_ALPHA = 0.1f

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
  navigationIcon: (@Composable () -> Unit)? = null,
  context: @Composable () -> Unit = {},
  actions: (@Composable RowScope.() -> Unit)? = null,
) {
  val brandFont = LocalAppBrandFontFamily.current
  val mobileWebUrl = platformMobileWebUrl(platformAppEnvironment())

  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .zIndex(1f)
        .dropShadow(
          shape = RectangleShape,
          shadow =
            Shadow(
              radius = HeaderShadowBlurRadius,
              spread = 0.dp,
              color = Color.Black,
              offset = DpOffset(x = 0.dp, y = HeaderShadowOffsetY),
              alpha = HEADER_SHADOW_ALPHA,
            ),
        ),
    color = MaterialTheme.colorScheme.surfaceContainer,
  ) {
    Box(modifier = Modifier.fillMaxWidth().height(60.dp)) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .height(60.dp)
            .padding(start = if (navigationIcon != null) 4.dp else 16.dp, end = 48.dp),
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
          VerticalDivider(
            modifier = Modifier.height(28.dp).padding(horizontal = 4.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
          )
          context()
        }

        Spacer(modifier = Modifier.width(16.dp))

        // Right: save status, page actions, divider, language selector, and optional avatar.
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          if (showSaveStatus) {
            WebSaveStatusIndicator(saveStatus = uiState.saveStatus)
          }

          if (actions != null) {
            actions()

            if (mobileWebUrl != null || onSignOut != null || showLanguageSelector) {
              VerticalDivider(
                modifier = Modifier.height(24.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
              )
            }
          }

          if (mobileWebUrl != null) {
            WebHeaderButton(
              text = stringResource(Res.string.web_open_mobile_app),
              icon = Icons.Outlined.Smartphone,
              onClick = { openExternalUrl(mobileWebUrl) },
              modifier = Modifier.testTag(WEB_HEADER_MOBILE_LINK_TAG),
            )
          }

          if (showLanguageSelector) {
            WebCompactLanguageSelector(
              currentLanguageCode = uiState.languageCode,
              onLanguageChange = headerActions::updateLanguage,
            )
          }

          if (onSignOut != null) {
            WebUserAvatarProfileWidget(
              uiState = uiState,
              headerActions = headerActions,
              onSignOut = onSignOut,
            )
          }
        }
      }

      DemoBadge(modifier = Modifier.align(Alignment.TopEnd))
    }
  }
}

/**
 * Clickable user avatar icon that anchors and toggles the standard user profile card popup, whose
 * About item opens the [WebAboutDialog].
 */
@Composable
internal fun WebUserAvatarProfileWidget(
  uiState: WebAppHeaderUiState,
  headerActions: WebAppHeaderActions,
  onSignOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var isAboutOpen by remember { mutableStateOf(false) }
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
    onOpenOrganizations = headerActions::openOrganizations,
    onOpenAdminPanel = if (uiState.isPlatformAdmin) headerActions::openAdminPanel else null,
    onOpenAbout = { isAboutOpen = true },
  )
  if (isAboutOpen) {
    WebAboutDialog(onDismiss = { isAboutOpen = false })
  }
}
