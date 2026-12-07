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
package org.openforis.collectone.web.ui.formeditor.choices

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.editor.ChoiceColors
import org.openforis.collectone.app.domain.model.editor.EditorChoice
import org.openforis.collectone.app.domain.model.editor.EditorChoiceImage
import org.openforis.collectone.app.domain.model.library.LibraryConcept
import org.openforis.collectone.app.ui.common.PlatformPickResult
import org.openforis.collectone.app.ui.common.isPlatformMediaPickerAvailable
import org.openforis.collectone.app.ui.common.openPlatformMediaPicker
import org.openforis.collectone.core.forms.media.MediaCapture
import org.openforis.collectone.core.forms.ui.controls.DropdownMenuItem
import org.openforis.collectone.core.forms.ui.controls.IconButton
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_add_choice_image
import org.openforis.collectone.web.resources.formeditor_choice_color
import org.openforis.collectone.web.resources.formeditor_choice_color_named
import org.openforis.collectone.web.resources.formeditor_choice_color_none
import org.openforis.collectone.web.resources.formeditor_choice_image
import org.openforis.collectone.web.resources.formeditor_code_value
import org.openforis.collectone.web.resources.formeditor_link_to_standard_choice
import org.openforis.collectone.web.resources.formeditor_not_linked
import org.openforis.collectone.web.resources.formeditor_remove_image
import org.openforis.collectone.web.resources.formeditor_replace_image
import org.openforis.collectone.web.resources.formeditor_text_choice
import org.openforis.collectone.web.ui.formeditor.ColorDot
import org.openforis.collectone.web.ui.formeditor.text

/**
 * Non-interactive marker shown beside each choice when the question's visual style is text only.
 * Colors are picked only in the "Color" visual style.
 */
@Composable
internal fun ChoiceTextStyleIndicator() {
  val colors = MaterialTheme.colorScheme
  val description = stringResource(Res.string.formeditor_text_choice)
  Surface(
    shape = MaterialTheme.shapes.extraSmall,
    color = colors.surfaceContainerHigh,
    border = BorderStroke(1.dp, colors.outlineVariant),
    modifier = Modifier.size(32.dp).semantics { contentDescription = description },
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        Icons.Outlined.TextFields,
        contentDescription = null,
        tint = colors.onSurfaceVariant,
        modifier = Modifier.size(16.dp),
      )
    }
  }
}

/**
 * Compact linked-concept chip rendered directly underneath each choice's label field when the
 * parent select question is linked to a standard dictionary concept with a code list.
 */
@Composable
internal fun ChoiceConceptLinkChip(
  concept: LibraryConcept,
  choice: EditorChoice,
  language: String,
  onSelect: (String?) -> Unit,
  enabled: Boolean = true,
  modifier: Modifier = Modifier,
) {
  var expanded by remember { mutableStateOf(false) }
  val colors = MaterialTheme.colorScheme
  val matched = concept.codeList.firstOrNull { it.code == choice.code }
  val isLinked = choice.code != null
  val chipText =
    when {
      matched != null -> "${matched.label.get(language)} (${matched.code})"
      choice.code != null -> stringResource(Res.string.formeditor_code_value, choice.code.orEmpty())
      else -> stringResource(Res.string.formeditor_link_to_standard_choice)
    }

  Box(modifier = modifier) {
    Surface(
      onClick = { expanded = true },
      enabled = enabled,
      shape = RoundedCornerShape(8.dp),
      color =
        if (isLinked) colors.secondaryContainer.copy(alpha = 0.65f) else colors.surfaceContainerLow,
      contentColor = if (isLinked) colors.onSecondaryContainer else colors.onSurfaceVariant,
      border =
        BorderStroke(
          1.dp,
          if (isLinked) colors.secondary.copy(alpha = 0.4f) else colors.outlineVariant,
        ),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          Icons.Outlined.Link,
          contentDescription = null,
          tint = if (isLinked) colors.primary else colors.onSurfaceVariant,
          modifier = Modifier.size(14.dp),
        )
        Text(
          text = chipText,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = if (isLinked) FontWeight.Medium else FontWeight.Normal,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (enabled) {
          Icon(
            Icons.Outlined.ExpandMore,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
          )
        }
      }
    }
    ChoiceConceptLinkMenu(
      concept = concept,
      selectedCode = choice.code,
      language = language,
      expanded = expanded && enabled,
      onDismiss = { expanded = false },
      onSelect = { code ->
        onSelect(code)
        expanded = false
      },
    )
  }
}

@Composable
private fun ChoiceConceptLinkMenu(
  concept: LibraryConcept,
  selectedCode: String?,
  language: String,
  expanded: Boolean,
  onDismiss: () -> Unit,
  onSelect: (String?) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
    DropdownMenuItem(
      text = { Text(stringResource(Res.string.formeditor_not_linked)) },
      onClick = { onSelect(null) },
    )
    concept.codeList.forEach { item ->
      val isSelected = item.code == selectedCode
      DropdownMenuItem(
        text = { Text("${item.label.get(language)} (${item.code})") },
        leadingIcon = {
          Icon(
            if (isSelected) Icons.Outlined.Check else Icons.Outlined.Link,
            contentDescription = null,
            tint = if (isSelected) colors.primary else colors.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
          )
        },
        onClick = { onSelect(item.code) },
      )
    }
  }
}

