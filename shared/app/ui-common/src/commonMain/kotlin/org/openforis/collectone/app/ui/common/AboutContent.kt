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
package org.openforis.collectone.app.ui.common

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.AppBuildConfig
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_about_blurb
import org.openforis.collectone.app.resources.app_about_product_name
import org.openforis.collectone.app.resources.app_about_version
import org.openforis.collectone.core.forms.ui.LocalAppBrandFontFamily

/** Test tag of [AboutContent]. */
const val ABOUT_CONTENT_TAG = "about_content"

/**
 * What the About screen of the mobile app and the About dialog of the web console show: the product
 * name with the app's [appVersion], what Collect One is for and its mission, and the attribution
 * line linking to the project's contributors ([ContributorsAttributionText]).
 *
 * [onVersionClick] is called on every tap on the version; the mobile app counts them to turn its
 * hidden debug mode on.
 *
 * A plain column of sections: add further sections as children here, and both apps show them.
 */
@Composable
fun AboutContent(
  modifier: Modifier = Modifier,
  appVersion: String = AppBuildConfig.APP_VERSION,
  appBuildNumber: String = AppBuildConfig.APP_BUILD_NUMBER,
  onVersionClick: (() -> Unit)? = null,
) {
  val version = formatAppVersionWithBuild(appVersion, appBuildNumber)
  Column(
    modifier = modifier.testTag(ABOUT_CONTENT_TAG),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      CloudAcaciaLogo(modifier = Modifier.size(40.dp))
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = stringResource(Res.string.app_about_product_name),
          style =
            MaterialTheme.typography.titleMedium.copy(
              fontFamily = LocalAppBrandFontFamily.current,
              fontWeight = FontWeight.Bold,
            ),
          color = MaterialTheme.colorScheme.onSurface,
        )
        if (version.isNotEmpty()) {
          Text(
            text = stringResource(Res.string.app_about_version, version),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            // A hidden gesture: no ripple, pointer icon, or click semantics give it away.
            modifier =
              Modifier.testTag(ABOUT_VERSION_TAG).pointerInput(onVersionClick) {
                if (onVersionClick != null) detectTapGestures { onVersionClick() }
              },
          )
        }
      }
    }
    Text(
      text = stringResource(Res.string.app_about_blurb),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurface,
    )
    ContributorsAttributionText()
  }
}

/** Test tag of the app version on the About screen and dialog. */
const val ABOUT_VERSION_TAG = "about-version"
