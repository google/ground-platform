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
package org.openforis.collectone.app.domain.usecase

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.domain.model.AnswerDisplay
import org.openforis.collectone.app.domain.model.AuthProfile
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.FormRunner
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.MeasurementUnitSystem
import org.openforis.collectone.app.domain.model.MutationOperationKind
import org.openforis.collectone.app.domain.model.MutationSyncState
import org.openforis.collectone.app.domain.model.SubmissionFieldEntry
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.odkGeometry
import org.openforis.collectone.app.domain.repository.DeviceLocationSnapshot
import org.openforis.collectone.app.domain.usecase.submission.ApplySaveToBindings
import org.openforis.collectone.app.domain.usecase.submission.BuildEntityFromSubmission
import org.openforis.collectone.app.domain.usecase.submission.RecordSubmissionMutation
import org.openforis.collectone.app.domain.usecase.submission.ResolveSubmissionTarget
import org.openforis.collectone.app.domain.usecase.submission.ResolvedSubmissionTarget
import org.openforis.collectone.app.domain.usecase.submission.SaveToBindings
import org.openforis.collectone.app.domain.usecase.submission.SubmissionCompletionOutcome
import org.openforis.collectone.app.domain.usecase.submission.SubmissionLocation
import org.openforis.collectone.app.domain.usecase.submission.SubmissionRequest
import org.openforis.collectone.app.domain.usecase.submission.SubmissionTargetMode
import org.openforis.collectone.app.domain.usecase.submission.SurveySnapshot
import org.openforis.collectone.app.domain.usecase.submission.TargetResolution
import org.openforis.collectone.core.forms.engine.FormSession
import org.openforis.collectone.core.forms.model.EntityState
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.forms.model.FormState
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer
import org.openforis.collectone.core.geo.geoid.AgStackGeoId
import org.openforis.collectone.core.model.EntityPropertyKeys
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.EntityDeclaration
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.TypedValue

class SubmissionCollaboratorsTest {
  private val formDef: FormDef = XFormsXmlSerializer.deserializeFormDef(ENTITY_REF_XFORM)
  private val savedAt = Instant.fromEpochMilliseconds(1_800_000_000_000L)
  private val collector = AuthProfile("Ana", "ana@example.org", "")
  private val saveToBindings = ApplySaveToBindings()

  @Test
  fun resolveTarget_picksFormMatchingSelectedEntityDataset() {
    val surveys =
      FakeSurveyRepository(
        forms =
          listOf(
            form(id = "trees-form", targetDatasetId = "trees"),
            form(id = "plots-form", targetDatasetId = "plots"),
          ),
        entities = listOf(entity(id = "plot-1", datasetId = "plots")),
      )
    val resolver =
      ResolveSubmissionTarget(surveys, PlainAnswerDisplay, ResolveFormDefForLaunchUseCase())

    val resolution = runNow {
      resolver.resolve(request(selectedEntityId = "plot-1", launchedWithoutEntity = false))
    }

    val resolved = assertIs<TargetResolution.Resolved>(resolution).target
    assertEquals("plots-form", resolved.form.id)
    assertEquals("plot-1", assertIs<SubmissionTargetMode.UpdateEntity>(resolved.mode).entity.id)
  }

  @Test
  fun resolveTarget_readsLegacySampleEntityRefPathFromRunner() {
    val surveys =
      FakeSurveyRepository(
        forms = listOf(form(id = "visit", targetDatasetId = "plots")),
        entities = listOf(entity(id = "plot-9", datasetId = "plots")),
      )
    val session = FormSession(formDef)
    session.updateString("/data/sample_plot_entity", "plot-9")
    val runner = fakeRunner(session)
    val resolver =
      ResolveSubmissionTarget(surveys, PlainAnswerDisplay, ResolveFormDefForLaunchUseCase())

    val resolution = runNow {
      resolver.resolve(
        request(formRunner = runner, activeFormId = "visit", launchedWithoutEntity = true)
      )
    }

    val resolved = assertIs<TargetResolution.Resolved>(resolution).target
    assertEquals("plot-9", assertIs<SubmissionTargetMode.UpdateEntity>(resolved.mode).entity.id)
  }

