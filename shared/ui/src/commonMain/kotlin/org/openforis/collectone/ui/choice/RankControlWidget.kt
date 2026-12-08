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
package org.openforis.collectone.ui.choice

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.model.ComponentState
import org.openforis.collectone.ui.BadgeTone
import org.openforis.collectone.ui.FormRunnerViewModel
import org.openforis.collectone.ui.TonalBadge
import org.openforis.collectone.ui.controls.OutlinedCard
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.interactivePointerIcon
import org.openforis.collectone.ui.isDenseDensity
import org.openforis.collectone.ui.resources.Res
import org.openforis.collectone.ui.resources.forms_number_badge
import org.openforis.collectone.ui.resources.forms_rank_drag_to_reorder
import org.openforis.collectone.ui.resources.forms_rank_instructions
import org.openforis.collectone.ui.resources.forms_rank_move_down
import org.openforis.collectone.ui.resources.forms_rank_move_up
import org.openforis.collectone.ui.resources.forms_select_parent_first

private val RankItemSpacing = 8.dp
private val DenseRankItemSpacing = 4.dp

/** Lines of label text every rank row has room for; longer labels end in an ellipsis. */
internal const val RANK_LABEL_MAX_LINES = 2

/** Vertical padding above and below a rank row's content. */
private val RankItemVerticalPadding = 12.dp
private val DenseRankItemVerticalPadding = 6.dp

/**
 * Height of a rank row before it is measured: [RANK_LABEL_MAX_LINES] lines of `bodyMedium` (20.sp
 * line height at the default font scale) plus [RankItemVerticalPadding] twice and the card border.
 */
private val DefaultRankItemHeight = 66.dp
private val DenseDefaultRankItemHeight = 50.dp

/** Test tag prefix of a rank row; the choice value follows it. */
internal const val RANK_ITEM_TAG_PREFIX = "rank-item-"

/**
 * Renders an ordered `<rank>` question (`ControlType.CONTROL_RANK`) where items can be reordered
 * either by dragging cards vertically or by activating the up/down buttons.
 */
@Composable
internal fun RankControlWidget(
  control: ComponentState.ControlState,
  controller: FormRunnerViewModel,
) {
  val colors = MaterialTheme.colorScheme
  val dense = isDenseDensity()
  val density = LocalDensity.current
  val path = control.canonicalPath
  // A cascading rank question only ranks the choices its parent's answer allows.
  val runnerUiState by controller.uiState.collectAsState()
  val parentInfo =
    remember(control, runnerUiState.formState) { controller.parentQuestionInfoFor(control) }
  if (parentInfo != null && !parentInfo.isAnswered) {
    Text(
      text = stringResource(Res.string.forms_select_parent_first, parentInfo.label),
      style = MaterialTheme.typography.bodySmall.copy(color = colors.onSurfaceVariant),
    )
    return
  }
  val options = CascadingSelects.allowedOptions(control.options, parentInfo?.selectedValues)
  val orderedOptions = resolveOrderedRankOptions(control, options)

  val drag = remember { RankReorderState() }
  // Every row is as tall as two lines of label text, whatever the label's length, so the list
  // keeps one pitch for dragging and a long label can't push the rows below it around.
  val labelStyle = MaterialTheme.typography.bodyMedium
  val labelAreaHeight =
    with(density) {
      if (labelStyle.lineHeight.isSp) (labelStyle.lineHeight * RANK_LABEL_MAX_LINES).toDp()
      else 40.dp
    }
  val itemSpacing = if (dense) DenseRankItemSpacing else RankItemSpacing
  val defaultHeightPx =
    with(density) { (if (dense) DenseDefaultRankItemHeight else DefaultRankItemHeight).toPx() }
  val spacingPx = with(density) { itemSpacing.toPx() }
  var itemHeightPx by remember { mutableFloatStateOf(defaultHeightPx) }
  val pitchPx = (itemHeightPx + spacingPx).coerceAtLeast(1f)

  val moveOption: (fromIndex: Int, toIndex: Int) -> Unit = { fromIndex, toIndex ->
    val currentCodes = orderedOptions.map { it.value }
    val updatedCodes = currentCodes.movedRankItem(fromIndex, toIndex)
    if (updatedCodes != currentCodes) {
      controller.updateMultiSelect(path, updatedCodes)
    }
  }

  // Semantics blocks are not composable, so resolve the accessibility action labels up front.
  val moveUpLabel = stringResource(Res.string.forms_rank_move_up)
  val moveDownLabel = stringResource(Res.string.forms_rank_move_down)

  Column(verticalArrangement = Arrangement.spacedBy(itemSpacing)) {
    Text(
      text = stringResource(Res.string.forms_rank_instructions),
      style = MaterialTheme.typography.labelMedium.copy(color = colors.onSurfaceVariant),
    )
    orderedOptions.forEachIndexed { index, option ->
      key(option.value) {
        RankOptionCard(
          option = option,
          index = index,
          totalCount = orderedOptions.size,
          drag = drag,
          pitchPx = pitchPx,
          labelStyle = labelStyle,
          labelAreaHeight = labelAreaHeight,
          moveUpLabel = moveUpLabel,
          moveDownLabel = moveDownLabel,
          onHeightMeasured = { itemHeightPx = it },
          onMove = moveOption,
        )
      }
    }
  }
}

