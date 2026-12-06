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
package org.openforis.collectone.mobile.ui.drawer

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.resources.Res as AppRes
import org.openforis.collectone.app.resources.app_about
import org.openforis.collectone.app.ui.common.CloudAcaciaLogo
import org.openforis.collectone.app.ui.common.device.LocalMobileTopInset
import org.openforis.collectone.app.ui.text.nameRes
import org.openforis.collectone.core.forms.ui.BadgeTone
import org.openforis.collectone.core.forms.ui.LocalAppBrandFontFamily
import org.openforis.collectone.core.forms.ui.TonalBadge
import org.openforis.collectone.core.forms.ui.controls.NavigationDrawerItem
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.backdropClickable
import org.openforis.collectone.mobile.resources.Res
import org.openforis.collectone.mobile.resources.mobile_brand_organization
import org.openforis.collectone.mobile.resources.mobile_brand_product
import org.openforis.collectone.mobile.resources.mobile_drawer_current_survey
import org.openforis.collectone.mobile.resources.mobile_drawer_offline_maps
import org.openforis.collectone.mobile.resources.mobile_drawer_offline_maps_subtitle
import org.openforis.collectone.mobile.resources.mobile_drawer_settings
import org.openforis.collectone.mobile.resources.mobile_drawer_settings_subtitle
import org.openforis.collectone.mobile.resources.mobile_drawer_surveys
import org.openforis.collectone.mobile.resources.mobile_drawer_surveys_downloaded
import org.openforis.collectone.mobile.resources.mobile_drawer_tos_subtitle
import org.openforis.collectone.mobile.resources.mobile_terms_of_service_title
import org.openforis.collectone.mobile.resources.mobile_uploads_title
import org.openforis.collectone.mobile.ui.navigation.MobileRoute

/** Test tag of the navigation drawer's panel. */
internal const val NAVIGATION_DRAWER_TAG = "navigation-drawer"

private val DrawerWidth = 308.dp

/** The drawer closes when swiped toward the left edge by more than this fraction of its width. */
private const val DRAWER_CLOSE_FRACTION = 0.3f

/** The drawer closes when flung toward the left edge faster than this, per second. */
private val DrawerCloseVelocity = 400.dp

/**
 * Hamburger Navigation Drawer overlay providing options to:
 * 1. Surveys (downloaded surveys screen with button to browse & download more surveys)
 * 2. Uploads
 * 3. Offline maps
 * 4. Change settings
 * 5. View Terms of Service
 * 6. About (the app's purpose, version, and contributors)
 *
 * User profile details and Sign out live in the top-right user avatar account menu.
 *
 * The drawer has no Close button: tapping outside it or swiping it toward the left edge closes it.
 */
