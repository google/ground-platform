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
package org.openforis.collectone.v2.mobile.ui.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.SatelliteAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.mobile.resources.Res
import org.openforis.collectone.v2.mobile.resources.mobile_gps_auto_center
import org.openforis.collectone.v2.mobile.resources.mobile_gps_panned
import org.openforis.collectone.v2.mobile.resources.mobile_gps_status

/**
 * Combined GPS status / auto-center chip over the map: the GNSS fix ([gnssStatusLabel]) while the
 * camera follows the user, or "Panned" once the map was dragged away.
 */
@Composable
internal fun GnssStatusChip(isFollowingUser: Boolean, gnssStatusLabel: String) {
  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.92f),
    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
    border =
      BorderStroke(
        1.dp,
        if (isFollowingUser) {
          MaterialTheme.colorScheme.inversePrimary
        } else {
          MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.55f)
        },
      ),
    shadowElevation = 2.dp,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(
        imageVector =
          if (isFollowingUser) Icons.Outlined.SatelliteAlt else Icons.Outlined.MyLocation,
        contentDescription =
          if (isFollowingUser) {
            stringResource(Res.string.mobile_gps_auto_center)
          } else {
            stringResource(Res.string.mobile_gps_panned)
          },
        tint =
          if (isFollowingUser) {
            MaterialTheme.colorScheme.inversePrimary
          } else {
            MaterialTheme.colorScheme.inverseOnSurface
          },
        modifier = Modifier.size(14.dp),
      )
      Text(
        text =
          if (isFollowingUser) {
            stringResource(Res.string.mobile_gps_status, gnssStatusLabel)
          } else {
            stringResource(Res.string.mobile_gps_panned)
          },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.inverseOnSurface,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}
