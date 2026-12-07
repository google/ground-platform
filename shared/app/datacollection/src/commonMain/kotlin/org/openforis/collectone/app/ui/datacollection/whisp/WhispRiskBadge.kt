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
package org.openforis.collectone.app.ui.datacollection.whisp

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.whisp.WhispRiskLevel
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_risk_level_high
import org.openforis.collectone.app.resources.app_risk_level_low
import org.openforis.collectone.app.resources.app_risk_level_more_info
import org.openforis.collectone.app.resources.app_risk_level_unknown
import org.openforis.collectone.core.forms.ui.AppAccentColors
import org.openforis.collectone.core.forms.ui.controls.Surface

internal val RiskHighColor = AppAccentColors.CrimsonRed

internal val RiskMoreInfoColor = AppAccentColors.WarningAmber

internal val RiskLowColor = AppAccentColors.ForestGreen

/** Localized label for a [WhispRiskLevel]. */
@Composable
fun WhispRiskLevel.displayLabel(): String =
  when (this) {
    WhispRiskLevel.HIGH -> stringResource(Res.string.app_risk_level_high)
    WhispRiskLevel.MORE_INFO_NEEDED -> stringResource(Res.string.app_risk_level_more_info)
    WhispRiskLevel.LOW -> stringResource(Res.string.app_risk_level_low)
    WhispRiskLevel.UNKNOWN -> stringResource(Res.string.app_risk_level_unknown)
  }

/** Semantic fill color for a [WhispRiskLevel] badge. */
@Composable
fun WhispRiskLevel.badgeColor(): Color =
  when (this) {
    WhispRiskLevel.HIGH -> RiskHighColor
    WhispRiskLevel.MORE_INFO_NEEDED -> RiskMoreInfoColor
    WhispRiskLevel.LOW -> RiskLowColor
    WhispRiskLevel.UNKNOWN -> MaterialTheme.colorScheme.surfaceContainerHighest
  }

/** Readable text color on top of [WhispRiskLevel.badgeColor]. */
@Composable
fun WhispRiskLevel.badgeContentColor(): Color =
  when (this) {
    WhispRiskLevel.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
    else -> Color.White
  }

/**
 * Compact color-coded badge showing a Whisp risk level (reused in the Risk analysis tab and the web
 * dashboard's rolled-up data table column).
 */
@Composable
fun WhispRiskBadge(
  level: WhispRiskLevel,
  label: String = level.displayLabel(),
  compact: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val textStyle =
    if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium
  Surface(
    modifier = modifier,
    shape = if (compact) MaterialTheme.shapes.extraSmall else MaterialTheme.shapes.small,
    color = level.badgeColor(),
    contentColor = level.badgeContentColor(),
  ) {
    Text(
      text = label,
      style = textStyle.copy(fontWeight = FontWeight.SemiBold),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier =
        Modifier.padding(
          horizontal = if (compact) 6.dp else 10.dp,
          vertical = if (compact) 2.dp else 4.dp,
        ),
    )
  }
}
