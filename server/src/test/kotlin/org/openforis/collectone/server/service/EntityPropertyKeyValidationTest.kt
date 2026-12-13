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
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.GetEntityRequest
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.server.app.loadSeed
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.CallerElement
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

  @Test
  fun entityStoredWithLegacyKeys_acceptsPatchesOfOtherKeysAndDeletesOfTheLegacyOnes() = devTest {
    val original = loadSeed(null)
    val holder = original.surveys.first { it.entities.isNotEmpty() }
    val value = TypedValue(string_value = "value")
    val legacy =
      holder.entities.first().let {
        it.copy(properties = it.properties + mapOf("geometry" to value, "Washing Station" to value))
      }
    val seed =
      original.copy(
        surveys =
          original.surveys.map { survey ->
            if (survey === holder) survey.copy(entities = listOf(legacy) + survey.entities.drop(1))
            else survey
          }
      )
    val backend = CollectOneBackend(InMemoryDataStore(seed))
    fun mutation(seq: Long, upsert: EntityRecord?, delete: EntityRecord?) =
      MutateDataRequest(
        survey_id = legacy.survey_id,
        mutations =
          listOf(
            DataMutation(
              mutation_id = "legacy-$seq",
              client_id = "test-client",
              client_seq = seq,
              entity_mutation =
                EntityMutation(
                  entity_id = legacy.entity_id,
                  dataset_id = legacy.dataset_id,
                  upsert = upsert,
                  delete = delete,
                ),
            )
          ),
      )

    // A patch that doesn't name the legacy keys leaves them as they are.
    val patched =
      backend
        .MutateData(mutation(1L, EntityRecord(properties = mapOf("status" to value)), null))
        .results
        .single()
        .entity
    assertEquals(value, patched?.properties?.get("Washing Station"))
    assertEquals(value, patched?.properties?.get("geometry"))

    // The patch a client sends when a form submission updates such an entity.
    val cleaned =
      backend
        .MutateData(
          mutation(
            2L,
            EntityRecord(properties = mapOf("land_use" to value)),
            EntityRecord(properties = mapOf("geometry" to TypedValue())),
          )
        )
        .results
        .single()
        .entity
    assertEquals(false, cleaned?.properties?.containsKey("geometry"))
    assertEquals(value, cleaned?.properties?.get("land_use"))
    assertEquals(value, cleaned?.properties?.get("Washing Station"))
  }

  @Test
  fun wholeRecordUpsert_carryingUnchangedLegacyKeys_isAccepted() = runTest {
    val (backend, legacy) = backendWithLegacyEntity()

    // What a client sends when a field it can't patch changes, here the dataset.
    val moved =
      asCaller(backend, AuthorizationTest.FIELD_LEAD) {
        backend
          .MutateData(wholeUpsert(1L, legacy, legacy.copy(dataset_id = OTHER_DATASET)))
          .results
          .single()
          .entity
      }

    assertEquals(OTHER_DATASET, moved?.dataset_id)
    assertEquals(STORED_VALUE, moved?.properties?.get(LEGACY_KEY))
    assertEquals(legacy.properties, moved?.properties)
  }

  @Test
  fun sparsePatch_carryingAnUnchangedLegacyKey_isAccepted() = runTest {
    val (backend, legacy) = backendWithLegacyEntity()

    val patched =
      asCaller(backend, AuthorizationTest.COLLECTOR) {
        backend
          .MutateData(
            patch(1L, legacy, mapOf(LEGACY_KEY to STORED_VALUE, "status" to CHANGED_VALUE))
          )
          .results
          .single()
          .entity
      }

    assertEquals(STORED_VALUE, patched?.properties?.get(LEGACY_KEY))
    assertEquals(CHANGED_VALUE, patched?.properties?.get("status"))
  }

  @Test
  fun wholeRecordUpsert_addingAnInvalidKey_isRefused_andNamesOnlyThatKey() = runTest {
    val (backend, legacy) = backendWithLegacyEntity()
    val added = legacy.copy(properties = legacy.properties + ("Farmer / Owner" to STORED_VALUE))

    val error =
      assertFailsWith<StatusException> {
        asCaller(backend, AuthorizationTest.FIELD_LEAD) {
          backend.MutateData(wholeUpsert(1L, legacy, added))
        }
      }

    assertEquals(Status.Code.INVALID_ARGUMENT, error.status.code)
    val description = error.status.description.orEmpty()
    assertTrue("Farmer / Owner" in description, description)
    assertFalse(LEGACY_KEY in description, description)
    assertEquals(legacy.revision, storedEntity(backend, legacy)?.revision)
  }

  @Test
  fun aNewValueOfAStoredLegacyKey_isAccepted_inWholeRecordUpsertsAndPatches() = runTest {
    val (backend, legacy) = backendWithLegacyEntity()
    val changed = legacy.copy(properties = legacy.properties + (LEGACY_KEY to CHANGED_VALUE))

    // The survey editor writes an edited cell of a legacy column back under the stored key.
    val upserted =
      asCaller(backend, AuthorizationTest.FIELD_LEAD) {
        backend.MutateData(wholeUpsert(1L, legacy, changed)).results.single().entity
      }
    val patched =
      asCaller(backend, AuthorizationTest.COLLECTOR) {
        backend
          .MutateData(patch(2L, legacy, mapOf(LEGACY_KEY to STORED_VALUE)))
          .results
          .single()
          .entity
      }

    assertEquals(CHANGED_VALUE, upserted?.properties?.get(LEGACY_KEY))
    assertEquals(STORED_VALUE, patched?.properties?.get(LEGACY_KEY))
    assertEquals(legacy.properties.keys, patched?.properties?.keys)
  }

  @Test
  fun aLegacyKeyOfAnotherEntity_isRefused_onAnEntityThatDoesNotStoreIt() = runTest {
    val (backend, legacy) = backendWithLegacyEntity()
    val other =
      loadSeed(null)
        .surveys
        .first { it.survey?.survey_id == AuthorizationTest.KENYA }
        .entities
        .first { !it.is_deleted && it.entity_id != legacy.entity_id }

    val patchError =
      assertFailsWith<StatusException> {
        asCaller(backend, AuthorizationTest.FIELD_LEAD) {
          backend.MutateData(patch(1L, other, mapOf(LEGACY_KEY to STORED_VALUE)))
        }
      }
    val upsertError =
      assertFailsWith<StatusException> {
        asCaller(backend, AuthorizationTest.FIELD_LEAD) {
          backend.MutateData(
            wholeUpsert(
              2L,
              other,
              other.copy(properties = other.properties + (LEGACY_KEY to STORED_VALUE)),
            )
          )
        }
      }

    assertEquals(Status.Code.INVALID_ARGUMENT, patchError.status.code)
    assertEquals(Status.Code.INVALID_ARGUMENT, upsertError.status.code)
    assertEquals(false, storedEntity(backend, other)?.properties?.containsKey(LEGACY_KEY))
  }

  @Test
  fun wholeRecordUpsert_carryingTheStoredGeometryKey_isRefused() = runTest {
    val (backend, legacy) =
      backendWithLegacyEntity(mapOf(LEGACY_KEY to STORED_VALUE, "geometry" to STORED_VALUE))

    val error =
      assertFailsWith<StatusException> {
        asCaller(backend, AuthorizationTest.FIELD_LEAD) {
          backend.MutateData(wholeUpsert(1L, legacy, legacy.copy(dataset_id = OTHER_DATASET)))
        }
      }

    assertEquals(Status.Code.INVALID_ARGUMENT, error.status.code)
    val description = error.status.description.orEmpty()
    assertTrue("geometry" in description, description)
    assertFalse(LEGACY_KEY in description, description)
  }

  @Test
  fun aLegacyKeyDeletedEarlierInTheRequest_isRefusedWhenALaterMutationWritesItAgain() = runTest {
    val (backend, legacy) = backendWithLegacyEntity()
    val delete =
      DataMutation(
        mutation_id = "legacy-delete",
        client_id = CLIENT_ID,
        client_seq = 1L,
        entity_mutation =
          EntityMutation(
            entity_id = legacy.entity_id,
            dataset_id = legacy.dataset_id,
            delete = EntityRecord(properties = mapOf(LEGACY_KEY to TypedValue())),
          ),
      )
    val rewrite = patch(2L, legacy, mapOf(LEGACY_KEY to STORED_VALUE)).mutations.single()

    val error =
      assertFailsWith<StatusException> {
        asCaller(backend, AuthorizationTest.FIELD_LEAD) {
          backend.MutateData(
            MutateDataRequest(survey_id = legacy.survey_id, mutations = listOf(delete, rewrite))
          )
        }
      }

    assertEquals(Status.Code.INVALID_ARGUMENT, error.status.code)
    // The request is one transaction: the delete isn't applied either.
    assertEquals(STORED_VALUE, storedEntity(backend, legacy)?.properties?.get(LEGACY_KEY))
  }

  @Test
  fun creatingAnEntity_withAnInvalidKey_isRefused() = runTest {
    val (backend, legacy) = backendWithLegacyEntity()
    val newId = testId("new-entity-with-label-key")
    val create =
      MutateDataRequest(
        survey_id = legacy.survey_id,
        mutations =
          listOf(
            DataMutation(
              mutation_id = "create-invalid",
              client_id = CLIENT_ID,
              client_seq = 1L,
              entity_mutation =
                EntityMutation(
                  entity_id = newId,
                  dataset_id = legacy.dataset_id,
                  upsert =
                    EntityRecord(
                      entity_id = newId,
                      dataset_id = legacy.dataset_id,
                      label = "New",
                      // The key and value another entity of the survey already stores.
                      properties = mapOf(LEGACY_KEY to STORED_VALUE),
                    ),
                ),
            )
          ),
      )

    for (caller in listOf(AuthorizationTest.COLLECTOR, AuthorizationTest.FIELD_LEAD)) {
      val error =
        assertFailsWith<StatusException> {
          asCaller(backend, caller) { backend.MutateData(create) }
        }
      assertEquals(Status.Code.INVALID_ARGUMENT, error.status.code)
    }
  }

  private suspend fun <T> asCaller(
    backend: CollectOneBackend,
    caller: Caller,
    block: suspend () -> T,
  ): T =
    withContext(CallerElement(caller)) {
      backend.registerCaller(caller)
      block()
    }

  private suspend fun storedEntity(backend: CollectOneBackend, entity: EntityRecord) =
    asCaller(backend, AuthorizationTest.FIELD_LEAD) {
      backend
        .GetEntity(GetEntityRequest(survey_id = entity.survey_id, entity_id = entity.entity_id))
        .entity
    }

  /**
   * A backend whose first entity of the Kenya survey also stores [legacyProperties], as written
   * before the server checked property keys, and that entity.
   */
  private fun backendWithLegacyEntity(
    legacyProperties: Map<String, TypedValue> = mapOf(LEGACY_KEY to STORED_VALUE)
  ): Pair<CollectOneBackend, EntityRecord> {
    val original = loadSeed(null)
    val holder = original.surveys.first { it.survey?.survey_id == AuthorizationTest.KENYA }
    val legacy =
      holder.entities
        .first { !it.is_deleted && !it.is_field_created }
        .let { it.copy(properties = it.properties + legacyProperties) }
    val seed =
      original.copy(
        surveys =
          original.surveys.map { survey ->
            if (survey === holder) {
              survey.copy(
                entities =
                  survey.entities.map { if (it.entity_id == legacy.entity_id) legacy else it }
              )
            } else {
              survey
            }
          }
      )
    return CollectOneBackend(InMemoryDataStore(seed)) to legacy
  }

  /** The whole-record upsert that replaces [stored] with [replacement]. */
  private fun wholeUpsert(seq: Long, stored: EntityRecord, replacement: EntityRecord) =
    MutateDataRequest(
      survey_id = stored.survey_id,
      mutations =
        listOf(
          DataMutation(
            mutation_id = "legacy-upsert-$seq",
            client_id = CLIENT_ID,
            client_seq = seq,
            entity_mutation =
              EntityMutation(
                entity_id = stored.entity_id,
                dataset_id = replacement.dataset_id,
                base_revision = stored.revision,
                upsert = replacement,
              ),
          )
        ),
    )

  /** A sparse patch that writes [properties] to [stored]. */
  private fun patch(seq: Long, stored: EntityRecord, properties: Map<String, TypedValue>) =
    MutateDataRequest(
      survey_id = stored.survey_id,
      mutations =
        listOf(
          DataMutation(
            mutation_id = "legacy-patch-$seq",
            client_id = CLIENT_ID,
            client_seq = seq,
            entity_mutation =
              EntityMutation(
                entity_id = stored.entity_id,
                dataset_id = stored.dataset_id,
                upsert = EntityRecord(properties = properties),
              ),
          )
        ),
    )

  private companion object {
    const val CLIENT_ID = "legacy-keys-client"
    const val LEGACY_KEY = "Washing Station"
    const val OTHER_DATASET = "other-dataset"
    val STORED_VALUE = TypedValue(string_value = "Gikanda")
    val CHANGED_VALUE = TypedValue(string_value = "Karatina")
  }
}
