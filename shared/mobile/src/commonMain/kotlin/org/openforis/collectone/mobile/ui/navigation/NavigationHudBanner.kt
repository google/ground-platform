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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.NavigationTargetKind
import org.openforis.collectone.app.domain.model.StraightLineNavigationState
import org.openforis.collectone.app.ui.map.SurveyMapWayfindingActions
import org.openforis.collectone.app.ui.text.toUiText
import org.openforis.collectone.mobile.resources.Res
import org.openforis.collectone.mobile.resources.mobile_arrived
import org.openforis.collectone.mobile.resources.mobile_bearing
import org.openforis.collectone.mobile.resources.mobile_compass_bearing_arrow
import org.openforis.collectone.mobile.resources.mobile_stop
import org.openforis.collectone.mobile.resources.mobile_stop_navigation_content_description
import org.openforis.collectone.mobile.resources.mobile_walk_minutes
import org.openforis.collectone.mobile.resources.mobile_wayfinding_subtitle
import org.openforis.collectone.ui.SurfaceAlphas
import org.openforis.collectone.ui.controls.Surface

/**
 * Interactive Straight-Line Navigation HUD Banner shown below the top search bar on the Map View
 * whenever straight-line navigation to a Geospatial Entity (`NavigationTargetKind.ENTITY`), Place
 * (`NavigationTargetKind.PLACE`), or Form Submission (`NavigationTargetKind.SUBMISSION`) is active.
 */
@Composable
internal fun StraightLineNavigationHudBanner(
  navState: StraightLineNavigationState,
  isDarkTheme: Boolean,
  actions: SurveyMapWayfindingActions,
  topInset: Dp = 0.dp,
) {
  val colors = MaterialTheme.colorScheme
  val topBarContainer = if (isDarkTheme) colors.primaryContainer else colors.primary
  val onTopBarContainer = if (isDarkTheme) colors.onPrimaryContainer else colors.onPrimary
  val accentColor =
    when (navState.targetKind) {
      NavigationTargetKind.ENTITY -> colors.tertiaryContainer
      NavigationTargetKind.PLACE -> colors.secondaryContainer
      NavigationTargetKind.SUBMISSION -> colors.inversePrimary
    }

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
    color = topBarContainer,
    contentColor = onTopBarContainer,
    shadowElevation = 6.dp,
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = topInset)) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        NavigationCompassRow(navState = navState, contentColor = onTopBarContainer)
        HorizontalDivider(color = onTopBarContainer.copy(alpha = 0.14f))
        NavigationControlStrip(
          contentColor = onTopBarContainer,
          onStopNavigation = actions::stopNavigation,
        )
      }

      // Bottom accent bar matching the active navigation target kind
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(2.5.dp)
            .background(accentColor.copy(alpha = SurfaceAlphas.STRONG))
      )
    }
  }
}

@Composable
private fun NavigationCompassRow(
  navState: StraightLineNavigationState,
  contentColor: androidx.compose.ui.graphics.Color,
) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    // Rotating Compass Arrow Badge
    Surface(
      modifier = Modifier.size(38.dp),
      shape = CircleShape,
      color = colors.secondaryContainer,
      contentColor = colors.onSecondaryContainer,
      border = BorderStroke(1.5.dp, colors.outlineVariant),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = Icons.Outlined.Navigation,
          contentDescription = stringResource(Res.string.mobile_compass_bearing_arrow),
          tint = colors.onSecondaryContainer,
          modifier =
            Modifier.size(19.dp)
              .graphicsLayer(rotationZ = navState.vector.bearingDegrees.toFloat()),
        )
      }
    }

    // Title & Subtitle
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = navState.targetTitle,
        style = MaterialTheme.typography.titleSmall,
        color = contentColor,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = navState.targetSubtitle,
        style = MaterialTheme.typography.labelSmall,
        color = contentColor.copy(alpha = SurfaceAlphas.STRONG),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    // Distance + Bearing + Walk Time Readout Column (never wraps vertically)
    NavigationMetricsColumn(navState = navState, contentColor = contentColor)
  }
}

@Composable
private fun NavigationMetricsColumn(
  navState: StraightLineNavigationState,
  contentColor: androidx.compose.ui.graphics.Color,
) {
  Column(
    horizontalAlignment = Alignment.End,
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text(
      text = navState.vector.distance.toUiText().resolve(),
      style =
        MaterialTheme.typography.titleMedium.copy(
          fontWeight = FontWeight.ExtraBold,
          color = contentColor,
        ),
      maxLines = 1,
      softWrap = false,
    )
    Text(
      text = stringResource(Res.string.mobile_bearing, navState.vector.formattedBearing),
      style =
        MaterialTheme.typography.labelSmall.copy(
          color = contentColor,
          fontWeight = FontWeight.Bold,
        ),
      maxLines = 1,
      softWrap = false,
    )
    Text(
      text =
        if (navState.vector.isArrived) {
          stringResource(Res.string.mobile_arrived)
        } else {
          pluralStringResource(
            Res.plurals.mobile_walk_minutes,
            navState.vector.estimatedWalkMinutes,
            navState.vector.estimatedWalkMinutes,
          )
        },
      style = MaterialTheme.typography.labelSmall,
      color = contentColor.copy(alpha = SurfaceAlphas.STRONG),
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      softWrap = false,
    )
  }
}

@Composable
private fun NavigationControlStrip(
  contentColor: androidx.compose.ui.graphics.Color,
  onStopNavigation: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = stringResource(Res.string.mobile_wayfinding_subtitle),
      style = MaterialTheme.typography.labelSmall,
      color = contentColor.copy(alpha = SurfaceAlphas.STRONG),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )

    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        onClick = onStopNavigation,
        shape = CircleShape,
        color = colors.errorContainer,
        contentColor = colors.onErrorContainer,
        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.6f)),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Close,
            contentDescription =
              stringResource(Res.string.mobile_stop_navigation_content_description),
            tint = colors.onErrorContainer,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = stringResource(Res.string.mobile_stop),
            style = MaterialTheme.typography.labelLarge,
            color = colors.onErrorContainer,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
          )
        }
      }
    }
  }
}
