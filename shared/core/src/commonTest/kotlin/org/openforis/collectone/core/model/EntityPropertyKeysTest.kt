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
package org.openforis.collectone.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.forms.TypedValue

class EntityPropertyKeysTest {
  @Test
  fun isValid_acceptsXFormsSafeNames() {
    for (key in listOf("land_use", "CamelCase", "_leading", "marker-color", "whisp.risk", "a1")) {
      assertTrue(EntityPropertyKeys.isValid(key), key)
    }
  }

  @Test
  fun isValid_refusesLabelsEmptyKeysAndTheReservedGeometryName() {
    for (key in
      listOf("Washing Station", "Cherry delivered (kg)", "1st", "-dash", "", "geometry")) {
      assertFalse(EntityPropertyKeys.isValid(key), key)
    }
  }

  @Test
  fun withoutReservedKeys_dropsOnlyTheGeometryPropertyOfAnUpsert() {
    val value = TypedValue(string_value = "v")
    val mutation =
      EntityMutation(
        entity_id = "e1",
        upsert = EntityRecord(properties = mapOf("geometry" to value, "land_use" to value)),
        delete = EntityRecord(properties = mapOf("geometry" to TypedValue())),
      )

    val cleaned = EntityPropertyKeys.withoutReservedKeys(mutation)

    assertEquals(mapOf("land_use" to value), cleaned.upsert?.properties)
    assertEquals(mutation.delete, cleaned.delete)
    assertEquals("e1", cleaned.entity_id)
  }

  @Test
  fun withoutReservedKeys_leavesOtherMutationsAsTheyAre() {
    val patch =
      EntityMutation(
        upsert = EntityRecord(properties = mapOf("land_use" to TypedValue(string_value = "v")))
      )
    val removal = EntityMutation(upsert = EntityRecord(is_deleted = true))

    assertSame(patch, EntityPropertyKeys.withoutReservedKeys(patch))
    assertSame(removal, EntityPropertyKeys.withoutReservedKeys(removal))
  }
}