/** Color dot for a choice; opens a compact palette. Every choice has a color in this style. */
@Composable
internal fun ChoiceColorButton(
  colorHex: String?,
  onSelect: (String) -> Unit,
  enabled: Boolean = true,
) {
  var expanded by remember { mutableStateOf(false) }
  val colors = MaterialTheme.colorScheme
  Box {
    IconButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.size(32.dp)) {
      val colorName = ChoiceColors.nameOf(colorHex) ?: colorHex
      ColorDot(
        colorHex = colorHex,
        contentDescription =
          if (colorName != null) stringResource(Res.string.formeditor_choice_color_named, colorName)
          else stringResource(Res.string.formeditor_choice_color_none),
        size = 24.dp,
      )
    }
    DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
      Text(
        text = stringResource(Res.string.formeditor_choice_color),
        style = MaterialTheme.typography.labelMedium,
        color = colors.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
      )
      ChoiceColors.palette.chunked(5).forEach { row ->
        Row(
          modifier = Modifier.padding(horizontal = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          row.forEach { (name, hex) ->
            IconButton(
              onClick = {
                onSelect(hex)
                expanded = false
              },
              modifier = Modifier.size(36.dp),
            ) {
              ColorDot(
                colorHex = hex,
                contentDescription = name,
                isSelected = hex.equals(colorHex, ignoreCase = true),
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Attaches a small image to a choice using the platform picker (downscaled to
 * [EditorChoiceImage.MAX_PIXELS] on the long edge). Shows a thumbnail with Replace / Remove once
 * set.
 */
@Composable
internal fun ChoiceImageButton(
  image: EditorChoiceImage?,
  onPicked: (EditorChoiceImage) -> Unit,
  onRemove: () -> Unit,
  onError: (String) -> Unit,
  enabled: Boolean = true,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val pick = {
    openPlatformMediaPicker(
      accept = "image/*",
      capture = "",
      maxPixels = EditorChoiceImage.MAX_PIXELS,
    ) { result ->
      when (result) {
        is PlatformPickResult.Picked -> {
          val file = result.file
          val mimeType =
            file.mimeType.ifBlank { MediaCapture.mimeTypeForFileName(file.fileName).orEmpty() }
          onPicked(EditorChoiceImage(mimeType, file.content.readByteString().base64()))
        }
        is PlatformPickResult.Failed -> onError(result.message)
        PlatformPickResult.Cancelled -> Unit
      }
    }
  }
  if (image == null) {
    IconButton(
      onClick = pick,
      enabled = enabled && isPlatformMediaPickerAvailable,
      modifier = Modifier.size(32.dp),
    ) {
      Icon(
        Icons.Outlined.AddPhotoAlternate,
        contentDescription = stringResource(Res.string.formeditor_add_choice_image),
        modifier = Modifier.size(20.dp),
      )
    }
    return
  }
  ChoiceImageThumbnail(
    image = image,
    enabled = enabled,
    menuExpanded = menuExpanded,
    onMenuExpandedChange = { menuExpanded = it },
    onPick = pick,
    onRemove = onRemove,
  )
}

@Composable
private fun ChoiceImageThumbnail(
  image: EditorChoiceImage,
  enabled: Boolean,
  menuExpanded: Boolean,
  onMenuExpandedChange: (Boolean) -> Unit,
  onPick: () -> Unit,
  onRemove: () -> Unit,
) {
  Box {
    val bitmap = rememberChoiceImageBitmap(image)
    Surface(
      onClick = { onMenuExpandedChange(true) },
      enabled = enabled,
      shape = MaterialTheme.shapes.extraSmall,
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.size(32.dp),
    ) {
      if (bitmap != null) {
        Image(
          bitmap = bitmap,
          contentDescription = stringResource(Res.string.formeditor_choice_image),
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            Icons.Outlined.Photo,
            contentDescription = stringResource(Res.string.formeditor_choice_image),
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
    DropdownMenu(
      expanded = menuExpanded && enabled,
      onDismissRequest = { onMenuExpandedChange(false) },
    ) {
      DropdownMenuItem(
        text = { Text(stringResource(Res.string.formeditor_replace_image)) },
        leadingIcon = { Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null) },
        enabled = isPlatformMediaPickerAvailable,
        onClick = {
          onMenuExpandedChange(false)
          onPick()
        },
      )
      DropdownMenuItem(
        text = { Text(stringResource(Res.string.formeditor_remove_image)) },
        leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
        onClick = {
          onMenuExpandedChange(false)
          onRemove()
        },
      )
    }
  }
}

/** Decodes [image] for display, or `null` if the bytes aren't a decodable bitmap. */
@OptIn(ExperimentalResourceApi::class, ExperimentalEncodingApi::class)
@Composable
internal fun rememberChoiceImageBitmap(image: EditorChoiceImage): ImageBitmap? =
  remember(image) { runCatching { Base64.decode(image.base64).decodeToImageBitmap() }.getOrNull() }
