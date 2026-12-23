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
package org.openforis.collectone.core.forms.model

import com.squareup.wire.ProtoAdapter
import com.squareup.wire.ProtoReader
import okio.Buffer
import org.openforis.collectone.core.forms.media.MediaCapture
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType

// Forms saved before the range, rank and file upload question types were removed still carry such
// questions. The removed `CONTROL_RANGE` (4) and `CONTROL_RANK` (7) values of `ControlDef.type` (2)
// decode as an unknown field of the control, whose type then reads as unspecified; a file upload
// (and the audio and video uploads removed earlier) is a `CONTROL_TYPE_UPLOAD` whose `media_type`
// isn't
// an image type. This tells them apart, so that the form runner can skip them and the editor can
// open them as the closest type it has.

/** A question type that was removed, of a question saved before. */
public enum class LegacyControlType {
  /** A numeric slider between two bounds. */
  RANGE,

  /** An ordering of the question's choices. */
  RANK,

  /** An upload of anything other than a photo: a document, audio, video, or any file. */
  FILE,
}

/** The removed type this question was saved with, or `null` when its type is still supported. */
public fun ControlDef.legacyControlType(): LegacyControlType? =
  when (type) {
    ControlType.CONTROL_TYPE_UPLOAD ->
      LegacyControlType.FILE.takeIf { MediaCapture.resolveSpec(this, binding = null) == null }
    ControlType.CONTROL_TYPE_UNSPECIFIED ->
      when (removedTypeValue()) {
        CONTROL_RANGE_VALUE -> LegacyControlType.RANGE
        CONTROL_RANK_VALUE -> LegacyControlType.RANK
        else -> null
      }
    else -> null
  }

/** The last value of the `type` field that no `ControlType` matched, or `null` without one. */
private fun ControlDef.removedTypeValue(): Int? {
  if (unknownFields.size == 0) return null
  var value: Int? = null
  val reader = ProtoReader(Buffer().write(unknownFields))
  reader.forEachTag { tag ->
    if (tag == TYPE_TAG) value = ProtoAdapter.INT32.decode(reader) else reader.readUnknownField(tag)
  }
  return value
}

private const val TYPE_TAG = 2
private const val CONTROL_RANGE_VALUE = 4
private const val CONTROL_RANK_VALUE = 7
