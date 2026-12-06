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
package org.openforis.collectone.mobile.ui.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.DeviceStorageInfo
import org.openforis.collectone.app.resources.Res as AppRes
import org.openforis.collectone.app.resources.app_about
import org.openforis.collectone.app.ui.common.AboutContent
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.resources.Res as UiRes
import org.openforis.collectone.core.forms.ui.resources.help_title
import org.openforis.collectone.core.forms.ui.resources.visit_website_title
import org.openforis.collectone.mobile.resources.Res
import org.openforis.collectone.mobile.resources.mobile_back
import org.openforis.collectone.mobile.resources.mobile_debug_mode_on
import org.openforis.collectone.mobile.resources.mobile_settings_storage_title
import org.openforis.collectone.mobile.ui.navigation.MobileRoute
import org.openforis.collectone.mobile.ui.settings.DeviceStorageBreakdownCard
import org.openforis.collectone.mobile.ui.settings.SettingsCategory
import org.openforis.collectone.mobile.ui.settings.SettingsItem

private const val WEBSITE_URL = "https://collectone.org"

/**
 * The About screen ([MobileRoute.About]), opened from the navigation drawer: the product name and
 * app version, what Collect One is for and its mission, device storage breakdown, website link, and
 * the link to the project's contributors ([AboutContent], shared with the web console), in a
 * scrolling column under a top bar whose Back arrow calls [onBack].
 *
 * Tapping the version ([onVersionClick]) ten times turns on the hidden debug mode, which the screen
 * then says is on ([isDebugMode]); Settings turns it off.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AboutScreen(
  onBack: () -> Unit,
  storage: DeviceStorageInfo? = null,
  isDebugMode: Boolean = false,
  onVersionClick: () -> Unit = {},
) {
  val uriHandler = LocalUriHandler.current
  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text(text = stringResource(AppRes.string.app_about)) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(
              imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
              contentDescription = stringResource(Res.string.mobile_back),
            )
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
          ),
      )
    }
  ) { innerPadding ->
    Column(
      modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        AboutContent(onVersionClick = onVersionClick)
        if (isDebugMode) {
          Text(
            text = stringResource(Res.string.mobile_debug_mode_on),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
      if (storage != null) {
        HorizontalDivider()
        SettingsCategory(title = stringResource(Res.string.mobile_settings_storage_title)) {
          Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            DeviceStorageBreakdownCard(storage = storage)
          }
        }
      }
      HorizontalDivider()
      SettingsCategory(title = stringResource(UiRes.string.help_title)) {
        SettingsItem(
          icon = Icons.AutoMirrored.Outlined.OpenInNew,
          title = stringResource(UiRes.string.visit_website_title),
          summary = WEBSITE_URL,
          onClick = { uriHandler.openUri(WEBSITE_URL) },
        )
      }
    }
  }
}
