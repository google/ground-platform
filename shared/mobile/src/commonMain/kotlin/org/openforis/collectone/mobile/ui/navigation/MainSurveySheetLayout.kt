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
package org.openforis.collectone.mobile.ui.navigation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openforis.collectone.app.ui.navigation.EntityDetailsPane

// How the Main Survey's persistent bottom sheet sits over the map (collapsed, half-docked, or
// covering it), and where its Back button goes.
// Kept out of `SurveyMapView` so the rules can be tested without composing the map.

/** Where the bottom sheet's Back button goes while a record is selected. */
internal enum class SelectedRecordBack {
  /** From a submission of the selected map feature, back to the feature. */
  CLOSE_SUBMISSION,
  /** From the selected feature's submissions, back to its properties. */
  SHOW_PROPERTIES,
  /** Back to the searchable list, clearing the selection. */
  RETURN_TO_LIST,
}

/**
 * Where Back goes in the sheet, one level at a time: a submission opened from a map feature returns
 * to that feature, the feature's submissions return to its properties, and anything else (the
 * feature's properties, or a standalone submission, which has no feature to return to) returns to
 * the list.
 */
internal fun selectedRecordBack(
  hasSelectedEntity: Boolean,
  hasSelectedSubmission: Boolean,
  entityDetailsPane: EntityDetailsPane,
): SelectedRecordBack =
  when {
    hasSelectedSubmission && hasSelectedEntity -> SelectedRecordBack.CLOSE_SUBMISSION
    entityDetailsPane == EntityDetailsPane.SUBMISSIONS && hasSelectedEntity ->
      SelectedRecordBack.SHOW_PROPERTIES
    else -> SelectedRecordBack.RETURN_TO_LIST
  }

/**
 * Where the sheet (the list, or the selected record's details) rests below the fully expanded
 * state.
 */
internal enum class ListSheetDetent {
  /** Peeking at the bottom of the map with the survey's title, or the selected record's. */
  COLLAPSED,
  /** Half-docked: the top of the sheet shows while the map above stays visible and usable. */
  HALF,
}

/**
 * How high the sheet peeks over a map [maxHeight] tall. Half-docked ([ListSheetDetent.HALF]) it
 * peeks at about half the screen (never less than [MIN_HALF_DOCKED_PEEK]): enough to show a
 * record's details or the top of the list while the map above frames the feature or shows the
 * layers being toggled. Collapsed, it shows the heading of the list or of the selected record. The
 * area selection mode hides it.
 */
internal fun mainSurveySheetPeekHeight(
  maxHeight: Dp,
  isSelectingArea: Boolean,
  listDetent: ListSheetDetent = ListSheetDetent.COLLAPSED,
): Dp =
  when {
    isSelectingArea -> 0.dp
    listDetent == ListSheetDetent.HALF ->
      (maxHeight * HALF_DOCKED_PEEK_FRACTION).coerceAtLeast(MIN_HALF_DOCKED_PEEK)
    else -> LIST_PEEK
  }

/**
 * Where the list sheet rests after its top edge moved up to [topPx] (pixels below the top of the
 * screen): dragged up more than [switchDistancePx] above where it peeks collapsed
 * ([collapsedTopPx]), a collapsed sheet becomes half-docked, so that it stops there before covering
 * the map.
 */
internal fun listSheetDetentAfterMovingUp(
  detent: ListSheetDetent,
  topPx: Float,
  collapsedTopPx: Float,
  switchDistancePx: Float,
): ListSheetDetent = if (topPx < collapsedTopPx - switchDistancePx) ListSheetDetent.HALF else detent

/**
 * Where a half-docked list sheet rests when it is let go below its half-docked position, with its
 * top edge [topPx] below the top of the screen: collapsed when it was last moving down (dragged or
 * flung towards the bottom), otherwise whichever of its half-docked ([halfTopPx]) and collapsed
 * ([collapsedTopPx]) positions is nearer.
 */
internal fun listSheetDetentOnRelease(
  wasMovingDown: Boolean,
  topPx: Float,
  collapsedTopPx: Float,
  halfTopPx: Float,
): ListSheetDetent =
  if (wasMovingDown || topPx > (collapsedTopPx + halfTopPx) / 2) {
    ListSheetDetent.COLLAPSED
  } else {
    ListSheetDetent.HALF
  }

/**
 * Tracks where the list sheet rests ([detent]) from how its top edge moves, so the sheet has three
 * positions (collapsed, half-docked, and covering the screen) on top of the two the Material bottom
 * sheet has: the lower one is the sheet's peek height, which follows [detent].
 *
 * The host reports each move of the sheet's top edge to [onSheetMoved] and each time the sheet is
 * let go below its peek height to [onReleasedBelowPeek], and keeps [isEnabled] (the sheet shows and
 * can be dragged) and the positions up to date.
 */
