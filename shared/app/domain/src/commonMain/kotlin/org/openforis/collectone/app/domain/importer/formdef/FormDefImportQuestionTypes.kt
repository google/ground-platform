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

import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.core.forms.model.LegacyControlType
import org.openforis.collectone.core.forms.model.legacyControlType
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldBinding

// The editor question type of an imported control or of a deleted question's bind.

internal fun FormDefImporter.deletedTypeOf(binding: FieldBinding): EditorQuestionType =
  when (binding.type) {
    DataType.DATA_TYPE_INT32,
    DataType.DATA_TYPE_INT64,
    DataType.DATA_TYPE_DOUBLE -> EditorQuestionType.NUMBER
    DataType.DATA_TYPE_DATE,
    DataType.DATA_TYPE_TIME,
    DataType.DATA_TYPE_DATETIME -> EditorQuestionType.DATE
    DataType.DATA_TYPE_GEOPOINT -> EditorQuestionType.LOCATION
    DataType.DATA_TYPE_GEOTRACE -> EditorQuestionType.LINE
    DataType.DATA_TYPE_GEOSHAPE -> EditorQuestionType.POLYGON
    DataType.DATA_TYPE_BINARY -> EditorQuestionType.PHOTO
    DataType.DATA_TYPE_SELECT_ONE,
    DataType.DATA_TYPE_BOOLEAN -> EditorQuestionType.SELECT_ONE
    DataType.DATA_TYPE_SELECT_MULTIPLE -> EditorQuestionType.SELECT_MULTIPLE
    else -> if (binding.read_only) EditorQuestionType.NOTE else EditorQuestionType.TEXT
  }

internal fun FormDefImporter.typeOf(
  control: ControlDef,
  binding: FieldBinding?,
  appearance: List<String>,
  label: String,
): EditorQuestionType {
  val dataType = binding?.type ?: DataType.DATA_TYPE_UNSPECIFIED
  legacyTypeOf(control, label)?.let {
    return it
  }
  return when (control.type) {
    ControlType.CONTROL_TYPE_SELECT_ONE -> EditorQuestionType.SELECT_ONE
    ControlType.CONTROL_TYPE_SELECT_MULTIPLE -> EditorQuestionType.SELECT_MULTIPLE
    ControlType.CONTROL_TYPE_UPLOAD -> EditorQuestionType.PHOTO
    ControlType.CONTROL_TYPE_TRIGGER -> {
      notes += "\"$label\" is an acknowledgement; imported as Select one."
      EditorQuestionType.SELECT_ONE
    }
    else ->
      when (dataType) {
        DataType.DATA_TYPE_INT32,
        DataType.DATA_TYPE_INT64,
        DataType.DATA_TYPE_DOUBLE -> EditorQuestionType.NUMBER
        DataType.DATA_TYPE_DATE -> EditorQuestionType.DATE
        DataType.DATA_TYPE_TIME,
        DataType.DATA_TYPE_DATETIME -> {
          notes += "\"$label\" asks for a time; imported as Date."
          EditorQuestionType.DATE
        }
        DataType.DATA_TYPE_GEOPOINT -> EditorQuestionType.LOCATION
        DataType.DATA_TYPE_GEOTRACE -> EditorQuestionType.LINE
        DataType.DATA_TYPE_GEOSHAPE -> EditorQuestionType.POLYGON
        DataType.DATA_TYPE_BINARY -> EditorQuestionType.PHOTO
        DataType.DATA_TYPE_BOOLEAN -> {
          notes += "\"$label\" is a yes / no value; imported as Select one."
          EditorQuestionType.SELECT_ONE
        }
        DataType.DATA_TYPE_SELECT_ONE -> EditorQuestionType.SELECT_ONE
        DataType.DATA_TYPE_SELECT_MULTIPLE -> EditorQuestionType.SELECT_MULTIPLE
        else ->
          when {
            binding?.read_only == true -> EditorQuestionType.NOTE
            EditorQuestionType.LONG_TEXT.appearance in appearance -> EditorQuestionType.LONG_TEXT
            else -> EditorQuestionType.TEXT
          }
      }
  }
}

/**
 * The closest editor type of a question saved with a type that was removed since (see
 * [legacyControlType]), reported in [FormDefImporter.notes]; `null` for any other question.
 */
private fun FormDefImporter.legacyTypeOf(control: ControlDef, label: String): EditorQuestionType? =
  when (control.legacyControlType()) {
    LegacyControlType.RANGE -> {
      notes += "\"$label\" is a range slider, which isn't supported; imported as a number."
      EditorQuestionType.NUMBER
    }
    LegacyControlType.RANK -> {
      notes += "\"$label\" ranks its choices, which isn't supported; imported as Select multiple."
      EditorQuestionType.SELECT_MULTIPLE
    }
    LegacyControlType.FILE -> {
      notes +=
        "\"$label\" uploads \"${control.media_type}\", which isn't supported; imported as Photo."
      EditorQuestionType.PHOTO
    }
    null -> null
  }
