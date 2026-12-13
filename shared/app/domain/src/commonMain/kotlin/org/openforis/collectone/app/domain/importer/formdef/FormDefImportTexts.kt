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
import org.openforis.collectone.app.domain.importer.ImportXPath.JR_ITEXT
import org.openforis.collectone.app.domain.importer.ImportXPath.unquote
import org.openforis.collectone.app.domain.model.editor.EditorChoice
import org.openforis.collectone.app.domain.model.editor.EditorChoiceImage
import org.openforis.collectone.core.forms.media.ChoiceImages
import org.openforis.collectone.proto.forms.ItemsetDef
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.RecordNode

// Labels, their translations, and choice lists of a Form being imported, read from its itext and
// secondary instances.

internal fun FormDefImporter.choicesFromInstance(
  itemset: ItemsetDef,
  parentColumn: String? = null,
): List<EditorChoice> {
  val rows = instances[itemset.instance_id]?.rows.orEmpty()
  if (rows.isEmpty()) return emptyList()
  val valueTag = itemset.value_ref.trim().ifEmpty { "name" }
  val rawLabelRef = itemset.label_ref.trim().ifEmpty { "label" }
  val itextColumn = JR_ITEXT.matchEntire(rawLabelRef)?.let { unquote(it.groupValues[1]) }
  val labelTag = itextColumn ?: rawLabelRef
  return rows.mapNotNull { row ->
    choiceFromRow(row, valueTag, itextColumn, labelTag, parentColumn)
  }
}

private fun FormDefImporter.choiceFromRow(
  row: RecordNode,
  valueTag: String,
  itextColumn: String?,
  labelTag: String,
  parentColumn: String?,
): EditorChoice? {
  val value = rowField(row, valueTag) ?: rowField(row, "name") ?: return null
  val itextId = rowField(row, itextColumn ?: "itextId")
  val label = resolveChoiceLabel(row, value, itextColumn, labelTag, itextId)
  val imageUri = itextId?.let { mediaByTextId[it]?.image_uri }?.takeIf { it.isNotBlank() }
  val inlineImageUri = rowField(row, EditorXFormsGenerator.CHOICE_IMAGE_COLUMN)
  val choiceImage =
    (ChoiceImages.lookup(inlineImageUri) ?: ChoiceImages.lookup(imageUri))?.let { media ->
      EditorChoiceImage(mimeType = media.mimeType, base64 = media.base64)
    }
  val parentVal =
    parentColumn?.let { rowField(row, it) }
      ?: rowField(row, "parent_value")
      ?: rowField(row, "parent")
      ?: ""
  return EditorChoice(
    value = value,
    label = label,
    colorHex = rowField(row, EditorXFormsGenerator.CHOICE_COLOR_COLUMN),
    image = choiceImage,
    code =
      rowField(row, EditorXFormsGenerator.CHOICE_CODE_COLUMN)
        ?: rowField(row, EditorXFormsGenerator.LEGACY_CHOICE_CODE_COLUMN),
    labelTranslations = translationsForTextId(itextId),
    parentValue = parentVal,
  )
}

private fun FormDefImporter.resolveChoiceLabel(
  row: RecordNode,
  value: String,
  itextColumn: String?,
  labelTag: String,
  itextId: String?,
): String =
  if (itextColumn != null) {
    itextId?.let { strings[it] ?: it } ?: rowField(row, "label") ?: value
  } else {
    rowField(row, labelTag) ?: rowField(row, "label") ?: itextId?.let { strings[it] } ?: value
  }

internal fun FormDefImporter.rowField(row: RecordNode, name: String): String? =
  row.fields[name]?.scalar_value?.string_value?.trim()?.takeIf { it.isNotEmpty() }

internal fun FormDefImporter.text(label: LabelDef?): String? {
  if (label == null) return null
  val direct = label.text.trim()
  if (direct.isNotEmpty()) return direct
  return label.text_id.takeIf { it.isNotEmpty() }?.let { strings[it] }?.trim()?.ifEmpty { null }
}

internal fun FormDefImporter.translations(label: LabelDef?): Map<String, String> =
  translationsForTextId(label?.text_id)

internal fun FormDefImporter.translationsForTextId(textId: String?): Map<String, String> {
  val id = textId?.trim()?.takeIf { it.isNotEmpty() } ?: return emptyMap()
  if (nonDefaultLanguages.isEmpty()) return emptyMap()
  return buildMap {
    nonDefaultLanguages.forEach { lang ->
      val translated = lang.strings[id]?.value_?.trim()?.takeIf { it.isNotEmpty() }
      if (translated != null) {
        val tag = normalizeLanguageTag(lang.language)
        if (tag.isNotEmpty() && tag !in this) {
          put(tag, translated)
        }
      }
    }
  }
}

internal fun FormDefImporter.normalizeLanguageTag(raw: String): String {
  val trimmed = raw.trim()
  val match = FormDefImporter.PARENTHESIZED_LANG_CODE.matchEntire(trimmed)
  return match?.groupValues?.get(1) ?: trimmed
}
