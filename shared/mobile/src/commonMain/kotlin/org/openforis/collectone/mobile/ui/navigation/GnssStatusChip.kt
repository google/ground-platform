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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.SatelliteAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.mobile.resources.Res
import org.openforis.collectone.mobile.resources.mobile_gps_auto_center
import org.openforis.collectone.mobile.resources.mobile_gps_status
import org.openforis.collectone.mobile.resources.mobile_recenter
import org.openforis.collectone.mobile.resources.mobile_recenter_content_description

/** Test tag of the GPS chip at the top left of the Main Survey's map. */
internal const val GNSS_STATUS_CHIP_TAG = "mainSurveyGnssStatusChip"

/**
 * The GPS chip at the top left of the map: the accuracy of the GNSS fix ([gnssStatusLabel], blank
 * while there is no fix) and, once the map was dragged away from the user's location
 * ([isFollowingUser] is false), Recenter. While it offers Recenter the whole chip is a button that
 * calls [onRecenter]; while the camera follows the user it only shows the accuracy.
 */
@Composable
internal fun GnssStatusChip(
  isFollowingUser: Boolean,
  gnssStatusLabel: String,
  onRecenter: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val shape = MaterialTheme.shapes.large
  val color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.92f)
  val contentColor = MaterialTheme.colorScheme.inverseOnSurface
  val border =
    BorderStroke(
      1.dp,
      if (isFollowingUser) {
        MaterialTheme.colorScheme.inversePrimary
      } else {
        MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.55f)
      },
    )
  val content =
    @Composable {
      GnssStatusChipContent(isFollowingUser = isFollowingUser, gnssStatusLabel = gnssStatusLabel)
    }
  if (isFollowingUser) {
    Surface(
      modifier = modifier.testTag(GNSS_STATUS_CHIP_TAG),
      shape = shape,
      color = color,
      contentColor = contentColor,
      border = border,
      shadowElevation = 2.dp,
      content = content,
    )
  } else {
    val recenterDescription = stringResource(Res.string.mobile_recenter_content_description)
    Surface(
      onClick = onRecenter,
      modifier =
        modifier.testTag(GNSS_STATUS_CHIP_TAG).semantics {
          contentDescription = recenterDescription
          role = Role.Button
        },
      shape = shape,
      color = color,
      contentColor = contentColor,
      border = border,
      shadowElevation = 2.dp,
      content = content,
    )
  }
}

/** The accuracy of the fix, when there is one, then Recenter while the map is panned away. */
@Composable
private fun GnssStatusChipContent(isFollowingUser: Boolean, gnssStatusLabel: String) {
  Row(
    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    val hasFix = gnssStatusLabel.isNotEmpty()
    if (hasFix) {
      Icon(
        imageVector = Icons.Outlined.SatelliteAlt,
        contentDescription =
          if (isFollowingUser) stringResource(Res.string.mobile_gps_auto_center) else null,
        tint =
          if (isFollowingUser) {
            MaterialTheme.colorScheme.inversePrimary
          } else {
            MaterialTheme.colorScheme.inverseOnSurface
          },
        modifier = Modifier.size(14.dp),
      )
      Text(
        text = stringResource(Res.string.mobile_gps_status, gnssStatusLabel),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
      )
    }
    if (!isFollowingUser) {
      if (hasFix) {
        VerticalDivider(
          modifier = Modifier.height(14.dp),
          color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.55f),
        )
      }
      Icon(
        imageVector = Icons.Outlined.MyLocation,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.inversePrimary,
        modifier = Modifier.size(14.dp),
      )
      Text(
        text = stringResource(Res.string.mobile_recenter),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.inversePrimary,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}
