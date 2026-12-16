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
package org.openforis.collectone.balloon

import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.GroupDef
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.PrimaryInstance
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef

private fun binding(path: String, type: DataType, required: Boolean = false) =
  FieldBinding(
    field_path = path,
    type = type,
    required_expression = if (required) "true()" else "",
  )

private fun inputComponent(
  path: String,
  label: String,
  hint: String? = null,
  appearance: String = "",
) =
  ViewComponent(
    control =
      ControlDef(
        field_ref = path,
        type = ControlType.CONTROL_TYPE_INPUT,
        appearance = appearance,
        label = LabelDef(text = label),
        hint = hint?.let { LabelDef(text = it) },
      )
  )

private fun photoUploadComponent(path: String, label: String, hint: String? = null) =
  ViewComponent(
    control =
      ControlDef(
        field_ref = path,
        type = ControlType.CONTROL_TYPE_UPLOAD,
        media_type = "image/*",
        label = LabelDef(text = label),
        hint = hint?.let { LabelDef(text = it) },
      )
  )

private fun balloonFormEntry(
  id: String,
  title: String,
  fields: List<FieldDefinition>,
  bindings: List<FieldBinding>,
  components: List<ViewComponent>,
) =
  BalloonFormEntry(
    id = id,
    title = title,
    version = "1",
    formDef =
      FormDef(
        form_id = id,
        title = title,
        version = "1",
        model =
          ModelDef(
            primary_instance =
              PrimaryInstance(record_schema = RecordSchema(name = "data", fields = fields)),
            bindings = bindings,
          ),
        view = ViewDef(components = components),
      ),
  )

internal fun sampleFormEntry(
  id: String,
  title: String,
  questionLabels: List<Pair<String, String>>,
): BalloonFormEntry =
  balloonFormEntry(
    id = id,
    title = title,
    fields =
      questionLabels.map { (fieldName, _) ->
        FieldDefinition(name = fieldName, type = DataType.DATA_TYPE_STRING)
      },
    bindings =
      questionLabels.map { (fieldName, _) ->
        binding("/data/$fieldName", DataType.DATA_TYPE_STRING)
      },
    components =
      questionLabels.map { (fieldName, label) -> inputComponent("/data/$fieldName", label) },
  )

internal fun incompatiblePhotoAndGeometryFormEntry(): BalloonFormEntry =
  balloonFormEntry(
    id = "form-earth-fallback",
    title = "Plot Verification",
    fields =
      listOf(
        FieldDefinition(name = "land_cover", type = DataType.DATA_TYPE_STRING),
        FieldDefinition(name = "canopy_photo", type = DataType.DATA_TYPE_BINARY),
        FieldDefinition(name = "parcel_boundary", type = DataType.DATA_TYPE_GEOSHAPE),
      ),
    bindings =
      listOf(
        binding("/data/land_cover", DataType.DATA_TYPE_STRING, required = true),
        binding("/data/canopy_photo", DataType.DATA_TYPE_BINARY, required = true),
        binding("/data/parcel_boundary", DataType.DATA_TYPE_GEOSHAPE, required = true),
      ),
    components =
      listOf(
        inputComponent("/data/land_cover", "Dominant land cover"),
        photoUploadComponent("/data/canopy_photo", "Canopy photo", "Face north from plot center"),
        inputComponent(
          path = "/data/parcel_boundary",
          label = "Parcel boundary",
          hint = "Trace the outer boundary",
          appearance = "placement-map",
        ),
      ),
  )

internal fun waterQualityWithHiddenEntityRefFormEntry(): BalloonFormEntry =
  balloonFormEntry(
    id = "form-earth-numbers",
    title = "Water Quality Check",
    fields =
      listOf(
        FieldDefinition(name = "entity_id", type = DataType.DATA_TYPE_STRING),
        FieldDefinition(name = "water_ph", type = DataType.DATA_TYPE_STRING),
        FieldDefinition(name = "turbidity", type = DataType.DATA_TYPE_STRING),
      ),
    bindings =
      listOf(
        binding("/data/entity_id", DataType.DATA_TYPE_STRING),
        binding("/data/water_ph", DataType.DATA_TYPE_STRING),
        binding("/data/turbidity", DataType.DATA_TYPE_STRING),
      ),
    components =
      listOf(
        inputComponent("/data/entity_id", "Target station", appearance = "map-select"),
        inputComponent("/data/water_ph", "Water pH reading"),
        inputComponent("/data/turbidity", "Turbidity (NTU)"),
      ),
  )

internal fun tabTraversalFormEntry(): BalloonFormEntry =
  balloonFormEntry(
    id = "form-earth-tab",
    title = "Plot Tab Order Check",
    fields =
      listOf(
        FieldDefinition(name = "observer", type = DataType.DATA_TYPE_STRING),
        FieldDefinition(
          name = "site",
          type = DataType.DATA_TYPE_MESSAGE,
          fields = listOf(FieldDefinition(name = "canopy_pct", type = DataType.DATA_TYPE_INT32)),
        ),
        FieldDefinition(name = "canopy_photo", type = DataType.DATA_TYPE_BINARY),
        FieldDefinition(name = "remarks", type = DataType.DATA_TYPE_STRING),
      ),
    bindings =
      listOf(
        binding("/data/observer", DataType.DATA_TYPE_STRING, required = true),
        binding("/data/site/canopy_pct", DataType.DATA_TYPE_INT32, required = true),
        binding("/data/canopy_photo", DataType.DATA_TYPE_BINARY, required = true),
        binding("/data/remarks", DataType.DATA_TYPE_STRING, required = true),
      ),
    components =
      listOf(
        inputComponent("/data/observer", "Observer name"),
        ViewComponent(
          group =
            GroupDef(
              field_ref = "/data/site",
              appearance = "field-list",
              label = LabelDef(text = "Canopy metrics"),
              components = listOf(inputComponent("/data/site/canopy_pct", "Canopy cover (%)")),
            )
        ),
        photoUploadComponent("/data/canopy_photo", "Canopy photo"),
        inputComponent("/data/remarks", "Interpreter remarks"),
      ),
  )
