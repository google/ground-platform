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
package org.openforis.collectone.v2.app.ui.datacollection.entity

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.StringResource
import org.openforis.collectone.v2.app.resources.Res
import org.openforis.collectone.v2.app.resources.app_download_pdf

/**
 * An item of a details surface's overflow menu ([DetailsOverflowMenu]), labeled [labelResource]
 * when set, else [label].
 */
data class DetailsMenuAction(
  val label: String = "",
  val icon: ImageVector,
  val labelResource: StringResource? = null,
  val onClick: () -> Unit,
)

/**
 * Web's `Download PDF` overflow menu item: generates the record's PDF on the device and saves it
 * right away (no share sheet, unlike mobile's `Share PDF`).
 */
fun downloadPdfMenuAction(onClick: () -> Unit): DetailsMenuAction =
  DetailsMenuAction(
    icon = Icons.Outlined.Download,
    labelResource = Res.string.app_download_pdf,
    onClick = onClick,
  )
