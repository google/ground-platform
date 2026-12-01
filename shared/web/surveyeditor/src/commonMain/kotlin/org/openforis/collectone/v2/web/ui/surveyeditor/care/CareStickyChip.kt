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
package org.openforis.collectone.v2.web.ui.surveyeditor.care

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.ui.AppStaticColors
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.wizard_care_sticky_chip
import org.openforis.collectone.v2.web.resources.wizard_care_sticky_chip_a11y

/**
 * Compact, always-visible status of the CARE card while its summary row is scrolled away. Clicking
 * it expands the card and scrolls back to it.
 */
@Composable
fun CareStickyChip(
  conformity: CareConformity,
  position: CareCardPosition,
  scrollState: ScrollState,
  onShowCard: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val criteria = conformity.criteria
  val metCount = conformity.metCount
  val allMet = metCount == criteria.size
  val scope = rememberCoroutineScope()
  val topMarginPx = with(LocalDensity.current) { STICKY_SCROLL_MARGIN.toPx() }
  val description = stringResource(Res.string.wizard_care_sticky_chip_a11y, metCount, criteria.size)

  AnimatedVisibility(
    visible = position.isSummaryScrolledAway,
    enter = fadeIn() + slideInVertically { -it },
    exit = fadeOut() + slideOutVertically { -it },
    modifier = modifier,
  ) {
    Surface(
      onClick = {
        onShowCard()
        val offset = position.cardTop - position.viewportTop - topMarginPx
        if (!offset.isNaN()) {
          scope.launch { scrollState.animateScrollTo(scrollState.value + offset.roundToInt()) }
        }
      },
      shape = CircleShape,
      color = MaterialTheme.colorScheme.secondaryContainer,
      contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
      shadowElevation = 4.dp,
      modifier = Modifier.semantics { contentDescription = description },
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(
          text = stringResource(Res.string.wizard_care_sticky_chip, metCount, criteria.size),
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
        )
        Icon(
          if (allMet) Icons.Filled.CheckCircle else Icons.Outlined.Warning,
          contentDescription = null,
          tint = if (allMet) MaterialTheme.colorScheme.primary else AppStaticColors.Yellow,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

/** Space left above the CARE card when the sticky chip scrolls back to it. */
private val STICKY_SCROLL_MARGIN = 16.dp