@Stable
internal class ListSheetDocking(initialDetent: ListSheetDetent = ListSheetDetent.COLLAPSED) {
  /** Where the list sheet rests below the fully expanded state. */
  var detent by mutableStateOf(initialDetent)

  /** Whether the sheet shows and can be dragged. */
  var isEnabled = false

  /** The sheet's top edge while collapsed and while half-docked, in pixels from the top. */
  var collapsedTopPx = 0f
  var halfTopPx = 0f

  /** How far the sheet moves before it counts as a change of position or of direction. */
  var switchDistancePx = 0f

  private var topPx: Float? = null
  private var isMovingDown = false
  private var turningPointPx = 0f

  /**
   * The sheet's top edge is now [top] pixels below the top of the screen (`null`: not laid out).
   */
  fun onSheetMoved(top: Float?) {
    val previous = topPx
    topPx = top
    if (top != null && previous == null) turningPointPx = top
    if (top == null || previous == null || top == previous) return
    // The direction turns once the sheet has moved back a little, so a finger's jitter as it lifts
    // doesn't count.
    val slop = switchDistancePx * DIRECTION_SLOP_FRACTION
    if (isMovingDown) {
      turningPointPx = maxOf(turningPointPx, top)
      if (top < turningPointPx - slop) {
        isMovingDown = false
        turningPointPx = top
      }
    } else {
      turningPointPx = minOf(turningPointPx, top)
      if (top > turningPointPx + slop) {
        isMovingDown = true
        turningPointPx = top
      }
    }
    if (isEnabled && top < previous) {
      detent = listSheetDetentAfterMovingUp(detent, top, collapsedTopPx, switchDistancePx)
    }
  }

  /** The sheet was let go below its peek height, which it can't stay under. */
  fun onReleasedBelowPeek() {
    val top = topPx ?: return
    if (isEnabled && detent == ListSheetDetent.HALF) {
      detent = listSheetDetentOnRelease(isMovingDown, top, collapsedTopPx, halfTopPx)
    }
  }

  /**
   * Collapses a half-docked sheet when the user drags or flings downward past [switchDistancePx]
   * while the Material sheet is already at its lowest anchor (`skipHiddenState = true`).
   */
  fun onDraggedDownAtHalf(downwardPx: Float): Boolean {
    if (isEnabled && detent == ListSheetDetent.HALF && downwardPx >= switchDistancePx) {
      detent = ListSheetDetent.COLLAPSED
      return true
    }
    return false
  }
}

/**
 * The vertical screen position (0 is the top, 1 the bottom) to center a newly selected feature at:
 * the middle of the map left visible above a sheet [peekHeight] tall, kept between 10% and 50% of a
 * map [maxHeight] tall so the feature never hides under the search bar or below the middle. Mobile
 * has no side details panel, so the feature stays centered horizontally.
 */
internal fun selectedFeatureScreenY(maxHeight: Dp, peekHeight: Dp): Float {
  if (maxHeight <= 0.dp) return MAX_FEATURE_SCREEN_Y
  val visibleHeight = (maxHeight - peekHeight).coerceAtLeast(0.dp)
  return ((visibleHeight / 2) / maxHeight).coerceIn(MIN_FEATURE_SCREEN_Y, MAX_FEATURE_SCREEN_Y)
}

/**
 * Maximum height of the expanded bottom sheet over a screen [maxHeight] tall with status bar inset
 * [topInset]. The sheet rises high enough to cover the floating search bar (whose top sits at
 * `topInset + 10.dp`) while leaving a small sliver of map visible above its rounded top corners so
 * it never fills 100% of the screen.
 */
internal fun mainSurveySheetExpandedHeight(maxHeight: Dp, topInset: Dp = 0.dp): Dp =
  (maxHeight - topInset - EXPANDED_TOP_GAP).coerceAtLeast(MIN_HALF_DOCKED_PEEK)

private const val HALF_DOCKED_PEEK_FRACTION = 0.45f
private val MIN_HALF_DOCKED_PEEK = 152.dp
private const val DIRECTION_SLOP_FRACTION = 0.15f
/** Room for the sheet handle, the `Current survey` line, a two-line title, and its area. */
private val LIST_PEEK = 122.dp
private val EXPANDED_TOP_GAP = 8.dp
private const val MIN_FEATURE_SCREEN_Y = 0.10f
private const val MAX_FEATURE_SCREEN_Y = 0.50f
