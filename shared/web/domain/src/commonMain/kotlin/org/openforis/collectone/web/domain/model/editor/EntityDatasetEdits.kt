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
package org.openforis.collectone.web.domain.model.editor

import kotlin.random.Random
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityProperty
import org.openforis.collectone.app.domain.model.editor.EntityRow
import org.openforis.collectone.app.domain.model.editor.FormDatasetLinks
import org.openforis.collectone.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.map.LatLng

/**
 * This dataset with one more property, labelled [label] and named `property` (numbered when that
 * name is taken).
 */
fun EntityDataset.withNewProperty(label: String): EntityDataset {
  val name = FormDatasetLinks.uniqueId("property", properties.map { it.name })
  return copy(properties = properties + EntityProperty(name, label))
}

/**
 * This dataset without the property at [index] and without its values. If the property was the key
 * or the label property, the first remaining property takes that role. An [index] out of range
 * changes nothing.
 */
fun EntityDataset.withoutProperty(index: Int): EntityDataset {
  val removed = properties.getOrNull(index) ?: return this
  val remaining = properties.filterIndexed { i, _ -> i != index }
  return copy(
    properties = remaining,
    keyProperty =
      if (keyProperty == removed.name) remaining.firstOrNull()?.name.orEmpty() else keyProperty,
    labelProperty =
      if (labelProperty == removed.name) remaining.firstOrNull()?.name.orEmpty() else labelProperty,
    rows = rows.map { it.copy(values = it.values - removed.name) },
  )
}

/**
 * Properties an organizer can pick as this dataset's label: its own, then [extra] ones not in its
 * schema yet. A key holding readable codes (`plot_id`) can label; the property standing for entity
 * UUIDs ([FormDatasetLinks.entityIdProperty], given the Form [linkedForm] that adds to this
 * dataset, if any) is left out.
 */
fun EntityDataset.labelPropertyOptions(
  extra: List<EntityProperty> = emptyList(),
  linkedForm: EditorForm? = null,
): List<EntityProperty> {
  val entityId = FormDatasetLinks.entityIdProperty(this, linkedForm)
  return (properties + extra).distinctBy { it.name }.filter { it.name != entityId }
}

/**
 * This dataset labeled by [property], which joins the schema if it isn't in it yet. The property
 * standing for entity UUIDs ([FormDatasetLinks.entityIdProperty]) can't label, so that changes
 * nothing.
 */
fun EntityDataset.withLabelProperty(
  property: EntityProperty,
  linkedForm: EditorForm? = null,
): EntityDataset {
  if (property.name == FormDatasetLinks.entityIdProperty(this, linkedForm)) return this
  val updated =
    if (properties.any { it.name == property.name }) properties else properties + property
  return copy(properties = updated, labelProperty = property.name)
}

/**
 * This dataset with a new row [rowKey] whose key property holds a generated value unique in the
 * dataset. In a Map layer the row gets [geometry], or a default shape around [at]; Data table rows
 * have no geometry.
 */
fun EntityDataset.withNewRow(rowKey: String, at: LatLng?, geometry: List<LatLng>?): EntityDataset {
  val keyValue =
    FormDatasetLinks.uniqueId(
      "${id.take(3).uppercase()}-${rows.size + 1}",
      rows.map { it.values[keyProperty].orEmpty() },
    )
  val shape =
    if (kind == DatasetKind.MAP_LAYER) geometry ?: FormDatasetLinks.defaultGeometry(this, at)
    else emptyList()
  return copy(rows = rows + EntityRow(rowKey, mapOf(keyProperty to keyValue), shape))
}

/** This dataset with [value] as row [rowKey]'s value of [property]. */
fun EntityDataset.withCell(rowKey: String, property: String, value: String): EntityDataset =
  copy(
    rows =
      rows.map { if (it.key == rowKey) it.copy(values = it.values + (property to value)) else it }
  )

/**
 * This dataset with [geometry] as the shape of row [rowKey]. Generated layers keep their shapes:
 * their plots come from the sample design.
 */
fun EntityDataset.withRowGeometry(rowKey: String, geometry: List<LatLng>): EntityDataset =
  if (isGenerated) this
  else copy(rows = rows.map { if (it.key == rowKey) it.copy(geometry = geometry) else it })

/** This dataset without row [rowKey]. */
fun EntityDataset.withoutRow(rowKey: String): EntityDataset =
  copy(rows = rows.filterNot { it.key == rowKey })

/**
 * This generated layer with its sample design replaced by [transform] of it. A grid spacing changed
 * without changing whether it follows the area's size is a spacing set by hand, which stops
 * following the area. A dataset without a sample design is returned as it is.
 */
fun EntityDataset.withSampleDesign(
  transform: (SampleDesignConfig) -> SampleDesignConfig
): EntityDataset {
  val config = generator ?: return this
  val next = transform(config)
  val manualSpacing =
    next.gridSpacingM != config.gridSpacingM && next.gridSpacingAuto == config.gridSpacingAuto
  return copy(generator = if (manualSpacing) next.copy(gridSpacingAuto = false) else next)
}

/** This sample design with a new seed drawn from [random], so its random plots are drawn anew. */
fun SampleDesignConfig.withNewSeed(random: Random = Random): SampleDesignConfig =
  copy(seed = random.nextLong(1, 1_000_000))

/**
 * This layer holding the plots of [generated], the result of generating its sample: its rows,
 * geometry type, and the record of the run. The layer keeps its own design, or takes [design] when
 * it has none.
 */
fun EntityDataset.withGeneratedPlots(
  generated: EntityDataset,
  design: SampleDesignConfig,
): EntityDataset =
  copy(
    rows = generated.rows,
    geometryType = generated.geometryType,
    generator = (generator ?: design).copy(lastRun = generated.generator?.lastRun),
  )
