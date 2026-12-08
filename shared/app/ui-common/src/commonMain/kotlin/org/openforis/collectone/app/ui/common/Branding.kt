/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.app.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.painterResource
import org.openforis.collectone.app.domain.model.AppBuildConfig
import org.openforis.collectone.app.domain.model.AppEnvironment
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_logo
import org.openforis.collectone.core.forms.ui.AppAccentColors
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.clickable

/** Label displayed on the demo ribbon across all Mobile and Web pages. */
const val DEMO_BADGE_TEXT = "DEMO"

/** Label displayed on UI components that are only visible to platform administrators. */
const val ADMIN_ONLY_BADGE_TEXT = "Admin only"

/** Copyright year displayed in the attribution line ([ContributorsAttributionText]). */
const val DEMO_ATTRIBUTION_COPYRIGHT_YEAR = 2026

/** Contributors label displayed and linked in the attribution line. */
const val DEMO_ATTRIBUTION_CONTRIBUTORS_LABEL = "The Collect One Contributors"

/** Contributors graph URL linked from the attribution line. */
const val DEMO_ATTRIBUTION_CONTRIBUTORS_URL =
  "https://github.com/google/ground-platform/graphs/contributors?all=1"

/** Attribution line shown on the About screen of the mobile app and the web console. */
const val DEMO_ATTRIBUTION_FOOTER_TEXT =
  "© $DEMO_ATTRIBUTION_COPYRIGHT_YEAR $DEMO_ATTRIBUTION_CONTRIBUTORS_LABEL"

/** Label of the debugging tools trigger in the non-production web footer. */
const val DEV_TOOLS_FOOTER_LABEL = "Debugging tools"

/** Test tag on the debugging tools trigger in [DevToolsFooterBar]. */
const val DEV_TOOLS_FOOTER_BUTTON_TAG = "dev_tools_footer_button"

/**
 * Formats an app [version] with an optional [buildNumber] appended in parentheses (e.g., `"2.0.0"`
 * and `"42"` → `"2.0.0 (42)"`). Returns `""` when [version] is blank, and omits the parentheses
 * when [buildNumber] is blank.
 */
fun formatAppVersionWithBuild(version: String, buildNumber: String = ""): String {
  val trimmedVersion = version.trim()
  if (trimmedVersion.isEmpty()) return ""
  val trimmedBuild = buildNumber.trim()
  return if (trimmedBuild.isEmpty()) trimmedVersion else "$trimmedVersion ($trimmedBuild)"
}

/**
 * Formats an app [version] (and optional [buildNumber]) for compact display as a badge (e.g.,
 * `"2.0.0-SNAPSHOT"` and `"42"` → `"v2.0.0-SNAPSHOT (42)"`), preserving an existing `v`/`V` prefix.
 */
fun formatAppVersionBadge(version: String, buildNumber: String = ""): String {
  val formatted = formatAppVersionWithBuild(version, buildNumber)
  if (formatted.isEmpty()) return ""
  return if (formatted.first().equals('v', ignoreCase = true)) formatted else "v$formatted"
}

/**
 * Diagonal corner ribbon displaying [DEMO_BADGE_TEXT] on the right side of the toolbar, indicating
 * that the app is running as a demo build.
 */
@Composable
fun DemoBadge(modifier: Modifier = Modifier) {
  Box(
    modifier = modifier.size(56.dp).clipToBounds(),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier.offset(x = 9.dp, y = (-9).dp)
          .requiredWidth(84.dp)
          .height(15.dp)
          .rotate(45f)
          .background(AppAccentColors.WarningAmber),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = DEMO_BADGE_TEXT,
        style =
          MaterialTheme.typography.labelSmall.copy(
            fontSize = 9.sp,
            lineHeight = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.0.sp,
          ),
        color = Color.White,
        maxLines = 1,
      )
    }
  }
}

/**
 * Compact admin shield icon flagging UI components that are only available to platform
 * administrators, making it clear not all users can see them.
 */
@Composable
fun AdminOnlyBadge(modifier: Modifier = Modifier) {
  Icon(
    imageVector = Icons.Outlined.AdminPanelSettings,
    contentDescription = ADMIN_ONLY_BADGE_TEXT,
    tint = MaterialTheme.colorScheme.tertiary,
    modifier = modifier.size(18.dp),
  )
}

/**
 * The attribution line [DEMO_ATTRIBUTION_FOOTER_TEXT], whose contributors label links to the
 * project's contributors ([DEMO_ATTRIBUTION_CONTRIBUTORS_URL]).
 */
@Composable
fun ContributorsAttributionText(
  modifier: Modifier = Modifier,
  style: TextStyle = MaterialTheme.typography.bodySmall,
  color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
  val linkColor = MaterialTheme.colorScheme.primary
  Text(
    text =
      buildAnnotatedString {
        append("© $DEMO_ATTRIBUTION_COPYRIGHT_YEAR ")
        withLink(
          LinkAnnotation.Url(
            url = DEMO_ATTRIBUTION_CONTRIBUTORS_URL,
            styles =
              TextLinkStyles(
                style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
              ),
          )
        ) {
          append(DEMO_ATTRIBUTION_CONTRIBUTORS_LABEL)
        }
      },
    modifier = modifier,
    style = style,
    color = color,
  )
}

/**
 * Slim bottom footer bar of the web console with the [onOpenDevTools] trigger (a bug icon and the
 * formatted [appVersion] badge) plus optional [extraActions] links (such as the mobile web link).
 *
 * Only rendered in non-production builds ([AppEnvironment.DEV] and [AppEnvironment.STAGING]);
 * hidden in [AppEnvironment.PROD]. The app's full version and attribution are also on the About
 * screen ([AboutContent]).
 */
@Composable
fun DevToolsFooterBar(
  onOpenDevTools: () -> Unit,
  modifier: Modifier = Modifier,
  environment: AppEnvironment = currentAppEnvironment(),
  appVersion: String = AppBuildConfig.APP_VERSION,
  appBuildNumber: String = AppBuildConfig.APP_BUILD_NUMBER,
  extraActions: @Composable RowScope.() -> Unit = {},
) {
  if (!environment.isNonProduction) return
  val tint = MaterialTheme.colorScheme.primary
  val versionLabel =
    formatAppVersionBadge(appVersion, appBuildNumber).ifEmpty { DEV_TOOLS_FOOTER_LABEL }
  Surface(
    modifier = modifier.fillMaxWidth(),
    color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth().heightIn(min = 18.dp).padding(horizontal = 12.dp, vertical = 2.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier =
          Modifier.testTag(DEV_TOOLS_FOOTER_BUTTON_TAG)
            .clip(MaterialTheme.shapes.extraSmall)
            .clickable(role = Role.Button, onClick = onOpenDevTools),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Outlined.BugReport,
          contentDescription = DEV_TOOLS_FOOTER_LABEL,
          tint = tint,
          modifier = Modifier.size(14.dp),
        )
        Text(
          text = versionLabel,
          style =
            MaterialTheme.typography.labelSmall.copy(
              fontSize = 10.sp,
              lineHeight = 12.sp,
              fontWeight = FontWeight.Medium,
            ),
          color = tint,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      extraActions()
    }
  }
}

/** Renders the circular Collect One app logo (`Res.drawable.app_logo`). */
@Composable
fun CloudAcaciaLogo(modifier: Modifier = Modifier) {
  Image(
    painter = painterResource(Res.drawable.app_logo),
    contentDescription = null,
    contentScale = ContentScale.Fit,
    modifier = modifier.clip(CircleShape),
  )
}
