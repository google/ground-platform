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

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_clear_search_title_case
import org.openforis.collectone.app.resources.app_search
import org.openforis.collectone.app.resources.app_search_placeholder
import org.openforis.collectone.core.forms.ui.controls.IconButton

/** Vertical content padding of the compact search field in the web dashboard's left-hand panel. */
private val SidePanelSearchFieldVerticalPadding = 8.dp

/**
 * Search field at the top of the searchable list. Built from [BasicTextField] and
 * [OutlinedTextFieldDefaults.DecorationBox] so the [compact] variant (web dashboard side panel) can
 * use tighter vertical padding and `bodyMedium` text, about 48 dp tall (the icon slots' minimum)
 * instead of the 56 dp default kept on mobile for touch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ListSearchField(
  query: String,
  onQueryChange: (String) -> Unit,
  onClear: () -> Unit,
  compact: Boolean,
  modifier: Modifier = Modifier,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val colors =
    OutlinedTextFieldDefaults.colors(
      focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
      unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
      focusedBorderColor = MaterialTheme.colorScheme.primary,
      unfocusedBorderColor = Color.Transparent,
    )
  val shape = MaterialTheme.shapes.extraLarge
  val textStyle =
    if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge
  val contentPadding =
    if (compact) {
      OutlinedTextFieldDefaults.contentPadding(
        top = SidePanelSearchFieldVerticalPadding,
        bottom = SidePanelSearchFieldVerticalPadding,
      )
    } else {
      OutlinedTextFieldDefaults.contentPadding()
    }

  @Suppress("DEPRECATION")
  BasicTextField(
    value = query,
    onValueChange = onQueryChange,
    modifier = modifier,
    singleLine = true,
    textStyle = textStyle.copy(color = MaterialTheme.colorScheme.onSurface),
    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
    interactionSource = interactionSource,
  ) { innerTextField ->
    OutlinedTextFieldDefaults.DecorationBox(
      value = query,
      innerTextField = innerTextField,
      enabled = true,
      singleLine = true,
      visualTransformation = VisualTransformation.None,
      interactionSource = interactionSource,
      placeholder = { ListSearchFieldPlaceholder(compact = compact) },
      leadingIcon = { ListSearchFieldLeadingIcon() },
      trailingIcon =
        if (query.isNotEmpty()) {
          { ListSearchFieldClearButton(onClear = onClear) }
        } else {
          null
        },
      colors = colors,
      contentPadding = contentPadding,
      container = {
        OutlinedTextFieldDefaults.Container(
          enabled = true,
          isError = false,
          interactionSource = interactionSource,
          colors = colors,
          shape = shape,
        )
      },
    )
  }
}

@Composable
private fun ListSearchFieldPlaceholder(compact: Boolean) {
  Text(
    text = stringResource(Res.string.app_search_placeholder),
    style =
      if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

@Composable
private fun ListSearchFieldLeadingIcon() {
  Icon(
    imageVector = Icons.Outlined.Search,
    contentDescription = stringResource(Res.string.app_search),
    tint = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.size(18.dp),
  )
}

@Composable
private fun ListSearchFieldClearButton(onClear: () -> Unit) {
  IconButton(onClick = onClear, modifier = Modifier.size(32.dp)) {
    Icon(
      imageVector = Icons.Outlined.Close,
      contentDescription = stringResource(Res.string.app_clear_search_title_case),
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(16.dp),
    )
  }
}
