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
package org.openforis.collectone.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.window.DialogProperties
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.backdropClickable
import org.openforis.collectone.ui.controls.clickable

/**
 * Whether [ModalBottomSheetOverlay] and [AlertDialogOverlay] render strictly inside their parent
 * composable's bounds instead of using Material 3's window-level [ModalBottomSheet] and
 * [BasicAlertDialog].
 *
 * Defaults to `false` so real mobile and web apps use native Material 3 dialogs and modal bottom
 * sheets (with platform back/escape handling, focus traversal, and window scrims). Preview device
 * hosts such as `DeviceFrame` and the mobile workbench provide `true` so overlays stay visually
 * clipped inside the preview device bezel.
 */
val LocalContainOverlaysInBounds = compositionLocalOf { false }

/** The tallest a [ModalBottomSheetOverlay] gets unless its caller asks for another cap. */
val ModalBottomSheetOverlayDefaultMaxHeight = 560.dp

/** Total height of [CompactSheetDragHandle] (8 dp top + 4 dp pill + 4 dp bottom). */
val CompactSheetDragHandleHeight: Dp = 16.dp

/**
 * Compact bottom sheet drag affordance with reduced vertical padding compared to Material's 48 dp
 * default [BottomSheetDefaults.DragHandle].
 */
@Composable
fun CompactSheetDragHandle(modifier: Modifier = Modifier) {
  Box(
    modifier = modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier.size(width = 32.dp, height = 4.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
    )
  }
}

/**
 * Compact circular icon button with a subtle theme-backed tonal background
 * (`surfaceContainerHighest`), used for bottom sheet header actions such as Close and Share. A
 * button that isn't [enabled] keeps its background and dims its icon.
 */
@Composable
fun SheetCircleIconButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  content: @Composable () -> Unit,
) {
  IconButton(
    onClick = onClick,
    modifier = modifier.size(32.dp),
    enabled = enabled,
    shape = CircleShape,
    colors =
      IconButtonDefaults.iconButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
      ),
    content = content,
  )
}

/**
 * Material 3 Modal Bottom Sheet.
 *
 * Uses Material 3's [ModalBottomSheet] by default ([LocalContainOverlaysInBounds] is `false`).
 * Inside preview device frames (where [LocalContainOverlaysInBounds] is `true`), renders within its
 * parent container bounds instead so sheets stay visually clipped inside the device bezel.
 *
 * @param maxHeight the tallest the sheet gets; callers whose content should leave more of the
 *   underlying screen visible can pass a lower cap, or [Dp.Unspecified] to allow full-height
 *   expansion.
 * @param skipPartiallyExpanded when `false`, the sheet opens partially expanded and can be swiped
 *   up to full height before scrolling its inner content.
 * @param expandSignal increment this counter to programmatically expand the sheet (for example,
 *   when a text field inside a partially expanded sheet gains focus).
 * @param sheetModifier modifier applied to the sheet's container.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModalBottomSheetOverlay(
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
  showDragHandle: Boolean = true,
  maxHeight: Dp = ModalBottomSheetOverlayDefaultMaxHeight,
  skipPartiallyExpanded: Boolean = true,
  expandSignal: Int = 0,
  sheetModifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  if (LocalContainOverlaysInBounds.current) {
    ContainedModalBottomSheetOverlay(
      onDismissRequest = onDismissRequest,
      modifier = modifier,
      showDragHandle = showDragHandle,
      maxHeight = maxHeight,
      sheetModifier = sheetModifier,
      content = content,
    )
    return
  }

  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded)
  LaunchedEffect(expandSignal) {
    if (expandSignal > 0) {
      sheetState.expand()
    }
  }

  val contentMaxHeight =
    when {
      !maxHeight.isSpecified -> Dp.Unspecified
      showDragHandle -> (maxHeight - CompactSheetDragHandleHeight).coerceAtLeast(0.dp)
      else -> maxHeight
    }
  ModalBottomSheet(
    onDismissRequest = onDismissRequest,
    modifier = modifier,
    sheetState = sheetState,
    shape = BottomSheetDefaults.ExpandedShape,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor = MaterialTheme.colorScheme.onSurface,
    tonalElevation = BottomSheetDefaults.Elevation,
    scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = SurfaceAlphas.SCRIM),
    dragHandle = if (showDragHandle) ({ CompactSheetDragHandle() }) else null,
  ) {
    // Cap height inside the sheet content rather than on ModalBottomSheet's modifier: Material 3
    // computes bottom-docked anchors from the incoming maxHeight constraint, so clamping
    // ModalBottomSheet's own modifier shrinks fullHeight to maxHeight and docks the sheet to the
    // top of the screen instead of the bottom.
    val heightModifier =
      if (contentMaxHeight.isSpecified) Modifier.heightIn(max = contentMaxHeight) else Modifier
    Column(modifier = sheetModifier.fillMaxWidth().then(heightModifier).imePadding()) {
      if (!showDragHandle) {
        Spacer(modifier = Modifier.height(12.dp))
      }
      content()
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContainedModalBottomSheetOverlay(
  onDismissRequest: () -> Unit,
  modifier: Modifier,
  showDragHandle: Boolean,
  maxHeight: Dp,
  sheetModifier: Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  Box(modifier = modifier.fillMaxSize()) {
    // M3 Modal Scrim confined to the mobile preview frame
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(MaterialTheme.colorScheme.scrim.copy(alpha = SurfaceAlphas.SCRIM))
          .backdropClickable(onClick = onDismissRequest)
    )
    // M3 Bottom Sheet Container
    val containedHeightModifier =
      if (maxHeight.isSpecified) Modifier.heightIn(max = maxHeight) else Modifier
    Surface(
      modifier =
        sheetModifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .then(containedHeightModifier)
          .imePadding()
          .clip(BottomSheetDefaults.ExpandedShape)
          .clickable(enabled = false) {},
      shape = BottomSheetDefaults.ExpandedShape,
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      contentColor = MaterialTheme.colorScheme.onSurface,
      tonalElevation = BottomSheetDefaults.Elevation,
      shadowElevation = 12.dp,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        if (showDragHandle) {
          CompactSheetDragHandle()
        } else {
          Spacer(modifier = Modifier.height(12.dp))
        }
        content()
      }
    }
  }
}

/** The widest an [AlertDialogOverlay] gets unless its caller asks for more. */
val AlertDialogOverlayDefaultMaxWidth = 340.dp

