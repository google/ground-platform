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
package org.openforis.collectone.v2.app.ui.datacollection.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.FormPreviewItem
import org.openforis.collectone.v2.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.v2.app.resources.Res
import org.openforis.collectone.v2.app.resources.app_required
import org.openforis.collectone.v2.app.resources.app_select_target_with_dataset
import org.openforis.collectone.v2.app.resources.app_standalone_field_log_with_location
import org.openforis.collectone.v2.app.resources.app_target_type_fallback
import org.openforis.collectone.v2.app.ui.common.appendGeoId
import org.openforis.collectone.v2.app.ui.common.geoIdInlineContent
import org.openforis.collectone.v2.app.ui.common.geoIdPendingSyncDescription
import org.openforis.collectone.v2.app.ui.text.targetTypeText

/**
 * One line naming what the open form collects data for: the target map feature and its GeoID, the
 * collector's location for a form without a target, or a prompt to pick the target. Drawn in the
 * form banner's subtitle, whose text style and color it inherits.
 */
@Composable
internal fun FormTargetContext(
  entity: GeospatialEntityItem?,
  form: FormPreviewItem?,
  userGpsCoordinatesLabel: String,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Icon(
      imageVector = Icons.Outlined.LocationOn,
      contentDescription = null,
      modifier = Modifier.size(14.dp),
    )
    Text(
      text =
        buildAnnotatedString {
          if (entity != null) {
            append("${entity.label} • ")
            appendGeoId(entity, geoIdPendingSyncDescription())
          } else if (form != null && !form.requiresEntity) {
            if (userGpsCoordinatesLabel.isNotBlank()) {
              append(
                stringResource(
                  Res.string.app_standalone_field_log_with_location,
                  userGpsCoordinatesLabel,
                )
              )
            } else {
              append(form.title)
            }
          } else {
            append(
              stringResource(
                Res.string.app_select_target_with_dataset,
                form?.targetTypeText?.resolve()
                  ?: stringResource(Res.string.app_target_type_fallback),
                form?.targetDatasetName ?: stringResource(Res.string.app_required),
              )
            )
          }
        },
      inlineContent = geoIdInlineContent(tint = LocalContentColor.current),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