  @Test
  fun resolveTarget_usesFinalizedEntityStatesAndFallsBackOnValidationFailure() {
    val finalizedCreate = createState(dataset = "", entityId = "e-1")
    val stateCreate = createState(dataset = "custom_plots", entityId = "e-2")
    val session = FormSession(formDef)
    val surveys = FakeSurveyRepository(forms = listOf(form(id = "f", targetDatasetId = "")))
    val resolver =
      ResolveSubmissionTarget(surveys, PlainAnswerDisplay, ResolveFormDefForLaunchUseCase())

    val successRunner =
      object : FormRunner {
        override val formState: FormState = session.state.copy(entityStates = listOf(stateCreate))

        override fun finalizeForm(): FinalizationResult =
          FinalizationResult.Success(
            session.state.recordInstance,
            listOf(finalizedCreate),
            formState,
          )
      }
    val successMode =
      assertIs<TargetResolution.Resolved>(
          runNow { resolver.resolve(request(formRunner = successRunner, activeFormId = "f")) }
        )
        .target
        .mode
    val createdFromFinalization = assertIs<SubmissionTargetMode.CreateEntity>(successMode)
    // Blank dataset on both create declaration and form defaults to "locations".
    assertEquals("locations", createdFromFinalization.datasetId)
    assertEquals("e-1", createdFromFinalization.createState?.entityId)

    val failedRunner =
      object : FormRunner {
        override val formState: FormState = session.state.copy(entityStates = listOf(stateCreate))

        override fun finalizeForm(): FinalizationResult =
          FinalizationResult.ValidationFailure(emptyList(), formState)
      }
    val failedMode =
      assertIs<TargetResolution.Resolved>(
          runNow { resolver.resolve(request(formRunner = failedRunner, activeFormId = "f")) }
        )
        .target
        .mode
    val createdFromState = assertIs<SubmissionTargetMode.CreateEntity>(failedMode)
    assertEquals("custom_plots", createdFromState.datasetId)
    assertEquals("custom plots", createdFromState.datasetName)
  }

  @Test
  fun resolveTarget_unknownActiveFormId_returnsFormNotFound() {
    val surveys =
      FakeSurveyRepository(forms = listOf(form(id = "first-form", targetDatasetId = "")))
    val resolver =
      ResolveSubmissionTarget(surveys, PlainAnswerDisplay, ResolveFormDefForLaunchUseCase())

    val resolution = runNow { resolver.resolve(request(activeFormId = "stale-id")) }

    val failure = assertIs<TargetResolution.Failure>(resolution)
    assertEquals(SubmissionCompletionOutcome.FormNotFound("stale-id"), failure.outcome)
  }

  @Test
  fun resolveTarget_returnsFailureWhenNoEntitiesExistAndFormRequiresOne() {
    val surveys = FakeSurveyRepository(forms = listOf(form(id = "req", targetDatasetId = "plots")))
    val resolver =
      ResolveSubmissionTarget(surveys, PlainAnswerDisplay, ResolveFormDefForLaunchUseCase())

    val resolution = runNow {
      resolver.resolve(request(activeFormId = "req", launchedWithoutEntity = false))
    }

    val failure = assertIs<TargetResolution.Failure>(resolution)
    assertEquals(SubmissionCompletionOutcome.MissingRequiredEntity("req"), failure.outcome)
  }

