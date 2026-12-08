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
package org.openforis.collectone.web.ui.surveyeditor.area

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.PlaceSource
import org.openforis.collectone.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.app.domain.model.editor.formatFixed
import org.openforis.collectone.app.domain.model.parsePlaceCoordinates
import org.openforis.collectone.app.ui.text.coordinatesText
import org.openforis.collectone.core.forms.ui.BadgeTone
import org.openforis.collectone.core.forms.ui.SurfaceAlphas
import org.openforis.collectone.core.forms.ui.TonalBadge
import org.openforis.collectone.core.forms.ui.appMonospaceFontFamily
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.clickable
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_area_custom_coordinates
import org.openforis.collectone.web.resources.surveyeditor_area_direct_coordinates_input
import org.openforis.collectone.web.resources.surveyeditor_area_locations_found
import org.openforis.collectone.web.resources.surveyeditor_area_no_places_matching
import org.openforis.collectone.web.resources.surveyeditor_area_search_label
import org.openforis.collectone.web.resources.surveyeditor_area_search_placeholder
import org.openforis.collectone.web.resources.surveyeditor_area_searching_places
import org.openforis.collectone.web.resources.surveyeditor_area_selected
import org.openforis.collectone.web.resources.surveyeditor_area_source_online
import org.openforis.collectone.web.resources.surveyeditor_clear_search
import org.openforis.collectone.web.resources.surveyeditor_select
import org.openforis.collectone.web.ui.text.resolve

/** Remote places search (or raw coordinates) plus the local gazetteer, as before. */
@Composable
internal fun SearchTab(
  surveyId: String,
  surveyLocationLabel: String,
  surveyCenter: LatLng,
  currentAreaName: String?,
  localPlaces: List<SurveyPlaceItem>,
  searchPlaces: PlaceSearch,
  onSelect: (SurveyPlaceItem) -> Unit,
) {
  var searchQuery by remember { mutableStateOf("") }
  var isSearching by remember { mutableStateOf(false) }
  var remotePlaces by remember { mutableStateOf<List<SurveyPlaceItem>>(emptyList()) }

  // Query live Mapbox Places API when user types a query (with debounce)
  LaunchedEffect(searchQuery, surveyId) {
    val q = searchQuery.trim()
    if (q.isBlank()) {
      remotePlaces = emptyList()
      isSearching = false
      return@LaunchedEffect
    }
    isSearching = true
    delay(250) // Debounce rapid keystrokes
    searchPlaces.search(surveyId, q, surveyLocationLabel, surveyCenter) { results ->
      remotePlaces = results
      isSearching = false
    }
  }

  val customCoordinatesCategory = stringResource(Res.string.surveyeditor_area_custom_coordinates)
  val customCoordinatesSubtitle =
    stringResource(Res.string.surveyeditor_area_direct_coordinates_input)
  val matchingPlaces =
    remember(
      searchQuery,
      remotePlaces,
      localPlaces,
      customCoordinatesCategory,
      customCoordinatesSubtitle,
    ) {
      combineMatchingPlaces(
        query = searchQuery.trim(),
        remotePlaces = remotePlaces,
        localPlaces = localPlaces,
        customCoordinatesCategory = customCoordinatesCategory,
        customCoordinatesSubtitle = customCoordinatesSubtitle,
      )
    }

  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    PlaceSearchField(
      searchQuery = searchQuery,
      isSearching = isSearching,
      onQueryChange = { searchQuery = it },
      onClear = { searchQuery = "" },
    )
    if (searchQuery.isNotBlank()) {
      Text(
        text =
          pluralStringResource(
            Res.plurals.surveyeditor_area_locations_found,
            matchingPlaces.size,
            matchingPlaces.size,
          ),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    PlaceSearchResultsSurface(
      matchingPlaces = matchingPlaces,
      isSearching = isSearching,
      searchQuery = searchQuery,
      currentAreaName = currentAreaName,
      onSelect = onSelect,
      modifier = Modifier.weight(1f).fillMaxWidth(),
    )
  }
}

private fun combineMatchingPlaces(
  query: String,
  remotePlaces: List<SurveyPlaceItem>,
  localPlaces: List<SurveyPlaceItem>,
  customCoordinatesCategory: String,
  customCoordinatesSubtitle: String,
): List<SurveyPlaceItem> {
  if (query.isEmpty()) return emptyList()
  val combined = LinkedHashMap<String, SurveyPlaceItem>()
  parsePlaceCoordinates(query)?.let { directCoords ->
    val (lat, lng) = directCoords
    val customPlace =
      SurveyPlaceItem(
        id = "custom-coords",
        name = "GPS: ${formatFixed(lat, 4)}°, ${formatFixed(lng, 4)}°",
        categoryLabel = customCoordinatesCategory,
        regionSubtitle = customCoordinatesSubtitle,
        normalizedX = 0.5f,
        normalizedY = 0.5f,
        position = directCoords,
        source = null,
      )
    combined[customPlace.id] = customPlace
  }
  for (apiPlace in remotePlaces) {
    combined[apiPlace.id] = apiPlace
  }
  // Remote results come first; the local gazetteer fills in only when there are none (it is
  // empty where a live geocoder is configured).
  if (remotePlaces.isEmpty()) {
    for (localPlace in localPlaces) {
      if (
        localPlace.matches(query) &&
          combined.values.none { it.name.equals(localPlace.name, ignoreCase = true) }
      ) {
        combined[localPlace.id] = localPlace
      }
    }
  }
  return combined.values.toList()
}

@Composable
private fun PlaceSearchField(
  searchQuery: String,
  isSearching: Boolean,
  onQueryChange: (String) -> Unit,
  onClear: () -> Unit,
) {
  OutlinedTextField(
    value = searchQuery,
    onValueChange = onQueryChange,
    label = { Text(stringResource(Res.string.surveyeditor_area_search_label)) },
    placeholder = { Text(stringResource(Res.string.surveyeditor_area_search_placeholder)) },
    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
    trailingIcon = {
      if (isSearching) {
        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
      } else if (searchQuery.isNotEmpty()) {
        IconButton(onClick = onClear) {
          Icon(
            Icons.Outlined.Close,
            contentDescription = stringResource(Res.string.surveyeditor_clear_search),
          )
        }
      }
    },
    singleLine = true,
    colors =
      OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
      ),
    modifier = Modifier.fillMaxWidth(),
  )
}

