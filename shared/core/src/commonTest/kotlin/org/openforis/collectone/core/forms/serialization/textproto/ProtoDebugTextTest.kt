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
 */ package org.openforis.collectone.core.forms.serialization.textproto

import com.google.type.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.userdata.PendingMutationRecord
import org.openforis.collectone.proto.userdata.SyncTokensRecord

class ProtoDebugTextTest {
  @Test
  fun aStoredRecord_isWrittenFieldByFieldByName() {
    val record = EntityRecord(entity_id = "plot-1", dataset_id = "plots", revision = 3)

    assertEquals(
      """
      entity_id: "plot-1"
      dataset_id: "plots"
      revision: 3
      """
        .trimIndent(),
      ProtoDebugText.format(EntityRecord.ADAPTER, record).trim(),
    )
  }

  @Test
  fun aColor_isWrittenAsItsChannels_withAlphaAsAWrapperMessage() {
    val opaque = EntityRecord(entity_id = "plot-1", color = Color(red = 0.5f, blue = 0.25f))
    val translucent = EntityRecord(color = Color(green = 1f, alpha = 0.5f))

    assertEquals(
      """
      entity_id: "plot-1"
      color {
        red: 0.5
        blue: 0.25
      }
      """
        .trimIndent(),
      ProtoDebugText.format(EntityRecord.ADAPTER, opaque).trim(),
    )
    assertEquals(
      """
      color {
        green: 1.0
        alpha {
          value: 0.5
        }
      }
      """
        .trimIndent(),
      ProtoDebugText.format(EntityRecord.ADAPTER, translucent).trim(),
    )
  }

  @Test
  fun enumsAreWrittenByName_andMapsAsEntries() {
    val mutation =
      ProtoDebugText.format(
        PendingMutationRecord.ADAPTER,
        PendingMutationRecord(
          mutation_id = "m1",
          state = PendingMutationRecord.State.STATE_RETRYING,
        ),
      )
    val tokens =
      ProtoDebugText.format(
        SyncTokensRecord.ADAPTER,
        SyncTokensRecord(entities_by_survey = mapOf("survey-1" to "token-1")),
      )

    assertEquals(true, "state: STATE_RETRYING" in mutation, mutation)
    assertEquals(true, "key: \"survey-1\"" in tokens && "value: \"token-1\"" in tokens, tokens)
  }
}