  @Test
  fun resolveTarget_missingSelectedEntity_doesNotFallBackToFirstFeature() {
    val surveys =
      FakeSurveyRepository(
        forms = listOf(form(id = "req", targetDatasetId = "plots")),
        entities = listOf(entity(id = "plot-1", datasetId = "plots")),
      )
    val resolver =
      ResolveSubmissionTarget(surveys, PlainAnswerDisplay, ResolveFormDefForLaunchUseCase())

    val resolution = runNow {
      resolver.resolve(request(activeFormId = "req", launchedWithoutEntity = false))
    }

    val failure = assertIs<TargetResolution.Failure>(resolution)
    assertEquals(SubmissionCompletionOutcome.MissingRequiredEntity("req"), failure.outcome)
  }

  @Test
  fun applySaveToBindings_labelResolutionPrecedenceAndBulletPreservation() {
    assertEquals(
      "Parcel A • Cocoa",
      saveToBindings.resolveNewEntityLabel(
        createState = createState(label = "Parcel A • Cocoa"),
        datasetName = "Plots",
        existingEntityCount = 2,
        answersForLabel = mapOf("commodity_type" to "Coffee (Arabica)"),
      ),
    )
    assertEquals(
      "FP-42 • Coffee",
      saveToBindings.resolveNewEntityLabel(
        createState = null,
        datasetName = "Plots",
        existingEntityCount = 2,
        answersForLabel =
          mapOf(
            "farmer_parcel_code" to "FP-42",
            "producer_farm_id" to "PF-99",
            "commodity_type" to "Coffee (Arabica)",
          ),
      ),
    )
    assertEquals(
      "PF-99 • Forest",
      saveToBindings.resolveNewEntityLabel(
        createState = null,
        datasetName = "Plots",
        existingEntityCount = 2,
        answersForLabel = mapOf("producer_farm_id" to "PF-99", "land_use" to "Forest (closed)"),
      ),
    )
    assertEquals(
      "Plots #3",
      saveToBindings.resolveNewEntityLabel(
        createState = null,
        datasetName = "Plots",
        existingEntityCount = 2,
        answersForLabel = emptyMap(),
      ),
    )
  }

  @Test
  fun applySaveToBindings_extractSeparatesSaveToPropsFromAnswerFallbacks() {
    val fields =
      listOf(
        SubmissionFieldEntry("land_use", "Land use", "Forest (closed)"),
        SubmissionFieldEntry("extra_note", "Note", "shady"),
      )
    val state =
      createState(
        properties =
          mapOf(
            "status" to TypedValue(string_value = "Verified"),
            "blank" to TypedValue(string_value = "   "),
          )
      )

    val withSaveTo = saveToBindings.extract(listOf(state), fields)
    assertEquals(mapOf("status" to "Verified"), withSaveTo.properties)
    assertEquals("Forest (closed)", withSaveTo.answersForLabel["land_use"])
    assertEquals("Verified", withSaveTo.answersForLabel["status"])

    val withoutSaveTo = saveToBindings.extract(emptyList(), fields)
    assertEquals(
      mapOf("land_use" to "Forest (closed)", "extra_note" to "shady"),
      withoutSaveTo.properties,
    )
  }

  @Test
  fun applySaveToBindings_extractWritesOnlyPropertyKeysTheServerAccepts() {
    val fields =
      listOf(
        SubmissionFieldEntry("sample_point", "Location", "1.5 2.5 0 3"),
        SubmissionFieldEntry("geometry", "Shape", "1.5 2.5"),
        SubmissionFieldEntry("Farmer / Owner", "Owner", "Ana"),
        SubmissionFieldEntry("land_use", "Land use", "Forest"),
      )
    val state =
      createState(
        properties =
          mapOf(
            "geometry" to TypedValue(string_value = "1.5 2.5 0 3"),
            "land_use" to TypedValue(string_value = "Forest"),
            "Washing Station" to TypedValue(string_value = "Kiandu"),
          )
      )

    // The geometry binding is the feature's geometry, not a property.
    val withSaveTo = saveToBindings.extract(listOf(state), fields)
    assertEquals(mapOf("land_use" to "Forest"), withSaveTo.properties)
    assertEquals("1.5 2.5 0 3", withSaveTo.geometryWkt)

    // A form whose only binding is the geometry doesn't fall back to copying its answers.
    val geometryOnly =
      saveToBindings.extract(
        listOf(createState(properties = mapOf("geometry" to TypedValue(string_value = "1.5 2.5")))),
        fields,
      )
    assertEquals(emptyMap(), geometryOnly.properties)
    assertEquals("1.5 2.5", geometryOnly.geometryWkt)

    val withoutSaveTo = saveToBindings.extract(emptyList(), fields)
    assertEquals(setOf("sample_point", "land_use"), withoutSaveTo.properties.keys)
    assertEquals(null, withoutSaveTo.geometryWkt)
    assertTrue(
      (withSaveTo.properties.keys + withoutSaveTo.properties.keys).all(EntityPropertyKeys::isValid)
    )
  }

