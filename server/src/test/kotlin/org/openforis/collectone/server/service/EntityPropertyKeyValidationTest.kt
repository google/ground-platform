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
package org.openforis.collectone.server.service

import io.grpc.Status
import io.grpc.StatusException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import openforis.collectone.v1.data.DataMutation
import openforis.collectone.v1.data.EntityMutation
import openforis.collectone.v1.data.EntityRecord
import openforis.collectone.v1.data.MutateDataRequest
import openforis.collectone.v1.forms.TypedValue
import org.openforis.collectone.server.app.loadSeed
import org.openforis.collectone.server.data.InMemoryDataStore

class EntityPropertyKeyValidationTest {
  @Test
  fun bundledSeedEntities_onlyHaveValidPropertyKeys() {
    val seed = loadSeed(null)
    val invalid =
      seed.surveys
        .flatMap { it.entities }
        .flatMap { entity ->
          entity.properties.keys.filterNot(DataMutationApplier::isValidPropertyKey).map { key ->
            "${entity.entity_id}: '$key'"
          }
        }
    assertTrue(invalid.isEmpty(), "Seed entities contain invalid property keys: $invalid")
  }

  @Test
  fun entityMutation_rejectsPropertyKeysWithSpacesOrPunctuation() = devTest {
    val seed = loadSeed(null)
    val backend = CollectOneBackend(InMemoryDataStore(seed))
    val target = seed.surveys.first { it.entities.isNotEmpty() }.entities.first()

    for ((index, badKey) in
      listOf("Washing Station", "Cherry delivered (kg)", "Farmer / Owner", "geometry")
        .withIndex()) {
      val error =
        assertFailsWith<StatusException> {
          backend.MutateData(
            MutateDataRequest(
              survey_id = target.survey_id,
              mutations =
                listOf(
                  DataMutation(
                    mutation_id = "bad-$index",
                    client_id = "test-client",
                    client_seq = index + 1L,
                    entity_mutation =
                      EntityMutation(
                        entity_id = target.entity_id,
                        dataset_id = target.dataset_id,
                        upsert =
                          EntityRecord(
                            properties = mapOf(badKey to TypedValue(string_value = "value"))
                          ),
                      ),
                  )
                ),
            )
          )
        }
      assertEquals(
        Status.Code.INVALID_ARGUMENT,
        error.status.code,
        "Expected INVALID_ARGUMENT for '$badKey'",
      )
    }
  }

  @Test
  fun entityMutation_acceptsValidXFormsPropertyKeys() = devTest {
    val seed = loadSeed(null)
    val backend = CollectOneBackend(InMemoryDataStore(seed))
    val target = seed.surveys.first { it.entities.isNotEmpty() }.entities.first()

    val response =
      backend.MutateData(
        MutateDataRequest(
          survey_id = target.survey_id,
          mutations =
            listOf(
              DataMutation(
                mutation_id = "ok-1",
                client_id = "test-client",
                client_seq = 1L,
                entity_mutation =
                  EntityMutation(
                    entity_id = target.entity_id,
                    dataset_id = target.dataset_id,
                    upsert =
                      EntityRecord(
                        properties =
                          mapOf(
                            "snake_case_1" to TypedValue(string_value = "a"),
                            "CamelCase" to TypedValue(string_value = "b"),
                            "marker-color" to TypedValue(string_value = "#1E8E3E"),
                            "_leading" to TypedValue(string_value = "c"),
                          )
                      ),
                  ),
              )
            ),
        )
      )

    val updated = response.results.single().entity!!
    assertEquals("a", updated.properties["snake_case_1"]?.string_value)
    assertEquals("b", updated.properties["CamelCase"]?.string_value)
    assertEquals("#1E8E3E", updated.properties["marker-color"]?.string_value)
    assertEquals("c", updated.properties["_leading"]?.string_value)
  }
}
