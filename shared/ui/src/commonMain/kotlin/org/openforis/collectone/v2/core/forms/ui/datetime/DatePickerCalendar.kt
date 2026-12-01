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
package org.openforis.collectone.v2.core.forms.ui.datetime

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openforis.collectone.v2.core.forms.ui.MAX_PICKER_YEAR
import org.openforis.collectone.v2.core.forms.ui.MIN_PICKER_YEAR
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.core.forms.ui.formatFullDateDescription
import org.openforis.collectone.v2.core.forms.ui.formatMonthYear

@Composable
internal fun DatePickerMonthBar(
  displayedYear: Int,
  displayedMonth: Int,
  showYearPicker: Boolean,
  isCompact: Boolean,
  height: Dp,
  onToggleYearPicker: () -> Unit,
  onShiftMonth: (Int) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier = Modifier.fillMaxWidth().height(height),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier =
        Modifier.clip(MaterialTheme.shapes.small)
          .clickable(onClick = onToggleYearPicker)
          .padding(horizontal = 6.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = formatMonthYear(displayedYear, displayedMonth),
        style =
          if (isCompact) MaterialTheme.typography.labelLarge
          else MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = colors.onSurface,
      )
      Icon(
        imageVector =
          if (showYearPicker) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
        tint = colors.onSurfaceVariant,
      )
    }
    if (!showYearPicker) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        IconButton(
          onClick = { onShiftMonth(-1) },
          modifier = Modifier.size(if (isCompact) 30.dp else 36.dp),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = "Previous month",
            modifier = Modifier.size(20.dp),
            tint = colors.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = { onShiftMonth(1) },
          modifier = Modifier.size(if (isCompact) 30.dp else 36.dp),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Next month",
            modifier = Modifier.size(20.dp),
            tint = colors.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
internal fun CalendarDayCell(
  year: Int,
  month: Int,
  day: Int,
  isSelected: Boolean,
  isToday: Boolean,
  isCompact: Boolean,
  rowHeight: Dp,
  onClick: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val pillSize = (rowHeight - 2.dp).coerceIn(22.dp, if (isCompact) 28.dp else 36.dp)
  val description = formatFullDateDescription(year, month, day)
  val borderMod =
    if (isToday && !isSelected) {
      Modifier.border(BorderStroke(1.dp, colors.primary), CircleShape)
    } else {
      Modifier
    }
  Box(
    modifier =
      Modifier.size(pillSize)
        .clip(CircleShape)
        .background(if (isSelected) colors.primary else Color.Transparent)
        .then(borderMod)
        .clickable(onClick = onClick)
        .semantics(mergeDescendants = true) {
          text = AnnotatedString(description)
          role = Role.Button
          selected = isSelected
        },
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = day.toString(),
      modifier = Modifier.clearAndSetSemantics {},
      style =
        if (isCompact) MaterialTheme.typography.labelMedium
        else MaterialTheme.typography.bodyMedium,
      fontWeight = if (isSelected || isToday) FontWeight.SemiBold else FontWeight.Normal,
      color =
        when {
          isSelected -> colors.onPrimary
          isToday -> colors.primary
          else -> colors.onSurface
        },
      textAlign = TextAlign.Center,
      maxLines = 1,
    )
  }
}

@Composable
internal fun DatePickerYearGrid(
  displayedYear: Int,
  isCompact: Boolean,
  modifier: Modifier = Modifier,
  onYearSelected: (Int) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val density = LocalDensity.current
  val rowHeight = if (isCompact) 32.dp else 38.dp
  val scrollState = rememberScrollState()
  val years = remember { (MIN_PICKER_YEAR..MAX_PICKER_YEAR).chunked(3) }

  LaunchedEffect(displayedYear) {
    val rowIndex = ((displayedYear - MIN_PICKER_YEAR) / 3).coerceAtLeast(0)
    val rowPx = with(density) { rowHeight.toPx() }
    val targetPx = ((rowIndex - 2).coerceAtLeast(0) * rowPx).toInt()
    scrollState.scrollTo(targetPx)
  }

  Column(modifier = modifier.verticalScroll(scrollState)) {
    years.forEach { rowYears ->
      Row(
        modifier = Modifier.fillMaxWidth().height(rowHeight),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        rowYears.forEach { year ->
          val isSelected = year == displayedYear
          Box(
            modifier = Modifier.weight(1f).height(rowHeight).padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center,
          ) {
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .height(rowHeight - 4.dp)
                  .clip(CircleShape)
                  .background(if (isSelected) colors.primary else Color.Transparent)
                  .clickable { onYearSelected(year) },
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = year.toString(),
                style =
                  if (isCompact) MaterialTheme.typography.labelMedium
                  else MaterialTheme.typography.bodyMedium,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isSelected) colors.onPrimary else colors.onSurface,
              )
            }
          }
        }
      }
    }
  }
}