/**
 * Material 3 AlertDialog.
 *
 * Uses Material 3's [BasicAlertDialog] by default ([LocalContainOverlaysInBounds] is `false`).
 * Inside preview device frames (where [LocalContainOverlaysInBounds] is `true`), renders within its
 * parent container bounds instead so dialogs stay centered inside the device bezel.
 *
 * @param maxWidth the widest the dialog gets; it is narrower in a narrower parent. Material 3
 *   allows up to 560 dp, for dialogs whose text or buttons need the room on wide screens.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertDialogOverlay(
  onDismissRequest: () -> Unit,
  title: @Composable () -> Unit,
  text: @Composable () -> Unit,
  confirmButton: @Composable () -> Unit,
  modifier: Modifier = Modifier,
  icon: (@Composable () -> Unit)? = null,
  dismissButton: (@Composable () -> Unit)? = null,
  maxWidth: Dp = AlertDialogOverlayDefaultMaxWidth,
) {
  if (LocalContainOverlaysInBounds.current) {
    ContainedAlertDialogOverlay(
      onDismissRequest = onDismissRequest,
      title = title,
      text = text,
      confirmButton = confirmButton,
      modifier = modifier,
      icon = icon,
      dismissButton = dismissButton,
      maxWidth = maxWidth,
    )
    return
  }

  BasicAlertDialog(
    onDismissRequest = onDismissRequest,
    modifier = modifier,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    AlertDialogSurface(
      title = title,
      text = text,
      confirmButton = confirmButton,
      icon = icon,
      dismissButton = dismissButton,
      maxWidth = maxWidth,
    )
  }
}

@Composable
private fun ContainedAlertDialogOverlay(
  onDismissRequest: () -> Unit,
  title: @Composable () -> Unit,
  text: @Composable () -> Unit,
  confirmButton: @Composable () -> Unit,
  modifier: Modifier,
  icon: (@Composable () -> Unit)?,
  dismissButton: (@Composable () -> Unit)?,
  maxWidth: Dp,
) {
  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.Center,
  ) {
    // M3 Modal Scrim confined to the mobile preview frame
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(MaterialTheme.colorScheme.scrim.copy(alpha = SurfaceAlphas.SCRIM))
          .backdropClickable(onClick = onDismissRequest)
    )
    AlertDialogSurface(
      title = title,
      text = text,
      confirmButton = confirmButton,
      icon = icon,
      dismissButton = dismissButton,
      maxWidth = maxWidth,
      surfaceModifier =
        Modifier.clip(MaterialTheme.shapes.extraLarge).clickable(enabled = false) {},
    )
  }
}

@Composable
private fun AlertDialogSurface(
  title: @Composable () -> Unit,
  text: @Composable () -> Unit,
  confirmButton: @Composable () -> Unit,
  icon: (@Composable () -> Unit)?,
  dismissButton: (@Composable () -> Unit)?,
  maxWidth: Dp,
  surfaceModifier: Modifier = Modifier,
) {
  Surface(
    modifier = Modifier.padding(24.dp).widthIn(min = 280.dp, max = maxWidth).then(surfaceModifier),
    shape = MaterialTheme.shapes.extraLarge,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor = MaterialTheme.colorScheme.onSurface,
    tonalElevation = 6.dp,
    shadowElevation = 8.dp,
  ) {
    Column(
      modifier = Modifier.padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      if (icon != null) {
        Box(modifier = Modifier.padding(bottom = 16.dp)) { icon() }
      }
      Box(modifier = Modifier.padding(bottom = 16.dp)) { title() }
      Box(modifier = Modifier.fillMaxWidth().weight(1f, fill = false).padding(bottom = 24.dp)) {
        text()
      }
      // Like Material 3's own dialog, the buttons share a row while they fit and stack, still
      // end-aligned, once they don't, so a long label never has to wrap inside its button.
      @OptIn(ExperimentalLayoutApi::class)
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
      ) {
        if (dismissButton != null) dismissButton()
        confirmButton()
      }
    }
  }
}