private fun resolveOrderedRankOptions(
  control: ComponentState.ControlState,
  options: List<org.openforis.collectone.core.forms.model.ResolvedChoiceOption>,
): List<org.openforis.collectone.core.forms.model.ResolvedChoiceOption> {
  val listValues =
    control.fieldState.value
      ?.list_value
      ?.values
      ?.mapNotNull { it.string_value }
      ?.takeIf {
        it.isNotEmpty()
      }
  val scalarValues =
    control.fieldState.value
      ?.scalar_value
      ?.string_value
      ?.trim()
      ?.split(Regex("\\s+"))
      ?.filter { it.isNotEmpty() }
      ?.takeIf { it.isNotEmpty() }
  val currentRankedValues = listValues ?: scalarValues ?: options.map { it.value }
  return currentRankedValues.mapNotNull { code -> options.find { it.value == code } } +
    options.filter { opt -> opt.value !in currentRankedValues }
}

@Composable
private fun RankOptionCard(
  option: org.openforis.collectone.core.forms.model.ResolvedChoiceOption,
  index: Int,
  totalCount: Int,
  drag: RankReorderState,
  pitchPx: Float,
  labelStyle: androidx.compose.ui.text.TextStyle,
  labelAreaHeight: androidx.compose.ui.unit.Dp,
  moveUpLabel: String,
  moveDownLabel: String,
  onHeightMeasured: (Float) -> Unit,
  onMove: (fromIndex: Int, toIndex: Int) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val isDragged = drag.draggingKey == option.value
  val shift by
    animateFloatAsState(
      targetValue = drag.shiftFor(index) * pitchPx,
      animationSpec = if (drag.isDragging) spring() else snap(),
    )
  val displayIndex = drag.displayIndexFor(index, option.value, totalCount)
  val surfaceColor = if (isDragged) colors.surfaceContainerHighest else colors.surfaceContainerLow
  val colorStyle = rememberRankOptionColorStyle(option, isDragged, surfaceColor)

  OutlinedCard(
    modifier =
      rankOptionCardModifier(
        optionValue = option.value,
        index = index,
        totalCount = totalCount,
        isDragged = isDragged,
        shift = shift,
        drag = drag,
        pitchPx = pitchPx,
        moveUpLabel = moveUpLabel,
        moveDownLabel = moveDownLabel,
        onHeightMeasured = onHeightMeasured,
        onMove = onMove,
      ),
    shape = MaterialTheme.shapes.medium,
    colors =
      CardDefaults.outlinedCardColors(
        containerColor = colorStyle?.containerColor ?: surfaceColor,
        contentColor = colorStyle?.contentColor ?: colors.onSurface,
      ),
    border =
      BorderStroke(
        width = colorStyle?.borderWidth ?: if (isDragged) 2.dp else 1.dp,
        color = colorStyle?.borderColor ?: if (isDragged) colors.primary else colors.outlineVariant,
      ),
  ) {
    RankOptionCardContent(
      label = option.label.text,
      displayIndex = displayIndex,
      isDragged = isDragged,
      colorStyle = colorStyle,
      labelStyle = labelStyle,
      labelAreaHeight = labelAreaHeight,
    )
  }
}

