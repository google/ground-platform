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

import com.squareup.wire.ProtoAdapter
import com.squareup.wire.ProtoReader
import okio.Buffer
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.ViewComponent

// Forms saved before question groups and repeats were removed still carry them: the removed
// `ViewComponent.group` (2) and `ViewComponent.repeat` (3) fields decode as unknown fields. This
// reads just enough of them for the importer to flatten their questions.

/** A group or repeat of a Form saved before they were removed. */
internal class LegacyContainer(
  val fieldRef: String,
  val label: LabelDef?,
  val isRepeat: Boolean,
  val components: List<ViewComponent>,
)

/** The group or repeat this component was saved as, or `null` when it never was one. */
internal fun ViewComponent.legacyContainer(): LegacyContainer? {
  if (unknownFields.size == 0) return null
  val reader = ProtoReader(Buffer().write(unknownFields))
  var container: LegacyContainer? = null
  val token = reader.beginMessage()
  while (true) {
    when (reader.nextTag()) {
      -1 -> break
      GROUP_TAG -> container = readContainer(reader, GROUP_COMPONENTS_TAG, isRepeat = false)
      REPEAT_TAG -> container = readContainer(reader, REPEAT_COMPONENTS_TAG, isRepeat = true)
      else -> reader.skip()
    }
  }
  reader.endMessageAndGetUnknownFields(token)
  return container
}

private fun readContainer(
  reader: ProtoReader,
  componentsTag: Int,
  isRepeat: Boolean,
): LegacyContainer {
  var fieldRef = ""
  var label: LabelDef? = null
  val components = mutableListOf<ViewComponent>()
  val token = reader.beginMessage()
  while (true) {
    when (reader.nextTag()) {
      -1 -> break
      FIELD_REF_TAG -> fieldRef = ProtoAdapter.STRING.decode(reader)
      LABEL_TAG -> label = LabelDef.ADAPTER.decode(reader)
      componentsTag -> components += ViewComponent.ADAPTER.decode(reader)
      else -> reader.skip()
    }
  }
  reader.endMessageAndGetUnknownFields(token)
  return LegacyContainer(fieldRef, label, isRepeat, components)
}

private const val GROUP_TAG = 2
private const val REPEAT_TAG = 3
private const val FIELD_REF_TAG = 1
private const val LABEL_TAG = 2
private const val GROUP_COMPONENTS_TAG = 5
private const val REPEAT_COMPONENTS_TAG = 6
