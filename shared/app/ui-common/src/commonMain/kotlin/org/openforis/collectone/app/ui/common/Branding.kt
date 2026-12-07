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

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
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
import org.openforis.collectone.app.domain.model.AppEnvironment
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
 * Formats an app [version] string for compact display as a badge (e.g., `"2.0.0-SNAPSHOT"` →
 * `"v2.0.0-SNAPSHOT"`), preserving an existing `v`/`V` prefix.
 */
fun formatAppVersionBadge(version: String): String {
  val trimmed = version.trim()
  if (trimmed.isEmpty()) return ""
  return if (trimmed.first().equals('v', ignoreCase = true)) trimmed else "v$trimmed"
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
  appVersion: String = org.openforis.collectone.app.domain.model.AppBuildConfig.APP_VERSION,
  extraActions: @Composable RowScope.() -> Unit = {},
) {
  if (!environment.isNonProduction) return
  val tint = MaterialTheme.colorScheme.primary
  val versionLabel = formatAppVersionBadge(appVersion).ifEmpty { DEV_TOOLS_FOOTER_LABEL }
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

/**
 * Renders the Collect One World Lens Badge "Windswept Savanna & Tapered-Wingtip Base" vector logo
 * (`shared/assets/logo.svg` • Variant 1C-4 • `viewBox="0 0 512 512"`).
 */
@Composable
fun CloudAcaciaLogo(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val s = size.minDimension / 512f
    val outerLensRing = Color(0xFF1259B8)
    val innerSageSky = Color(0xFF93C62D)
    val savannaSunAmber = Color(0xFFFFE082)
    val darkSilhouette = Color(0xFF14261E)

    clipPath(buildAboveGroundClipPath(s)) {
      // 1. Outer World Lens Ring (#1259B8, cx=256, cy=256, r=236)
      drawCircle(color = outerLensRing, radius = 236f * s, center = Offset(256f * s, 256f * s))

      clipPath(buildLensClipPath(s)) {
        // 2. Inner Green Sky Lens (#93C62D, cx=256, cy=256, r=216)
        drawCircle(color = innerSageSky, radius = 216f * s, center = Offset(256f * s, 256f * s))
        // 3. Soft Savanna Sun-Amber Disc (#FFE082, cx=256, cy=288, r=142)
        drawCircle(color = savannaSunAmber, radius = 142f * s, center = Offset(256f * s, 288f * s))
        drawAcaciaSilhouette(s = s, color = darkSilhouette)
      }
    }

    drawSavannaBase(s = s, silhouetteColor = darkSilhouette, accentColor = innerSageSky)
  }
}

private fun buildAboveGroundClipPath(s: Float): Path =
  Path().apply {
    moveTo(0f, 0f)
    lineTo(512f * s, 0f)
    // Cut hidden under the base arch: right ring end, across the lens, left ring end.
    lineTo(512f * s, 445.8f * s)
    lineTo(394.81f * s, 421.49f * s)
    cubicTo(307.21f * s, 395.01f * s, 208.62f * s, 396.31f * s, 121.83f * s, 425.28f * s)
    lineTo(0f, 452.02f * s)
    close()
  }

private fun buildLensClipPath(s: Float): Path =
  Path().apply {
    addOval(Rect(left = 40f * s, top = 40f * s, right = 472f * s, bottom = 472f * s))
  }

