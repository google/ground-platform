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
package org.openforis.collectone.core.forms.ui.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.ui.FormRunnerViewModel
import org.openforis.collectone.core.forms.ui.RepeatEntryDeleteButton
import org.openforis.collectone.core.forms.ui.RepeatStepContext
import org.openforis.collectone.core.forms.ui.SurfaceAlphas
import org.openforis.collectone.core.forms.ui.breadcrumbsWithinEntry
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.core.forms.ui.repeatEntrySummary
import org.openforis.collectone.core.forms.ui.resources.Res
import org.openforis.collectone.core.forms.ui.resources.forms_all_entries
import org.openforis.collectone.core.forms.ui.resources.forms_repeat_entry_position
import org.openforis.collectone.core.forms.ui.resources.forms_repeat_next_entry
import org.openforis.collectone.core.forms.ui.resources.forms_repeat_previous_entry

/** Test tag of the [RepeatEntryBar]. */
const val REPEAT_ENTRY_BAR_TAG = "repeat-entry-bar"

/**
 * Header of a step inside a repeat entry: a top row with the groups above the entry, the entry's
 * full-width title, and Delete; and a bottom row with previous/next entry arrows (when more than
 * one entry exists), its position ("Entry #2 of 3", plus any group within the entry), and **All
 * entries** back to the repeat's list. Delete asks for confirmation when the entry holds answers
 * and then returns to the list, since the entry's screens are gone. Repeats whose entry count is
 * fixed by the form have no list or Delete, but still keep previous/next entry navigation.
 *
 * The header is a square-cornered band as wide as the screen: the runner keeps it right under the
 * form's banner, outside the scrolling step, so the collector always sees which entry they are in.
 */
@Composable
internal fun RepeatEntryBar(
  breadcrumbs: List<String>,
  repeatContext: RepeatStepContext,
  controller: FormRunnerViewModel,
) {
  val colors = MaterialTheme.colorScheme
  val entryCrumb = breadcrumbs.lastIndexOf(repeatContext.instanceLabel)
  val above = if (entryCrumb >= 0) breadcrumbs.take(entryCrumb) else emptyList()
  val within = breadcrumbsWithinEntry(breadcrumbs, repeatContext)
  val hasList = repeatContext.canAddInstance || repeatContext.canRemoveInstance
  val prevPath = controller.previousRepeatInstancePath(repeatContext)
  val nextPath = controller.nextRepeatInstancePath(repeatContext)
  val showEntryStepper = repeatContext.totalInstances > 1 || prevPath != null || nextPath != null
  Surface(
    modifier = Modifier.fillMaxWidth().testTag(REPEAT_ENTRY_BAR_TAG),
    color = colors.secondaryContainer,
    contentColor = colors.onSecondaryContainer,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          if (above.isNotEmpty()) {
            Text(
              text = above.joinToString(" › "),
              style = MaterialTheme.typography.labelSmall,
              color =
                colors.onSecondaryContainer.copy(alpha = SurfaceAlphas.ON_CONTAINER_SECONDARY),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Text(
            text = repeatContext.instanceLabel,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = colors.onSecondaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (repeatContext.canRemoveInstance) {
          RepeatEntryDeleteButton(
            entryTitle = repeatContext.instanceLabel,
            // Without a summary, err on the side of asking.
            answeredCount = controller.repeatEntrySummary(repeatContext)?.answeredCount ?: 1,
            onDelete = {
              controller.removeRepeatInstance(
                repeatContext.repeatGroupPath,
                repeatContext.repeatIndex,
              )
              controller.openRepeatHub(repeatContext.repeatGroupPath)
            },
            buttonSize = 36.dp,
            iconSize = 18.dp,
          )
        }
      }
      RepeatEntryStepperRow(
        repeatContext = repeatContext,
        within = within,
        prevPath = prevPath,
        nextPath = nextPath,
        showEntryStepper = showEntryStepper,
        hasList = hasList,
        controller = controller,
      )
    }
  }
}

@Composable
private fun RepeatEntryStepperRow(
  repeatContext: RepeatStepContext,
  within: List<String>,
  prevPath: String?,
  nextPath: String?,
  showEntryStepper: Boolean,
  hasList: Boolean,
  controller: FormRunnerViewModel,
) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier = Modifier.weight(1f),
      horizontalArrangement = Arrangement.spacedBy(2.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (showEntryStepper) {
        IconButton(
          onClick = {
            prevPath?.let { controller.openSiblingRepeatInstance(repeatContext.instancePath, it) }
          },
          enabled = prevPath != null,
          modifier = Modifier.size(28.dp),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = stringResource(Res.string.forms_repeat_previous_entry),
            modifier = Modifier.size(18.dp),
          )
        }
      }
      Text(
        text =
          (listOf(
              stringResource(
                Res.string.forms_repeat_entry_position,
                repeatContext.repeatIndex,
                repeatContext.totalInstances,
              )
            ) + within)
            .joinToString(" • "),
        style = MaterialTheme.typography.labelSmall,
        color = colors.onSecondaryContainer.copy(alpha = SurfaceAlphas.STRONG),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (showEntryStepper) {
        IconButton(
          onClick = {
            nextPath?.let { controller.openSiblingRepeatInstance(repeatContext.instancePath, it) }
          },
          enabled = nextPath != null,
          modifier = Modifier.size(28.dp),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = stringResource(Res.string.forms_repeat_next_entry),
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
    if (hasList) {
      RepeatAllEntriesButton(onClick = { controller.openRepeatHub(repeatContext.repeatGroupPath) })
    }
  }
}

@Composable
private fun RepeatAllEntriesButton(onClick: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  TextButton(
    onClick = onClick,
    colors = ButtonDefaults.textButtonColors(contentColor = colors.onSecondaryContainer),
    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
  ) {
    Icon(
      imageVector = Icons.AutoMirrored.Filled.List,
      contentDescription = null,
      modifier = Modifier.size(16.dp),
    )
    Spacer(modifier = Modifier.width(4.dp))
    Text(
      text = stringResource(Res.string.forms_all_entries),
      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      softWrap = false,
    )
  }
}
