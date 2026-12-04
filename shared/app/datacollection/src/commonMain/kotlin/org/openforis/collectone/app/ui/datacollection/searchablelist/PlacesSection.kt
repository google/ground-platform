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
package org.openforis.collectone.app.ui.datacollection.searchablelist

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_fly_to_place
import org.openforis.collectone.app.resources.app_places_heading
import org.openforis.collectone.app.resources.app_stop_navigation
import org.openforis.collectone.app.ui.common.horizontalScrollWithMouseDrag
import org.openforis.collectone.app.ui.datacollection.NavigateButton
import org.openforis.collectone.app.ui.datacollection.PlaceListItem
import org.openforis.collectone.app.ui.datacollection.SearchableListActions
import org.openforis.collectone.app.ui.text.categoryText
import org.openforis.collectone.app.ui.text.coordinatesText
import org.openforis.collectone.app.ui.text.nameText
import org.openforis.collectone.app.ui.text.regionText
import org.openforis.collectone.app.ui.text.wayfindingBadge
import org.openforis.collectone.core.forms.ui.BadgeTone
import org.openforis.collectone.core.forms.ui.TonalBadge
import org.openforis.collectone.core.forms.ui.controls.FilledTonalIconButton
import org.openforis.collectone.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.core.forms.ui.controls.Surface

/** The `PLACES` section: one card per matching place. */
@Composable
internal fun PlacesSection(
  places: List<PlaceListItem>,
  actions: SearchableListActions,
  isSidePanel: Boolean,
) {
  ListSectionHeading(
    icon = Icons.Outlined.Explore,
    text = stringResource(Res.string.app_places_heading),
  )
  Column(verticalArrangement = Arrangement.spacedBy(if (isSidePanel) 6.dp else 8.dp)) {
    places.forEach { item ->
      PlaceCard(
        item = item,
        onSelect = { actions.selectPlace(item.place.id) },
        onToggleNavigation = { actions.toggleNavigationToPlace(item.place.id) },
        isSidePanel = isSidePanel,
      )
    }
  }
}

/**
 * Card of a place in the list; clicking it flies the map to the place ([onSelect]).
 * - On mobile: its name, its category and region, and its coordinates on three lines, then one
 *   `Navigate` button with the distance and heading to the place ([NavigateAction],
 *   [onToggleNavigation]).
 * - In the web side panel ([isSidePanel]): its name, category and region, a button that also flies
 *   the map to it, and its category and coordinates badges.
 */
@Composable
private fun PlaceCard(
  item: PlaceListItem,
  onSelect: () -> Unit,
  onToggleNavigation: () -> Unit,
  isSidePanel: Boolean,
) {
  val place = item.place
  val isSelectedPlace = item.isSelected
  OutlinedCard(
    onClick = onSelect,
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.small,
    border =
      if (isSelectedPlace) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
      } else {
        CardDefaults.outlinedCardBorder()
      },
    colors =
      CardDefaults.outlinedCardColors(
        containerColor =
          if (isSelectedPlace) {
            MaterialTheme.colorScheme.secondaryContainer
          } else {
            MaterialTheme.colorScheme.surface
          },
        contentColor =
          if (isSelectedPlace) {
            MaterialTheme.colorScheme.onSecondaryContainer
          } else {
            MaterialTheme.colorScheme.onSurface
          },
      ),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = if (isSidePanel) 8.dp else 10.dp),
      verticalArrangement = Arrangement.spacedBy(if (isSidePanel) 4.dp else 6.dp),
    ) {
      PlaceTitleRow(
        item = item,
        onFlyTo = onSelect,
        onToggleNavigation = onToggleNavigation,
        isSidePanel = isSidePanel,
      )
      if (isSidePanel) {
        PlaceBadgesRow(place = place)
      }
    }
  }
}

/**
 * A place card's icon, name, and category and region. On mobile its coordinates follow on a third
 * line; in the web side panel ([isSidePanel]) a button flies the map to it ([onFlyTo]).
 */
@Composable
private fun PlaceTitleRow(
  item: PlaceListItem,
  onFlyTo: () -> Unit,
  onToggleNavigation: () -> Unit,
  isSidePanel: Boolean,
) {
  val place = item.place
  val isSelectedPlace = item.isSelected
  val supportingColor =
    if (isSelectedPlace) {
      MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
    } else {
      MaterialTheme.colorScheme.onSurfaceVariant
    }
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier = Modifier.weight(1f),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      // On mobile the icon sits on the name's line, above the lines that follow it.
      verticalAlignment = if (isSidePanel) Alignment.CenterVertically else Alignment.Top,
    ) {
      Surface(
        modifier = Modifier.size(24.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Outlined.Explore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.size(14.dp),
          )
        }
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = place.nameText().resolve(),
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color =
            if (isSelectedPlace) {
              MaterialTheme.colorScheme.onSecondaryContainer
            } else {
              MaterialTheme.colorScheme.onSurface
            },
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${place.categoryText().resolve()} • ${place.regionText().resolve()}",
          style = MaterialTheme.typography.labelSmall,
          color = supportingColor,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!isSidePanel) {
          val distanceAndHeading = wayfindingBadge(item.wayfinding)
          if (distanceAndHeading.isNotEmpty()) {
            Text(
              text = distanceAndHeading,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }

      PlaceTrailingAction(
        isSidePanel = isSidePanel,
        isNavigating = item.isNavigating,
        onFlyTo = onFlyTo,
        onToggleNavigation = onToggleNavigation,
      )
  }
}

@Composable
private fun PlaceTrailingAction(
  isSidePanel: Boolean,
  isNavigating: Boolean,
  onFlyTo: () -> Unit,
  onToggleNavigation: () -> Unit,
) {
  if (isSidePanel) {
    FilledTonalIconButton(onClick = onFlyTo, modifier = Modifier.size(30.dp)) {
      Icon(
        imageVector = Icons.Outlined.Explore,
        contentDescription = stringResource(Res.string.app_fly_to_place),
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(16.dp),
      )
    }
  } else {
    NavigateButton(
      isNavigating = isNavigating,
      stopLabel = stringResource(Res.string.app_stop_navigation),
      onToggle = onToggleNavigation,
    )
  }
}

/** A place card's category and coordinates badges in the web side panel. */
@Composable
private fun PlaceBadgesRow(place: SurveyPlaceItem) {
  Row(
    modifier = Modifier.fillMaxWidth().horizontalScrollWithMouseDrag(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    TonalBadge(text = place.categoryText().resolve(), tone = BadgeTone.SECONDARY)
    TonalBadge(
      text = coordinatesText(place.position).resolve(),
      tone = BadgeTone.SECONDARY,
      monospace = true,
    )
  }
}