private fun DrawScope.drawAcaciaSilhouette(s: Float, color: Color) {
  // 4. Silhouette (#14261E): Windswept Umbrella Acacia Upper Crown
  val upperCrownPath =
    Path().apply {
      moveTo(94f * s, 186f * s)
      cubicTo(88f * s, 168f * s, 120f * s, 122f * s, 180f * s, 126f * s)
      cubicTo(208f * s, 94f * s, 272f * s, 90f * s, 310f * s, 122f * s)
      cubicTo(354f * s, 110f * s, 416f * s, 134f * s, 430f * s, 174f * s)
      cubicTo(434f * s, 186f * s, 420f * s, 194f * s, 394f * s, 192f * s)
      cubicTo(330f * s, 184f * s, 206f * s, 186f * s, 124f * s, 194f * s)
      cubicTo(104f * s, 196f * s, 96f * s, 194f * s, 94f * s, 186f * s)
      close()
    }
  drawPath(path = upperCrownPath, color = color)

  // 5. Silhouette (#14261E): Windswept Lower-Left Cloud Bough
  val lowerLeftBoughPath =
    Path().apply {
      moveTo(68f * s, 260f * s)
      cubicTo(64f * s, 242f * s, 92f * s, 212f * s, 136f * s, 216f * s)
      cubicTo(172f * s, 208f * s, 210f * s, 226f * s, 218f * s, 250f * s)
      cubicTo(222f * s, 264f * s, 206f * s, 272f * s, 184f * s, 270f * s)
      cubicTo(152f * s, 266f * s, 116f * s, 268f * s, 88f * s, 272f * s)
      cubicTo(74f * s, 274f * s, 70f * s, 268f * s, 68f * s, 260f * s)
      close()
    }
  drawPath(path = lowerLeftBoughPath, color = color)

  // 6. Silhouette (#14261E): Windswept S-Curve Trunk & Crescent Left Branch
  val trunkPath =
    Path().apply {
      moveTo(200f * s, 412f * s)
      cubicTo(222f * s, 376f * s, 235f * s, 340f * s, 240f * s, 308f * s)
      cubicTo(200f * s, 302f * s, 164f * s, 288f * s, 138f * s, 264f * s)
      lineTo(154f * s, 264f * s)
      cubicTo(178f * s, 280f * s, 212f * s, 286f * s, 246f * s, 286f * s)
      cubicTo(254f * s, 250f * s, 266f * s, 214f * s, 278f * s, 182f * s)
      lineTo(296f * s, 182f * s)
      cubicTo(282f * s, 218f * s, 273f * s, 256f * s, 271f * s, 298f * s)
      cubicTo(269f * s, 340f * s, 278f * s, 376f * s, 300f * s, 412f * s)
      close()
    }
  drawPath(path = trunkPath, color = color)
}

private fun DrawScope.drawSavannaBase(s: Float, silhouetteColor: Color, accentColor: Color) {
  // 7. Silhouette (#14261E): Tapered-Wingtip Savanna Base Arch (x=94..423)
  val baseArchPath =
    Path().apply {
      moveTo(93.93f * s, 427.6f * s)
      cubicTo(93.93f * s, 418f * s, 188.47f * s, 383.2f * s, 256f * s, 382f * s)
      cubicTo(325.43f * s, 380.8f * s, 422.63f * s, 413.2f * s, 422.63f * s, 422.8f * s)
      cubicTo(422.63f * s, 431.2f * s, 405.97f * s, 433.6f * s, 380.97f * s, 430f * s)
      cubicTo(314.32f * s, 419.2f * s, 199.27f * s, 421.6f * s, 134.45f * s, 433.6f * s)
      cubicTo(110.14f * s, 437.2f * s, 93.93f * s, 434.8f * s, 93.93f * s, 427.6f * s)
      close()
    }
  drawPath(path = baseArchPath, color = silhouetteColor)

  // 8. Inner Green Tone (#93C62D): Tapered Horizontal Accent Line
  val horizonAccentPath =
    Path().apply {
      moveTo(147.95f * s, 420.4f * s)
      cubicTo(208.73f * s, 397.6f * s, 301.82f * s, 395.2f * s, 364.31f * s, 415.6f * s)
      cubicTo(301.82f * s, 404.8f * s, 210.08f * s, 407.2f * s, 147.95f * s, 420.4f * s)
      close()
    }
  drawPath(path = horizonAccentPath, color = accentColor)
}