@Composable
private fun rememberRankOptionColorStyle(
  option: org.openforis.collectone.core.forms.model.ResolvedChoiceOption,
  isDragged: Boolean,
  surfaceColor: Color,
): ChoiceOptionColorStyle? {
  val choiceColor = ChoiceImageRegistry.parseChoiceColor(option.properties["color"]) ?: return null
  return ChoiceImageRegistry.choiceOptionColorStyle(
    choiceColor = choiceColor,
    isSelected = isDragged,
    surfaceColor = surfaceColor,
    onSurfaceColor = MaterialTheme.colorScheme.onSurface,
    tintContainer = false,
  )
}

@Composable
private fun rankOptionCardModifier(
  optionValue: String,
  index: Int,
  totalCount: Int,
  isDragged: Boolean,
  shift: Float,
  drag: RankReorderState,
  pitchPx: Float,
  moveUpLabel: String,
  moveDownLabel: String,
  onHeightMeasured: (Float) -> Unit,
  onMove: (fromIndex: Int, toIndex: Int) -> Unit,
): Modifier =
  Modifier.fillMaxWidth()
    .testTag(RANK_ITEM_TAG_PREFIX + optionValue)
    .onSizeChanged { size -> if (size.height > 0) onHeightMeasured(size.height.toFloat()) }
    .zIndex(if (isDragged) 1f else 0f)
    .graphicsLayer {
      translationY = if (isDragged) drag.offset else shift
      val lift = if (isDragged) 1.02f else 1f
      scaleX = lift
      scaleY = lift
      shadowElevation = if (isDragged) 8.dp.toPx() else 0f
    }
    .interactivePointerIcon()
    .rankDragToReorder(
      state = drag,
      key = optionValue,
      index = index,
      count = totalCount,
      pitchPx = pitchPx,
      onMove = onMove,
    )
    .semantics {
      customActions = buildRankCustomActions(index, totalCount, moveUpLabel, moveDownLabel, onMove)
    }