@Composable
private fun PlaceSearchResultsSurface(
  matchingPlaces: List<SurveyPlaceItem>,
  isSearching: Boolean,
  searchQuery: String,
  currentAreaName: String?,
  onSelect: (SurveyPlaceItem) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = modifier,
  ) {
    if (matchingPlaces.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(
          when {
            isSearching -> stringResource(Res.string.surveyeditor_area_searching_places)
            searchQuery.isBlank() -> stringResource(Res.string.surveyeditor_area_search_placeholder)
            else ->
              stringResource(Res.string.surveyeditor_area_no_places_matching, searchQuery.trim())
          },
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    } else {
      LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(matchingPlaces, key = { it.id }) { place ->
          val isSelected =
            currentAreaName != null && place.name.equals(currentAreaName, ignoreCase = true)
          PlaceSearchResultRow(
            place = place,
            isSelected = isSelected,
            onSelect = { onSelect(place) },
          )
          HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = SurfaceAlphas.SOFT)
          )
        }
      }
    }
  }
}

@Composable
private fun PlaceSearchResultRow(
  place: SurveyPlaceItem,
  isSelected: Boolean,
  onSelect: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clickable(enabled = !isSelected, onClick = onSelect)
        .padding(horizontal = 14.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Icon(
      Icons.Outlined.LocationOn,
      contentDescription = null,
      tint =
        if (isSelected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(24.dp),
    )
    Column(modifier = Modifier.weight(1f)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = place.name,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
        )
        place.source?.let { source ->
          Text(
            text = "• ${stringResource(source.labelRes)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
      Text(
        text = "${place.categoryLabel} • ${place.regionSubtitle}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = coordinatesText(place.position).resolve(),
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = appMonospaceFontFamily()),
        color =
          MaterialTheme.colorScheme.onSurfaceVariant.copy(
            alpha = SurfaceAlphas.ON_CONTAINER_SECONDARY
          ),
      )
    }
    if (isSelected) {
      TonalBadge(
        text = stringResource(Res.string.surveyeditor_area_selected),
        tone = BadgeTone.PRIMARY,
      )
    } else {
      OutlinedButton(onClick = onSelect) { Text(stringResource(Res.string.surveyeditor_select)) }
    }
  }
}

// ---------------------------------------------------------------------------------------------
// Draw
// ---------------------------------------------------------------------------------------------

/** The name of a place's source shown next to it in the boundary search results. */
private val PlaceSource.labelRes: StringResource
  get() =
    when (this) {
      PlaceSource.PLACES_API -> Res.string.surveyeditor_area_source_online
    }
