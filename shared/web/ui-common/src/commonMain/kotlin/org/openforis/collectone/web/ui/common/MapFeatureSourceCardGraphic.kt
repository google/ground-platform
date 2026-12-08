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
package org.openforis.collectone.web.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.openforis.collectone.web.domain.model.editor.WizardMapFeatureSource
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.wizard_map_source_field_freeform
import org.openforis.collectone.web.resources.wizard_map_source_import_file
import org.openforis.collectone.web.resources.wizard_map_source_sample_plots

/**
 * Illustration for each [WizardMapFeatureSource] card on Step 4 (`Map features`):
 * - [WizardMapFeatureSource.FIELD_FREEFORM]: Data collectors capturing points and walked polygons
 *   in the field.
 * - [WizardMapFeatureSource.SAMPLE_PLOTS]: Systematic sample plot grid inside a survey area.
 * - [WizardMapFeatureSource.IMPORT_FILE]: Pre-defined parcel polygons imported from GeoJSON / KML.
 */
@Composable
fun MapFeatureSourceCardGraphic(
  source: WizardMapFeatureSource,
  modifier: Modifier = Modifier,
) {
  val shape = MaterialTheme.shapes.small
  val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
  val drawableRes =
    when (source) {
      WizardMapFeatureSource.FIELD_FREEFORM -> Res.drawable.wizard_map_source_field_freeform
      WizardMapFeatureSource.SAMPLE_PLOTS -> Res.drawable.wizard_map_source_sample_plots
      WizardMapFeatureSource.IMPORT_FILE -> Res.drawable.wizard_map_source_import_file
    }
  Image(
    painter = painterResource(drawableRes),
    contentDescription = null,
    contentScale = ContentScale.Crop,
    modifier = modifier.fillMaxWidth().height(84.dp).clip(shape).border(1.dp, borderColor, shape),
  )
}