  @Test
  fun applySaveToBindings_updateRemovesAStoredGeometryPropertyAndKeepsOtherStoredKeys() {
    val existing =
      entity(id = "plot-1", datasetId = "plots")
        .copy(properties = mapOf("geometry" to "1.5 2.5", "Washing Station" to "Kiandu"))

    val updated =
      saveToBindings.applyToExisting(
        entity = existing,
        bindings =
          SaveToBindings(properties = mapOf("land_use" to "Forest"), answersForLabel = emptyMap()),
      )

    assertTrue("geometry" !in updated.properties)
    assertEquals("Kiandu", updated.properties["Washing Station"])
    assertEquals("Forest", updated.properties["land_use"])
  }

  @Test
  fun applySaveToBindings_recomputesStaleGeoIdAndPreservesGeometryOnInvalidWkt() {
    val point = odkGeometry("1.5 2.5")
    val existing =
      entity(id = "plot-1", datasetId = "plots")
        .copy(geometry = point, geoId = "stale-geo-id", areaHectares = 2.5, perimeterMeters = 600)

    val updated =
      saveToBindings.applyToExisting(
        entity = existing,
        bindings =
          SaveToBindings(
            properties = emptyMap(),
            answersForLabel = emptyMap(),
            geometryWkt = "invalid",
          ),
      )

    assertEquals(point, updated.geometry)
    // Geometry did not change, so prior measures remain untouched.
    assertEquals(2.5, updated.measures.areaHectares)
    assertEquals(600, updated.measures.perimeterMeters)
    // Stale geoId does not match the existing geometry, so it is recomputed.
    assertNotEquals("stale-geo-id", updated.geoId)
    assertTrue(AgStackGeoId.isValidFormat(updated.geoId))
  }