@Composable
private fun RankOptionCardContent(
  label: String,
  displayIndex: Int,
  isDragged: Boolean,
  colorStyle: ChoiceOptionColorStyle?,
  labelStyle: androidx.compose.ui.text.TextStyle,
  labelAreaHeight: androidx.compose.ui.unit.Dp,
) {
  val colors = MaterialTheme.colorScheme
  val dense = isDenseDensity()
  Row(
    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier =
        Modifier.weight(1f)
          .padding(
            horizontal = if (dense) 10.dp else 12.dp,
            vertical = if (dense) DenseRankItemVerticalPadding else RankItemVerticalPadding,
          )
          .height(labelAreaHeight),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(if (dense) 8.dp else 10.dp),
    ) {
      Icon(
        imageVector = RankDragHandleIcon,
        contentDescription = stringResource(Res.string.forms_rank_drag_to_reorder),
        tint =
          colorStyle?.contentColor ?: if (isDragged) colors.primary else colors.onSurfaceVariant,
        modifier = Modifier.size(if (dense) 16.dp else 20.dp),
      )
      TonalBadge(
        text = stringResource(Res.string.forms_number_badge, displayIndex + 1),
        tone = BadgeTone.PRIMARY,
      )
      if (colorStyle != null) {
        Surface(
          modifier = Modifier.size(if (dense) 16.dp else 20.dp),
          shape = RoundedCornerShape(if (dense) 5.dp else 6.dp),
          color = colorStyle.swatchColor,
          border = BorderStroke(1.dp, colorStyle.swatchBorderColor),
        ) {}
      }
      Text(
        text = label,
        style =
          labelStyle.copy(
            fontWeight = if (colorStyle != null) FontWeight.SemiBold else FontWeight.Medium,
            color = colorStyle?.contentColor ?: colors.onSurface,
          ),
        maxLines = RANK_LABEL_MAX_LINES,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

private fun buildRankCustomActions(
  index: Int,
  totalCount: Int,
  moveUpLabel: String,
  moveDownLabel: String,
  onMove: (fromIndex: Int, toIndex: Int) -> Unit,
): List<CustomAccessibilityAction> = buildList {
  if (index > 0) {
    add(
      CustomAccessibilityAction(moveUpLabel) {
        onMove(index, index - 1)
        true
      }
    )
  }
  if (index < totalCount - 1) {
    add(
      CustomAccessibilityAction(moveDownLabel) {
        onMove(index, index + 1)
        true
      }
    )
  }
}

/**
 * Drag-and-drop reordering state for a vertical list of rank option cards.
 *
 * The underlying option list is only committed on drop. While dragging, the dragged card follows
 * the pointer ([offset]), its siblings shift by one [pitch] ([shiftFor]) to open a gap at
 * [targetIndex], and the displayed rank badges update live via [displayIndexFor].
 */
internal class RankReorderState {
  var draggingKey: String? by mutableStateOf(null)
    private set

  var fromIndex: Int by mutableIntStateOf(-1)
    private set

  /** Vertical pointer travel of the dragged item in pixels. */
  var offset: Float by mutableFloatStateOf(0f)
    private set

  private var itemCount = 0
  private var pitch = 1f

  val isDragging: Boolean
    get() = draggingKey != null

  /** Index the dragged item would land at if dropped now, or -1 when idle. */
  val targetIndex: Int
    get() = if (isDragging) rankDragTargetIndex(fromIndex, offset, pitch, itemCount) else -1

  fun start(key: String, index: Int, count: Int, pitch: Float) {
    draggingKey = key
    fromIndex = index
    itemCount = count
    this.pitch = pitch.coerceAtLeast(1f)
    offset = 0f
  }

  /** Moves the dragged item by [delta] pixels, keeping it within half a pitch of the list ends. */
  fun dragBy(delta: Float) {
    if (!isDragging) return
    val min = -fromIndex * pitch - pitch / 2f
    val max = (itemCount - 1 - fromIndex) * pitch + pitch / 2f
    offset = (offset + delta).coerceIn(min, max)
  }

  /** Visual shift, in pitches (-1, 0, +1), for the non-dragged item at [index]. */
  fun shiftFor(index: Int): Int =
    if (!isDragging || index == fromIndex) 0 else rankDragShiftFor(index, fromIndex, targetIndex)

  /**
   * Effective 0-based rank position shown on the badge of the item at [index] with [key] while a
   * drag is active (or [index] when idle).
   */
  fun displayIndexFor(index: Int, key: String, count: Int = itemCount): Int {
    if (!isDragging || count <= 0) return index
    val raw = if (draggingKey == key) targetIndex else index + shiftFor(index)
    return raw.coerceIn(0, count - 1)
  }

  /** Ends the drag, returning the dragged key and its drop index (or `null` if idle). */
  fun end(): Pair<String, Int>? {
    val key = draggingKey ?: return null
    val result = key to targetIndex
    cancel()
    return result
  }

  fun cancel() {
    draggingKey = null
    fromIndex = -1
    offset = 0f
  }
}

/** Index an item starting at [from] lands on after being dragged [delta] px in a [pitch] list. */
internal fun rankDragTargetIndex(from: Int, delta: Float, pitch: Float, count: Int): Int {
  if (count <= 0) return -1
  val safePitch = pitch.coerceAtLeast(1f)
  return (from + (delta / safePitch).roundToInt()).coerceIn(0, count - 1)
}

/**
 * Direction (-1, 0, +1) the item at [index] shifts while the item at [from] hovers over [target].
 */
internal fun rankDragShiftFor(index: Int, from: Int, target: Int): Int =
  when {
    from < target && index in (from + 1)..target -> -1
    from > target && index in target until from -> 1
    else -> 0
  }

/** Returns a copy of this list with the element at [from] moved to [to]. */
internal fun <T> List<T>.movedRankItem(from: Int, to: Int): List<T> {
  if (from !in indices || to !in indices || from == to) return this
  return toMutableList().apply { add(to, removeAt(from)) }
}

/**
 * Makes a rank option card draggable within a [RankReorderState] list.
 *
 * Uses `awaitFirstDown(requireUnconsumed = true)` so presses on the child "Move up" and "Move down"
 * buttons are handled by those buttons without starting a drag, while vertical drags anywhere else
 * on the card are consumed before an enclosing `verticalScroll` container can claim them.
 */
@Composable
internal fun Modifier.rankDragToReorder(
  state: RankReorderState,
  key: String,
  index: Int,
  count: Int,
  pitchPx: Float,
  onMove: (fromIndex: Int, toIndex: Int) -> Unit,
): Modifier {
  val currentOnMove by rememberUpdatedState(onMove)
  return pointerInput(key, index, count, pitchPx) {
    awaitEachGesture {
      val down = awaitFirstDown(requireUnconsumed = true)
      val slopPx =
        if (down.type == PointerType.Mouse) {
          2.dp.toPx()
        } else {
          viewConfiguration.touchSlop * 0.5f
        }
      val (start, initialDeltaY) =
        awaitVerticalRankDragPastSlop(down, slopPx) ?: return@awaitEachGesture
      state.start(key, index, count, pitchPx)
      try {
        state.dragBy(initialDeltaY)
        val released =
          verticalDrag(start.id) { change ->
            state.dragBy(change.positionChange().y)
            change.consume()
          }
        if (released) {
          state.end()?.let { (_, to) -> if (to >= 0 && to != index) currentOnMove(index, to) }
        } else {
          state.cancel()
        }
      } catch (e: CancellationException) {
        state.cancel()
        throw e
      }
    }
  }
}

private suspend fun AwaitPointerEventScope.awaitVerticalRankDragPastSlop(
  down: PointerInputChange,
  slopPx: Float,
): Pair<PointerInputChange, Float>? {
  var travel = Offset.Zero
  while (true) {
    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return null
    if (!change.pressed || change.isConsumed) return null
    val delta = change.positionChange()
    travel += delta
    if (abs(travel.y) >= abs(travel.x) && abs(delta.y) > 0f) {
      change.consume()
    }
    if (abs(travel.y) > slopPx) {
      change.consume()
      return change to travel.y
    }
  }
}

/** Material Design `DragIndicator` (6-dot grip) icon (`24x24` viewport). */
internal val RankDragHandleIcon: ImageVector by lazy {
  ImageVector.Builder(
      name = "App.DragIndicator",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    )
    .path(fill = SolidColor(Color.Black)) {
      moveTo(11f, 18f)
      curveToRelative(0f, 1.1f, -0.9f, 2f, -2f, 2f)
      reflectiveCurveToRelative(-2f, -0.9f, -2f, -2f)
      reflectiveCurveToRelative(0.9f, -2f, 2f, -2f)
      reflectiveCurveTo(11f, 16.9f, 11f, 18f)
      close()
      moveTo(9f, 10f)
      curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
      reflectiveCurveToRelative(0.9f, 2f, 2f, 2f)
      reflectiveCurveToRelative(2f, -0.9f, 2f, -2f)
      reflectiveCurveTo(10.1f, 10f, 9f, 10f)
      close()
      moveTo(9f, 4f)
      curveTo(7.9f, 4f, 7f, 4.9f, 7f, 6f)
      reflectiveCurveToRelative(0.9f, 2f, 2f, 2f)
      reflectiveCurveToRelative(2f, -0.9f, 2f, -2f)
      reflectiveCurveTo(10.1f, 4f, 9f, 4f)
      close()
      moveTo(15f, 8f)
      curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
      reflectiveCurveToRelative(-0.9f, -2f, -2f, -2f)
      reflectiveCurveToRelative(-2f, 0.9f, -2f, 2f)
      reflectiveCurveTo(13.9f, 8f, 15f, 8f)
      close()
      moveTo(15f, 10f)
      curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
      reflectiveCurveToRelative(0.9f, 2f, 2f, 2f)
      reflectiveCurveToRelative(2f, -0.9f, 2f, -2f)
      reflectiveCurveTo(16.1f, 10f, 15f, 10f)
      close()
      moveTo(15f, 16f)
      curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
      reflectiveCurveToRelative(0.9f, 2f, 2f, 2f)
      reflectiveCurveToRelative(2f, -0.9f, 2f, -2f)
      reflectiveCurveTo(16.1f, 16f, 15f, 16f)
      close()
    }
    .build()
}