@Composable
internal fun MainSurveyNavigationDrawerOverlay(
  uiState: MobileDrawerUiState,
  actions: MobileDrawerActions,
) {
  val brandFont = LocalAppBrandFontFamily.current
  val organizationName = stringResource(Res.string.mobile_brand_organization)
  val productName = stringResource(Res.string.mobile_brand_product)
  // How far the drawer has been dragged toward the left edge, in pixels (0 or less).
  var dragOffset by remember { mutableFloatStateOf(0f) }
  val density = LocalDensity.current
  val drawerWidthPx = with(density) { DrawerWidth.toPx() }
  val closeVelocityPx = with(density) { DrawerCloseVelocity.toPx() }
  Box(
    modifier =
      Modifier.fillMaxSize()
        .draggable(
          orientation = Orientation.Horizontal,
          state =
            rememberDraggableState { delta ->
              dragOffset = (dragOffset + delta).coerceIn(-drawerWidthPx, 0f)
            },
          onDragStopped = { velocity ->
            // Swiped far or fast enough toward the edge: slide the rest of the way and close.
            val closes =
              dragOffset < -drawerWidthPx * DRAWER_CLOSE_FRACTION || velocity < -closeVelocityPx
            animate(dragOffset, if (closes) -drawerWidthPx else 0f) { value, _ ->
              dragOffset = value
            }
            if (closes) actions.updateDrawerOpen(false)
          },
        )
  ) {
    // Scrim backdrop
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f))
          .backdropClickable { actions.updateDrawerOpen(false) }
    )

    // M3 ModalDrawerSheet Panel
    ModalDrawerSheet(
      modifier =
        Modifier.fillMaxHeight()
          .width(DrawerWidth)
          .offset { IntOffset(dragOffset.roundToInt(), 0) }
          .testTag(NAVIGATION_DRAWER_TAG),
      drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
      Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Column(modifier = Modifier.fillMaxWidth()) {
          // Brand Header with naturalistic Ground landscape background
          Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
          ) {
            Box(modifier = Modifier.fillMaxWidth()) {
              DrawerHeaderBackground(
                isDarkTheme = uiState.isDarkTheme,
                scrimColor = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.matchParentSize(),
              )

              val topInset = LocalMobileTopInset.current
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .padding(start = 18.dp, top = topInset + 20.dp, end = 18.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  CloudAcaciaLogo(modifier = Modifier.size(30.dp))
                  Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Text(
                      text = organizationName.uppercase(),
                      style =
                        MaterialTheme.typography.labelSmall.copy(
                          fontSize = 9.sp,
                          lineHeight = 10.sp,
                          fontWeight = FontWeight.Bold,
                          letterSpacing = 1.1.sp,
                        ),
                      color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                    Text(
                      text = productName,
                      style =
                        MaterialTheme.typography.titleLarge.copy(
                          fontFamily = brandFont,
                          fontWeight = FontWeight.ExtraBold,
                          letterSpacing = 0.5.sp,
                          lineHeight = 22.sp,
                        ),
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                  }
                }
              }
            }
          }

          // Active Survey Summary Banner
          Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Text(
                text = stringResource(Res.string.mobile_drawer_current_survey),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = uiState.activeSurveyTitle,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          // Navigation Drawer Options using M3 NavigationDrawerItem
          Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            DrawerMenuItem(
              icon = Icons.Outlined.SwapHoriz,
              title = stringResource(Res.string.mobile_drawer_surveys),
              subtitle =
                pluralStringResource(
                  Res.plurals.mobile_drawer_surveys_downloaded,
                  uiState.downloadedSurveyCount,
                  uiState.downloadedSurveyCount,
                ),
              selected = uiState.activePage == MobileRoute.DownloadedSurveys,
              onClick = actions::drawerSwitchSurveys,
            )
            DrawerMenuItem(
              icon = Icons.Outlined.CloudUpload,
              title = stringResource(Res.string.mobile_uploads_title),
              subtitle = null,
              badgeText =
                if (uiState.pendingUploadCount > 0) "${uiState.pendingUploadCount}" else null,
              badgeTone = BadgeTone.WARNING,
              selected = uiState.activePage == MobileRoute.Uploads,
              onClick = actions::drawerOpenUploads,
            )
            DrawerMenuItem(
              icon = Icons.Outlined.Map,
              title = stringResource(Res.string.mobile_drawer_offline_maps),
              subtitle = stringResource(Res.string.mobile_drawer_offline_maps_subtitle),
              selected = uiState.activePage == MobileRoute.OfflineMaps,
              onClick = actions::drawerManageOfflineMaps,
            )
            DrawerMenuItem(
              icon = Icons.Outlined.Settings,
              title = stringResource(Res.string.mobile_drawer_settings),
              subtitle =
                stringResource(
                  Res.string.mobile_drawer_settings_subtitle,
                  stringResource(uiState.unitSystem.areaUnit.nameRes),
                ),
              selected = uiState.activePage == MobileRoute.Settings,
              onClick = actions::drawerOpenSettings,
            )
            DrawerMenuItem(
              icon = Icons.Outlined.Description,
              title = stringResource(Res.string.mobile_terms_of_service_title),
              subtitle = stringResource(Res.string.mobile_drawer_tos_subtitle),
              selected = false,
              onClick = actions::drawerViewTermsOfService,
            )
            DrawerMenuItem(
              icon = Icons.Outlined.Info,
              title = stringResource(AppRes.string.app_about),
              subtitle = null,
              selected = uiState.activePage == MobileRoute.About,
              onClick = actions::drawerOpenAbout,
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun DrawerMenuItem(
  icon: ImageVector,
  title: String,
  subtitle: String? = null,
  selected: Boolean,
  badgeText: String? = null,
  badgeTone: BadgeTone = BadgeTone.PRIMARY,
  isDestructive: Boolean = false,
  onClick: () -> Unit,
) {
  val itemColor =
    if (isDestructive) {
      MaterialTheme.colorScheme.error
    } else {
      MaterialTheme.colorScheme.onSurface
    }
  NavigationDrawerItem(
    label = {
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
          color = itemColor,
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color =
              if (isDestructive) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
          )
        }
      }
    },
    badge = badgeText?.let { countText -> { TonalBadge(text = countText, tone = badgeTone) } },
    selected = selected,
    onClick = onClick,
    icon = {
      Icon(
        imageVector = icon,
        contentDescription = title,
        tint = itemColor,
        modifier = Modifier.size(20.dp),
      )
    },
    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
  )
}
