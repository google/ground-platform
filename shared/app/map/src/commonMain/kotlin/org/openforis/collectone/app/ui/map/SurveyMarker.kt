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
package org.openforis.collectone.app.ui.map

import androidx.compose.ui.graphics.Color
import org.openforis.collectone.app.ui.text.UiText
import org.openforis.collectone.ui.MapDrawingKind

/** Compose-drawn map annotations; see `SurveyMapMarkers.kt` for their UI. */
sealed interface SurveyMarker {
  /**
   * Name pill at the middle of a line or polygon, filled with its layer's [color], with a [status]
   * badge after the label. Layer pin icons are only for points.
   */
  data class GeometryPill(
    val label: String,
    val color: Color,
    val selected: Boolean,
    val pending: Boolean,
    val status: StatusBadge? = null,
  ) : SurveyMarker

  /** Name chip just below a point's pin, filled with its layer's [color], with a [status] badge. */
  data class PinLabel(
    val label: String,
    val color: Color,
    val selected: Boolean,
    val pending: Boolean,
    val status: StatusBadge? = null,
  ) : SurveyMarker

  /** A feature's workflow status (`marker-symbol`) on a disc of its status (`marker-color`). */
  data class StatusBadge(val symbol: String, val color: Color)

  /** A zoomed-out group of features, with a chip per marker symbol. */
  data class ClusterBalloon(
    val header: UiText,
    val chips: List<ClusterChip>,
    val selected: Boolean,
  ) : SurveyMarker

  /** [symbol] is empty for features without a marker symbol. */
  data class ClusterChip(val symbol: String, val color: Color, val count: Int)

  /** Label under the user's location; [bearing] (e.g. `"319° NW"`) is set while navigating. */
  data class UserChip(val mode: UserChipMode, val bearing: String = "") : SurveyMarker

  /** What the [UserChip] says about the user's location. */
  enum class UserChipMode {
    NAVIGATING,
    CENTERED,
    GPS,
  }

  /**
   * Distance and bearing ([text], e.g. `"495 m • 319° NW"`) halfway along the navigation line,
   * marked as arrived when [hasArrived].
   */
  data class NavigationPill(val text: UiText, val hasArrived: Boolean = false) : SurveyMarker

  /**
   * Directional heading arrow rendered at the user's current location during straight-line
   * navigation, rotated by [bearingDegrees] clockwise from north.
   */
  data class NavigationHeadingArrow(val bearingDegrees: Double) : SurveyMarker

  /** High-contrast destination pin rendered on the target feature during navigation mode. */
  data class NavigationDestinationPin(val title: String, val hasArrived: Boolean = false) :
    SurveyMarker

  /**
   * A place picked from search (a generic label is shown for a blank [name]); tapping dismisses it.
   */
  data class Place(val name: UiText) : SurveyMarker

  /**
   * The question title over a geometry answer of the form open in the web dashboard panel; tapping
   * it jumps to the question.
   */
  data class FormQuestion(val title: String, val kind: MapDrawingKind) : SurveyMarker
}
