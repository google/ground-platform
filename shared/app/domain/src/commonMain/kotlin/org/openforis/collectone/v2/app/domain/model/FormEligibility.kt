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
package org.openforis.collectone.v2.app.domain.model

// Which Forms record data about which map features. Every Form is 1:N with the features of its
// target dataset, so a feature of that dataset always accepts another submission.

/**
 * Whether a submission of this Form can be recorded for [entity]: always for a Form without a
 * target, otherwise when [entity] is in the Form's target dataset.
 */
fun FormPreviewItem.accepts(entity: GeospatialEntityItem): Boolean =
  !requiresEntity || entity.datasetId == targetDatasetId

/**
 * The map features of this Form's target dataset among [entities]; none for a Form without a
 * target.
 */
fun FormPreviewItem.targetEntities(
  entities: List<GeospatialEntityItem>
): List<GeospatialEntityItem> =
  if (requiresEntity) entities.filter { it.datasetId == targetDatasetId } else emptyList()

/**
 * The map features among [entities] the collector can pick as the target of this Form: the features
 * of its target dataset, or none when the collector may not collect data ([canCollectData] false)
 * or the Form has no target.
 */
fun FormPreviewItem.selectableEntities(
  entities: List<GeospatialEntityItem>,
  canCollectData: Boolean,
): List<GeospatialEntityItem> = targetEntities(entities).filter { canCollectData && accepts(it) }

/**
 * The Forms that record data about [entity] (they target its dataset) and are available on the
 * asking platform: the web dashboard when [onWeb], otherwise the mobile app. On the web a Form must
 * also ask which feature it is about (an entity select question), as the dashboard opens it from
 * the feature.
 */
fun List<FormPreviewItem>.recordingDataAbout(
  entity: GeospatialEntityItem,
  onWeb: Boolean,
): List<FormPreviewItem> = filter { form ->
  form.requiresEntity &&
    form.targetDatasetId == entity.datasetId &&
    if (onWeb) form.availability.includesWeb && form.hasEntitySelectQuestion
    else form.availability.includesMobile
}