  @Test
  fun buildEntity_resolvesLayerFallbacksPerimeterPlaceholderAndRawMeterLocation() {
    var seq = 0
    val builder = BuildEntityFromSubmission(saveToBindings, newId = { "gen-${++seq}" })
    val legacyLayer =
      MapLayerItem("layer-form-commodity-perimeter", "Commodity", 0xFF445566, null, true)
    val form = form(id = "other", targetDatasetId = "commodity_plots", requiresEntity = false)
    val target =
      ResolvedSubmissionTarget(
        snapshot =
          SurveySnapshot(
            surveyId = "survey-1",
            entities = emptyList(),
            mapLayers = listOf(legacyLayer),
            standaloneSubmissions = emptyList(),
          ),
        form = form,
        resolvedFormDef = formDef,
        entityStates = emptyList(),
        mode = SubmissionTargetMode.CreateEntity("commodity_plots", "Commodity Plots", null),
      )
    val snapshot =
      DeviceLocationSnapshot(
        coordinatesLabel = "-1.29, 36.82 (±4.2 m)",
        latitude = -1.29,
        longitude = 36.82,
        altitudeMeters = 1800.0,
        gnssAccuracyMeters = 4.2,
        isKnown = true,
      )
    val req = request(location = SubmissionLocation.from(snapshot, MeasurementUnitSystem.IMPERIAL))
    val fields = listOf(SubmissionFieldEntry("plot_perimeter", "Perimeter", "walked"))

    val draft =
      builder.buildCreatedEntity(
        target = target,
        mode = assertIs<SubmissionTargetMode.CreateEntity>(target.mode),
        bindings = SaveToBindings(properties = emptyMap(), answersForLabel = emptyMap()),
        extractedFields = fields,
        request = req,
        savedAt = savedAt,
      )

    assertEquals("gen-1", draft.entity.id)
    assertEquals("gen-2", draft.submission.id)
    assertEquals("layer-form-commodity-perimeter", draft.entity.layerId)
    assertEquals(0xFF445566, draft.entity.colorArgb)
    assertEquals(GeometryType.POLYGON, draft.entity.geometry?.type)
    // Fallback polygon was not surveyed -> zero measures.
    assertEquals(0.0, draft.entity.areaHectares)
    assertEquals(0, draft.entity.perimeterMeters)
    // Under imperial display units, persisted location altitude & accuracy remain raw meters.
    assertEquals(LatLng(-1.29, 36.82), draft.submission.location)
    assertEquals(1800.0, draft.submission.locationAltitudeMeters)
    assertEquals(4.2, draft.submission.locationAccuracyMeters)
  }

  @Test
  fun recordMutation_updatesSurveyCountAndHandlesBlankCoordsAndBlankTypeNoun() {
    val surveys =
      FakeSurveyRepository(
        surveys =
          listOf(
            SurveyPreviewItem(
              id = "survey-1",
              title = "Forest",
              description = "",
              location = "",
              isDownloaded = true,
              entityCount = 0,
            )
          )
      )
    val mutations = FakeMutationRepository()
    val recorder = RecordSubmissionMutation(surveys, mutations)
    val builder = BuildEntityFromSubmission(saveToBindings, newId = { "sub-1" })
    val form = form(id = "f1", targetDatasetId = "plots", requiresEntity = false)
    val target =
      ResolvedSubmissionTarget(
        snapshot = SurveySnapshot("survey-1", emptyList(), emptyList(), emptyList()),
        form = form,
        resolvedFormDef = formDef,
        entityStates = emptyList(),
        mode = SubmissionTargetMode.CreateEntity("plots", "Plots", createState(entityId = "ent-1")),
      )
    val createdDraft =
      builder.buildCreatedEntity(
        target = target,
        mode = assertIs<SubmissionTargetMode.CreateEntity>(target.mode),
        bindings = SaveToBindings(emptyMap(), emptyMap()),
        extractedFields = emptyList(),
        request = request(),
        savedAt = savedAt,
      )

    runNow { recorder.recordCreatedEntity(target, createdDraft, "Ana", "2027-01-15 08:00:00 UTC") }
    assertEquals(1, surveys.surveys.single().entityCount)
    assertEquals(
      listOf(
        MutationOperationKind.CREATE_ENTITY to MutationSyncState.QUEUED,
        MutationOperationKind.CREATE_SUBMISSION to MutationSyncState.UPLOADING,
      ),
      mutations.mutations.map { it.operationKind to it.state },
    )

    val standalone = builder.buildStandaloneSubmission(target, emptyList(), request(), savedAt)
    val standaloneResult = runNow {
      recorder.recordStandaloneSubmission(target, standalone, "Ana", "", "2027-01-15 08:00:00 UTC")
    }
    assertEquals("Standalone Field Log", mutations.mutations.first().targetLabel)
    assertNull(standaloneResult.selectedEntityId)

    val existingWithoutNoun = entity(id = "ent-1", datasetId = "plots").copy(typeNoun = "")
    val updatedDraft =
      builder.buildUpdatedEntity(
        target = target,
        entity = existingWithoutNoun,
        bindings = SaveToBindings(emptyMap(), emptyMap()),
        extractedFields = emptyList(),
        request = request(),
        savedAt = savedAt,
      )
    val updateResult = runNow {
      recorder.recordUpdatedEntity(target, updatedDraft, "Ana", "2027-01-15 08:00:00 UTC")
    }
    assertEquals("Marked plots as In progress", mutations.mutations[1].title)
    assertEquals("Plots status updated", mutations.mutations[1].payloadSummary)
    assertFalse(updateResult.updateSelectedSubmissionId)
  }

