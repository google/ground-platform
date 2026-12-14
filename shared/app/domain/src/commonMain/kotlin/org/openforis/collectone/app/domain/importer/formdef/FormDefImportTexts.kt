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
package org.openforis.collectone.app.domain.importer.formdef

import org.openforis.collectone.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.app.domain.model.editor.EditorChoice
import org.openforis.collectone.app.domain.model.editor.EditorChoiceImage
import org.openforis.collectone.core.forms.media.ChoiceImages
import org.openforis.collectone.proto.forms.ItemsetDef
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.RecordNode

// Labels and choice lists of a Form being imported, read from its body and secondary instances.

internal fun FormDefImporter.choicesFromInstance(
  itemset: ItemsetDef,
  parentColumn: String? = null,
): List<EditorChoice> {
  val rows = instances[itemset.instance_id]?.rows.orEmpty()
  if (rows.isEmpty()) return emptyList()
  val valueTag = itemset.value_ref.trim().ifEmpty { "name" }
  val labelTag = itemset.label_ref.trim().ifEmpty { "label" }
  return rows.mapNotNull { row -> choiceFromRow(row, valueTag, labelTag, parentColumn) }
}

private fun FormDefImporter.choiceFromRow(
  row: RecordNode,
  valueTag: String,
  labelTag: String,
  parentColumn: String?,
): EditorChoice? {
  val value = rowField(row, valueTag) ?: rowField(row, "name") ?: return null
  val choiceImage =
    ChoiceImages.lookup(rowField(row, EditorXFormsGenerator.CHOICE_IMAGE_COLUMN))?.let { media ->
      EditorChoiceImage(mimeType = media.mimeType, base64 = media.base64)
    }
  val parentVal =
    parentColumn?.let { rowField(row, it) }
      ?: rowField(row, "parent_value")
      ?: rowField(row, "parent")
      ?: ""
  return EditorChoice(
    value = value,
    label = rowField(row, labelTag) ?: rowField(row, "label") ?: value,
    colorHex = rowField(row, EditorXFormsGenerator.CHOICE_COLOR_COLUMN),
    image = choiceImage,
    code =
      rowField(row, EditorXFormsGenerator.CHOICE_CODE_COLUMN)
        ?: rowField(row, EditorXFormsGenerator.LEGACY_CHOICE_CODE_COLUMN),
    parentValue = parentVal,
  )
}

internal fun FormDefImporter.rowField(row: RecordNode, name: String): String? =
  row.fields[name]?.scalar_value?.string_value?.trim()?.takeIf { it.isNotEmpty() }

internal fun text(label: LabelDef?): String? = label?.text?.trim()?.ifEmpty { null }