  private fun request(
    formRunner: FormRunner? = null,
    activeFormId: String? = null,
    activeEntityId: String? = null,
    selectedEntityId: String? = null,
    launchedWithoutEntity: Boolean = true,
    location: SubmissionLocation =
      SubmissionLocation(
        rawCoordinates = "",
        normalizedX = 0.5f,
        normalizedY = 0.5f,
        gnssAccuracy = null,
      ),
  ) =
    SubmissionRequest(
      recordInstance = RecordInstance(),
      entityStates = emptyList(),
      formRunner = formRunner,
      customFormDef = formDef,
      activeFormId = activeFormId,
      activeEntityId = activeEntityId,
      selectedEntityId = selectedEntityId,
      wasFormLaunchedWithoutEntity = launchedWithoutEntity,
      collector = collector,
      location = location,
    )

  private fun fakeRunner(session: FormSession): FormRunner =
    object : FormRunner {
      override val formState: FormState
        get() = session.state

      override fun finalizeForm(): FinalizationResult = session.finalize()
    }

  private fun createState(
    dataset: String = "plots",
    entityId: String = "",
    label: String = "",
    properties: Map<String, TypedValue> = emptyMap(),
  ) =
    EntityState(
      dataset = dataset,
      declaration = EntityDeclaration(),
      shouldCreate = true,
      shouldUpdate = false,
      entityId = entityId,
      label = label,
      properties = properties,
    )

  private fun form(
    id: String,
    targetDatasetId: String,
    requiresEntity: Boolean = targetDatasetId.isNotBlank(),
  ) =
    FormPreviewItem(
      id = id,
      title = "Fallback",
      description = "",
      version = "1",
      targetDatasetId = targetDatasetId,
      targetDatasetName = "",
      questionCount = 1,
      collectDataButtonLabel = "Visit",
      requiresEntity = requiresEntity,
    )

  private fun entity(id: String, datasetId: String) =
    GeospatialEntityItem(
      id = id,
      label = "Plot $id",
      datasetId = datasetId,
      datasetName = "Plots",
      layerId = "layer-$datasetId",
      geoId = "P-1",
      geometry = null,
      areaHectares = 1.0,
      perimeterMeters = 400,
      colorArgb = 0xFF000000,
      properties = mapOf("marker-symbol" to "○"),
      submissions = emptyList(),
      typeNoun = "Plot",
    )

  private object PlainAnswerDisplay : AnswerDisplay {
    override fun questionLabels(state: FormState): Map<String, String> =
      state.fieldStates.values.associate {
        it.canonicalPath to it.canonicalPath.substringAfterLast('/')
      }

    override fun displayValue(value: FieldValue?, dataType: DataType): String =
      value?.scalar_value?.string_value.orEmpty()
  }

  private companion object {
    val ENTITY_REF_XFORM =
      """
      <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml">
        <h:head>
          <h:title>Plot visit</h:title>
          <model>
            <instance>
              <data id="plot_visit" version="3">
                <sample_plot_entity/>
                <meta><instanceID/></meta>
              </data>
            </instance>
            <bind nodeset="/data/sample_plot_entity" type="string"/>
          </model>
        </h:head>
        <h:body>
          <input ref="/data/sample_plot_entity"><label>Plot</label></input>
        </h:body>
      </h:html>
      """
        .trimIndent()
  }
}
