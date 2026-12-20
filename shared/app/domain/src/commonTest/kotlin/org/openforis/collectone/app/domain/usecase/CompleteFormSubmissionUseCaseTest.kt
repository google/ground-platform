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

import com.google.type.Date
import com.google.type.TimeOfDay
import com.squareup.wire.ofEpochSecond
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import okio.ByteString.Companion.encodeUtf8
import okio.IOException
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.domain.model.AnswerDisplay
import org.openforis.collectone.app.domain.model.AuthProfile
import org.openforis.collectone.app.domain.model.DomainMessage
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.FormRunner
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.Measurement
import org.openforis.collectone.app.domain.model.MeasurementUnit
import org.openforis.collectone.app.domain.model.MeasurementUnitSystem
import org.openforis.collectone.app.domain.model.MeasurementUnitSystem.IMPERIAL
import org.openforis.collectone.app.domain.model.MutationOperationKind
import org.openforis.collectone.app.domain.model.MutationSyncState
import org.openforis.collectone.app.domain.model.SubmissionNotice
import org.openforis.collectone.app.domain.model.SyncStatus
import org.openforis.collectone.app.domain.model.messageKey
import org.openforis.collectone.app.domain.repository.DeviceLocationSnapshot
import org.openforis.collectone.app.domain.repository.PendingMediaUpload
import org.openforis.collectone.app.domain.repository.SubmissionAttachmentRepository
import org.openforis.collectone.app.domain.usecase.submission.CompleteFormSubmissionUseCase
import org.openforis.collectone.app.domain.usecase.submission.FormSubmission
import org.openforis.collectone.app.testing.FakeClock
import org.openforis.collectone.core.forms.engine.FormSession
import org.openforis.collectone.core.forms.media.MediaAttachment
import org.openforis.collectone.core.forms.model.EntityState
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.forms.model.FormState
import org.openforis.collectone.core.forms.serialization.TextProtoSerializer
import org.openforis.collectone.core.geo.GeometryProtos
import org.openforis.collectone.core.geo.geoid.AgStackGeoId
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.EntityDeclaration
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.RecordInstance
import org.openforis.collectone.proto.forms.TypedValue

class CompleteFormSubmissionUseCaseTest {
  private val formDef: FormDef = TextProtoSerializer.deserializeFormDef(PLOT_VISIT_FORM)
  private val clock = FakeClock(Instant.fromEpochMilliseconds(1_800_000_000_000L))
  private val surveys = FakeSurveyRepository()
  private val mutations = FakeMutationRepository()
  private val transactions = CountingTransactionRunner()
  private val attachments = RecordingAttachmentRepository()
  private var nextId = 0
  private val useCase =
    CompleteFormSubmissionUseCase(
      surveyRepository = surveys,
      mutationRepository = mutations,
      transactionRunner = transactions,
      answerDisplay = LabelsFromPathsAnswerDisplay,
      clock = clock,
      newId = { "id-${++nextId}" },
      attachmentRepository = attachments,
    )

  /** Keeps what was saved for each submission, or fails every save with [failure]. */
  private class RecordingAttachmentRepository : SubmissionAttachmentRepository {
    val saved = mutableMapOf<String, List<MediaAttachment>>()
    val surveyIds = mutableMapOf<String, String>()
    var failure: IOException? = null

    override suspend fun save(
      submissionId: String,
      surveyId: String,
      attachments: List<MediaAttachment>,
    ) {
      surveyIds[submissionId] = surveyId
      failure?.let { throw it }
      saved[submissionId] = attachments
    }

    override suspend fun attachmentsOf(submissionId: String) = saved[submissionId].orEmpty()

    override suspend fun delete(submissionId: String) {
      saved.remove(submissionId)
    }

    override suspend fun deleteAll() = saved.clear()

    override suspend fun pendingUploads() = emptyList<PendingMediaUpload>()

    override suspend fun markUploaded(submissionId: String, fileName: String) = Unit
  }

  private val leafPhoto = MediaAttachment("leaf.jpg", "image/jpeg", "jpeg".encodeUtf8())

  private fun record(vararg answers: Pair<String, String>): RecordInstance {
    val session = FormSession(formDef)
    answers.forEach { (path, value) -> session.updateString(path, value) }
    return session.state.recordInstance
  }

  private fun complete(
    recordInstance: RecordInstance = record("/data/land_use" to "Forest (closed)"),
    entityStates: List<EntityState> = emptyList(),
    activeFormId: String? = surveys.forms.firstOrNull()?.id,
    activeEntityId: String? = null,
    selectedEntityId: String? = null,
    launchedWithoutEntity: Boolean = true,
    userLatLng: LatLng? = null,
  ) = runNow {
    useCase(
      recordInstance = recordInstance,
      entityStates = entityStates,
      formRunner = null,
      customFormDef = formDef,
      activeDataCollectionFormId = activeFormId,
      activeDataCollectionEntityId = activeEntityId,
      selectedEntityId = selectedEntityId,
      wasFormLaunchedWithoutEntity = launchedWithoutEntity,
      signedInUserName = "Ana",
      signedInUserEmail = "ana@example.org",
      userGpsCoordinatesLabel = "12.30, 4.50 (±3 m)",
      userGpsNormalizedX = 0.5f,
      userGpsNormalizedY = 0.5f,
      gnssAccuracy = Measurement(3.0, MeasurementUnit.METER, decimals = 0),
      userLatLng = userLatLng,
    )
  }

  @Test
  fun noForms_returnsNullAndChangesNothing() {
    val result = complete()

    assertNull(result)
    assertTrue(mutations.mutations.isEmpty())
    assertTrue(surveys.standaloneSubmissions.isEmpty())
  }

  @Test
  fun formWithoutDataset_recordsAStandaloneSubmission() {
    surveys.forms = listOf(form(targetDatasetId = ""))

    val result = assertNotNull(complete())

    val submission = surveys.standaloneSubmissions.single()
    assertEquals("id-1", submission.id)
    assertEquals("", submission.entityId)
    assertEquals("Plot visit", submission.formTitle)
    assertEquals("7", submission.formVersion)
    assertEquals("Ana", submission.collectorName)
    assertEquals(clock.current, submission.clientUpdatedAt)
    assertEquals(SyncStatus.UPLOADING, submission.syncStatus)
    assertEquals(
      listOf(Triple("land_use", "Land use", "Forest (closed)")),
      submission.fields.map { Triple(it.questionName, it.questionLabel, it.answerValue) },
    )
    val mutation = mutations.mutations.single()
    assertEquals("mut-sub-id-1", mutation.id)
    assertEquals(MutationOperationKind.CREATE_SUBMISSION, mutation.operationKind)
    assertEquals("Standalone Field Log (12.30, 4.50)", mutation.targetLabel)
    assertEquals("2027-01-15 08:00:00 UTC", mutation.operationTimestamp)
    assertEquals("2027-01-15 08:00:00 UTC", mutation.startedTimestamp)
    assertNull(result.selectedEntityId)
    assertEquals("id-1", result.selectedSubmissionId)
    assertEquals(SubmissionNotice.STANDALONE_SUBMITTED, result.notice.messageKey)
    assertEquals(
      listOf<Any>("Plot visit", "12.30, 4.50"),
      (result.notice as DomainMessage.Text).args,
    )
  }

  private fun submission(recordInstance: RecordInstance?, formRunner: FormRunner?) =
    FormSubmission(
      recordInstance = recordInstance,
      entityStates = null,
      formRunner = formRunner,
      customFormDef = formDef,
      activeFormId = surveys.forms.firstOrNull()?.id,
      activeEntityId = null,
      selectedEntityId = null,
      wasFormLaunchedWithoutEntity = true,
    )

  private fun submit(submission: FormSubmission, unitSystem: MeasurementUnitSystem) = runNow {
    useCase.submit(
      submission,
      collector = AuthProfile("Ana", "ana@example.org", ""),
      location =
        DeviceLocationSnapshot(coordinatesLabel = "12.30, 4.50 (±3 m)", gnssAccuracyMeters = 3.0),
      unitSystem = unitSystem,
    )
  }

  @Test
  fun submit_recordsTheCollectorAndTheGivenRecord() {
    surveys.forms = listOf(form(targetDatasetId = ""))

    val result =
      assertNotNull(
        submit(
          submission(record("/data/land_use" to "Cropland"), formRunner = null),
          MeasurementUnitSystem.METRIC,
        )
      )

    val saved = surveys.standaloneSubmissions.single()
    assertEquals("Ana", saved.collectorName)
    assertEquals(listOf("Cropland"), saved.fields.map { it.answerValue })
    assertEquals(
      listOf<Any>("Plot visit", "12.30, 4.50"),
      (result.notice as DomainMessage.Text).args,
    )
  }

  @Test
  fun submit_handsTheSubmissionsMediaToTheDevice() {
    surveys.forms = listOf(form(targetDatasetId = ""))
    val submission =
      submission(record("/data/land_use" to "Cropland"), formRunner = null)
        .copy(attachments = listOf(leafPhoto))

    val result = assertNotNull(submit(submission, MeasurementUnitSystem.METRIC))

    assertEquals(surveys.standaloneSubmissions.single().id, result.submissionId)
    assertEquals(mapOf(result.submissionId to listOf(leafPhoto)), attachments.saved)
    // Under the survey it was collected for, which names it in the server's storage.
    assertEquals(mapOf(result.submissionId to surveys.activeSurveyId), attachments.surveyIds)
  }

  @Test
  fun submit_ofASubmissionWithoutMedia_savesNone() {
    surveys.forms = listOf(form(targetDatasetId = ""))

    assertNotNull(
      submit(
        submission(record("/data/land_use" to "Cropland"), formRunner = null),
        MeasurementUnitSystem.METRIC,
      )
    )

    assertTrue(attachments.saved.isEmpty())
  }

  @Test
  fun submit_thatCannotBeCompleted_keepsTheMediaWithTheForm() {
    // No forms: nothing is recorded, so there is no submission to save media for.
    val submission =
      submission(record("/data/land_use" to "Cropland"), formRunner = null)
        .copy(attachments = listOf(leafPhoto))

    assertNull(submit(submission, MeasurementUnitSystem.METRIC))

    assertTrue(attachments.saved.isEmpty())
  }

  @Test
  fun submit_whoseMediaCannotBeSaved_fails() {
    surveys.forms = listOf(form(targetDatasetId = ""))
    attachments.failure = IOException("No space left on device")
    val submission =
      submission(record("/data/land_use" to "Cropland"), formRunner = null)
        .copy(attachments = listOf(leafPhoto))

    // Thrown out of the transaction, which the local store then rolls back
    // (DataCollectionViewModelTest checks that against the real store).
    val failure = assertFailsWith<IOException> { submit(submission, MeasurementUnitSystem.METRIC) }

    assertEquals("No space left on device", failure.message)
  }

  @Test
  fun submit_withoutARecord_savesTheOneTheFormRunnerHolds() {
    surveys.forms = listOf(form(targetDatasetId = ""))
    val session = FormSession(formDef)
    session.updateString("/data/land_use", "Wetland")
    val runner =
      object : FormRunner {
        override val formState: FormState
          get() = session.state

        override fun finalizeForm(): FinalizationResult = session.finalize()
      }

    assertNotNull(submit(submission(recordInstance = null, runner), MeasurementUnitSystem.METRIC))

    assertEquals(
      listOf("Wetland"),
      surveys.standaloneSubmissions.single().fields.map { it.answerValue },
    )
  }

  @Test
  fun submit_withoutARecordOrFormRunner_savesAnEmptyRecord_withTheAccuracyInTheUnitSystem() {
    surveys.forms = listOf(form(targetDatasetId = ""))

    assertNotNull(submit(submission(recordInstance = null, formRunner = null), IMPERIAL))

    val accuracy = IMPERIAL.gnssAccuracy(3.0)
    assertEquals(
      listOf("Verified in field (±${accuracy.value} ${accuracy.unit.symbol})"),
      surveys.standaloneSubmissions.single().fields.map { it.answerValue },
    )
  }

  @Test
  fun completesInsideASingleTransaction() {
    surveys.forms = listOf(form(targetDatasetId = ""))

    complete()

    assertEquals(1, transactions.transactions)
  }

  @Test
  fun emptyRecord_storesTheFormActionAsTheOnlyField() {
    surveys.forms = listOf(form(targetDatasetId = ""))

    complete(recordInstance = record())

    val field = surveys.standaloneSubmissions.single().fields.single()
    assertEquals("organizer_action_cta", field.questionName)
    assertEquals("Completed Form Action (Visit)", field.questionLabel)
    assertEquals("Verified in field (±3.0 m)", field.answerValue)
  }

  @Test
  fun entityCreateDeclaration_createsAMapFeatureFromTheSaveToProperties() {
    surveys.forms = listOf(form(targetDatasetId = "plots", requiresEntity = false))
    surveys.mapLayers = listOf(layer(id = "layer-plots", colorArgb = 0xFF112233))
    val create =
      EntityState(
        dataset = "plots",
        declaration = EntityDeclaration(),
        shouldCreate = true,
        shouldUpdate = false,
        entityId = "plot-uuid",
        label = "Plot 7",
        properties =
          mapOf(
            "geometry" to TypedValue(string_value = "1.5 2.5"),
            "status" to TypedValue(string_value = "Open"),
            "visit_date" to TypedValue(date_value = Date(year = 2026, month = 11, day = 9)),
            "visit_time" to
              TypedValue(time_value = TimeOfDay(hours = 14, minutes = 5, seconds = 9)),
            "recorded_at" to TypedValue(timestamp_value = ofEpochSecond(1_794_241_920L, 0L)),
            "unanswered_date" to TypedValue(date_value = Date(year = 0, month = 1, day = 1)),
            "empty_value" to TypedValue(),
            "blank" to TypedValue(string_value = " "),
          ),
      )

    val result = assertNotNull(complete(entityStates = listOf(create)))

    val entity = surveys.entities.single()
    assertEquals("plot-uuid", entity.id)
    assertTrue(entity.isFieldCreated)
    // The land use answer becomes the label's sub-category.
    assertEquals("Plot 7 • Forest", entity.label)
    assertEquals(
      AgStackGeoId.computeCandidate(GeometryProtos.point(1.5, 2.5)),
      entity.geoId,
    )
    assertEquals("layer-plots", entity.layerId)
    assertEquals(0xFF112233, entity.colorArgb)
    assertEquals(GeometryType.POINT, entity.geometry?.type)
    // A point has no area or perimeter.
    assertEquals(0.0, entity.areaHectares)
    assertEquals(0, entity.perimeterMeters)
    // Only `save_to` properties are written to the feature; the geometry binding sets its geometry
    // and isn't a property, temporal values are ISO-8601, and blank/unanswered values are dropped.
    assertEquals(
      mapOf(
        "status" to "Open",
        "visit_date" to "2026-11-09",
        "visit_time" to "14:05:09",
        "recorded_at" to "2026-11-09T16:32:00Z",
      ),
      entity.properties,
    )
    assertEquals("id-1", entity.submissions.single().id)
    assertEquals(
      listOf(
        "mut-create-ent-plot-uuid" to MutationSyncState.QUEUED,
        "mut-sub-id-1" to MutationSyncState.UPLOADING,
      ),
      mutations.mutations.map { it.id to it.state },
    )
    assertEquals("plot-uuid", result.selectedEntityId)
    assertEquals("id-1", result.selectedSubmissionId)
    assertEquals(SubmissionNotice.ENTITY_CREATED, result.notice.messageKey)
  }

  @Test
  fun formWithDatasetButNoDeclaration_createsAFeatureWithAGeneratedIdAndLabel() {
    surveys.forms = listOf(form(targetDatasetId = "tree_plots", requiresEntity = false))

    complete(recordInstance = record("/data/notes" to "windy"))

    val entity = surveys.entities.single()
    assertEquals("id-1", entity.id)
    assertEquals("tree plots #1", entity.label)
    assertEquals("layer-tree-plots", entity.layerId)
    // Without `save_to` bindings the answers stay on the feature.
    assertEquals(mapOf("notes" to "windy"), entity.properties)
    // No geometry was saved: a fallback point at the collector's position.
    assertEquals(GeometryType.POINT, entity.geometry?.type)
    assertEquals(0.0, entity.areaHectares)
    assertEquals(0, entity.perimeterMeters)
  }

  /** Completes a submission whose form saves [geometry] to a new map feature, and returns it. */
  private fun createdFeature(geometry: String): GeospatialEntityItem {
    surveys.forms = listOf(form(targetDatasetId = "plots", requiresEntity = false))
    val create =
      EntityState(
        dataset = "plots",
        declaration = EntityDeclaration(),
        shouldCreate = true,
        shouldUpdate = false,
        entityId = "plot-uuid",
        label = "Plot 7",
        properties = mapOf("geometry" to TypedValue(string_value = geometry)),
      )
    complete(entityStates = listOf(create))
    return surveys.entities.single()
  }

  @Test
  fun newFeature_savedPolygon_storesItsGeodesicAreaAndPerimeter() {
    // A 100 m square at the equator (0.000904° of latitude by 0.000898° of longitude), as a
    // closed geoshape.
    val entity =
      createdFeature(
        "0.0 36.0 0 0;0.0 36.000898 0 0;0.000904 36.000898 0 0;0.000904 36.0 0 0;0.0 36.0 0 0"
      )

    assertEquals(GeometryType.POLYGON, entity.geometry?.type)
    assertEquals(1.0, entity.areaHectares, 0.01)
    assertEquals(400, entity.perimeterMeters)
  }

  @Test
  fun newFeature_savedLine_storesItsLengthAndNoArea() {
    // 0.0009° (about 100 m) along the equator, as a geotrace.
    val entity = createdFeature("0.0 36.0 0 0;0.0 36.0009 0 0")

    assertEquals(GeometryType.LINE_STRING, entity.geometry?.type)
    assertEquals(0.0, entity.areaHectares)
    assertEquals(100, entity.perimeterMeters)
  }

  @Test
  fun newFeature_placeholderPolygon_storesNoMeasures() {
    // The saved value reads as a shape but has no valid point, so the feature gets the fallback
    // polygon, which wasn't surveyed.
    val entity = createdFeature("not a point;nor this")

    assertEquals(GeometryType.POLYGON, entity.geometry?.type)
    assertEquals(0.0, entity.areaHectares)
    assertEquals(0, entity.perimeterMeters)
  }

  @Test
  fun existingEntity_advancesItsWorkflowStatus() {
    surveys.forms = listOf(form(targetDatasetId = "plots"))
    surveys.entities = listOf(entity(id = "plot-1", markerSymbol = "○"))

    val result = assertNotNull(complete(selectedEntityId = "plot-1", launchedWithoutEntity = false))

    val updated = surveys.entities.single()
    assertEquals("In progress", updated.properties["status"])
    assertEquals("◐", updated.properties["marker-symbol"])
    assertEquals("#F9AB00", updated.properties["marker-color"])
    assertEquals("id-1", updated.submissions.first().id)
    assertEquals(
      listOf(MutationOperationKind.CREATE_SUBMISSION, MutationOperationKind.UPDATE_ENTITY),
      mutations.mutations.map { it.operationKind },
    )
    assertEquals("Marked plot as In progress", mutations.mutations[1].title)
    assertEquals("plot-1", result.selectedEntityId)
    assertNull(result.selectedSubmissionId)
    assertFalse(result.updateSelectedSubmissionId)
    assertEquals(SubmissionNotice.ENTITY_SUBMITTED, result.notice.messageKey)
  }

  @Test
  fun existingEntity_reportsTheNewSubmissionsId() {
    // The result selects the map feature rather than the submission, but still names it, so that
    // its media can be saved.
    surveys.forms = listOf(form(targetDatasetId = "plots"))
    surveys.entities = listOf(entity("plot-1", markerSymbol = "○"))

    val result = assertNotNull(complete(activeEntityId = "plot-1", launchedWithoutEntity = false))

    assertNull(result.selectedSubmissionId)
    assertEquals(surveys.entities.single().submissions.last().id, result.submissionId)
  }

  @Test
  fun existingEntity_inProgressBecomesCompleted() {
    surveys.forms = listOf(form(targetDatasetId = "plots"))
    surveys.entities = listOf(entity(id = "plot-1", markerSymbol = "◐"))

    complete(activeEntityId = "plot-1")

    val properties = surveys.entities.single().properties
    assertEquals("Completed", properties["status"])
    assertEquals("✓", properties["marker-symbol"])
  }

  @Test
  fun existingEntity_saveToStatusWinsOverTheDefaultWorkflow() {
    surveys.forms = listOf(form(targetDatasetId = "plots"))
    surveys.entities = listOf(entity(id = "plot-1", markerSymbol = "○"))
    val update =
      EntityState(
        dataset = "plots",
        declaration = EntityDeclaration(),
        shouldCreate = false,
        shouldUpdate = true,
        entityId = "plot-1",
        label = "",
        properties = mapOf("status" to TypedValue(string_value = "Needs review")),
      )

    complete(entityStates = listOf(update), activeEntityId = "plot-1")

    val properties = surveys.entities.single().properties
    assertEquals("Needs review", properties["status"])
    assertEquals("◐", properties["marker-symbol"])
  }

  @Test
  fun existingEntity_saveToGeometryUpdatesGeometryAndRecomputesGeoId() {
    surveys.forms = listOf(form(targetDatasetId = "plots"))
    surveys.entities = listOf(entity(id = "plot-1", markerSymbol = "○"))
    val update =
      EntityState(
        dataset = "plots",
        declaration = EntityDeclaration(),
        shouldCreate = false,
        shouldUpdate = true,
        entityId = "plot-1",
        label = "",
        properties =
          mapOf(
            "geometry" to
              TypedValue(
                string_value =
                  "30.31145 76.88855;30.31073 76.88841;30.31070 76.88945;30.31145 76.88855"
              )
          ),
      )

    complete(entityStates = listOf(update), activeEntityId = "plot-1")

    val updated = surveys.entities.single()
    assertEquals(GeometryType.POLYGON, updated.geometry?.type)
    assertTrue(AgStackGeoId.isValidFormat(updated.geoId))
    assertTrue(updated.areaHectares > 0.0)
    assertTrue(updated.perimeterMeters > 0)
  }

  @Test
  fun existingEntity_saveToPolygonRecomputesExactAreaAndPerimeter() {
    surveys.forms = listOf(form(targetDatasetId = "plots"))
    surveys.entities = listOf(entity(id = "plot-1", markerSymbol = "○"))
    val update =
      EntityState(
        dataset = "plots",
        declaration = EntityDeclaration(),
        shouldCreate = false,
        shouldUpdate = true,
        entityId = "plot-1",
        label = "",
        properties =
          mapOf(
            "geometry" to
              TypedValue(
                string_value =
                  "0.0 36.0 0 0;0.0 36.000898 0 0;0.000904 36.000898 0 0;0.000904 36.0 0 0;0.0 36.0 0 0"
              )
          ),
      )

    complete(entityStates = listOf(update), activeEntityId = "plot-1")

    val updated = surveys.entities.single()
    assertEquals(1.0, updated.areaHectares, 0.01)
    assertEquals(400, updated.perimeterMeters)
  }

  @Test
  fun submissions_withoutLiveFix_storeNullLocation_andWithFix_storeFix() {
    // Standalone without fix -> null (never falls back to SurveyMapAnchor).
    surveys.forms = listOf(form(targetDatasetId = ""))
    complete(userLatLng = null)
    val standaloneWithoutFix = surveys.standaloneSubmissions.single()
    assertNull(standaloneWithoutFix.location)
    assertNull(standaloneWithoutFix.locationAltitudeMeters)
    assertNull(standaloneWithoutFix.locationAccuracyMeters)

    // Standalone with live fix -> stores the fix.
    val fix = LatLng(-1.2921, 36.8219)
    complete(userLatLng = fix)
    assertEquals(fix, surveys.standaloneSubmissions.first().location)

    // New feature submission without fix -> null; existing entity submission with fix -> fix.
    surveys.forms = listOf(form(targetDatasetId = "plots", requiresEntity = false))
    complete(userLatLng = null)
    val created = surveys.entities.single()
    assertNull(created.submissions.single().location)

    complete(activeEntityId = created.id, launchedWithoutEntity = false, userLatLng = fix)
    assertEquals(fix, surveys.entities.single().submissions.first().location)
  }

  @Test
  fun submit_preservesAltitudeAndAccuracyInMeters_onlyWhenCoordinatesPresent() {
    surveys.forms = listOf(form(targetDatasetId = ""))
    val fixSnapshot =
      DeviceLocationSnapshot(
        coordinatesLabel = "-1.2921, 36.8219 (±4.2 m)",
        latitude = -1.2921,
        longitude = 36.8219,
        altitudeMeters = 1795.5,
        gnssAccuracyMeters = 4.2,
        isKnown = true,
      )

    // Even under imperial display units, stored accuracy remains raw meters.
    runNow {
      useCase.submit(
        submission(record("/data/land_use" to "Forest"), formRunner = null),
        collector = AuthProfile("Ana", "ana@example.org", ""),
        location = fixSnapshot,
        unitSystem = IMPERIAL,
      )
    }

    val withFix = surveys.standaloneSubmissions.first()
    assertEquals(LatLng(-1.2921, 36.8219), withFix.location)
    assertEquals(1795.5, withFix.locationAltitudeMeters)
    assertEquals(4.2, withFix.locationAccuracyMeters)

    // Without lat/lon (e.g. web or mock GPS), altitude and accuracy stay null too.
    runNow {
      useCase.submit(
        submission(record("/data/land_use" to "Cropland"), formRunner = null),
        collector = AuthProfile("Ana", "ana@example.org", ""),
        location =
          DeviceLocationSnapshot(
            coordinatesLabel = "12.30, 4.50 (±3 m)",
            altitudeMeters = 500.0,
            gnssAccuracyMeters = 3.0,
          ),
        unitSystem = MeasurementUnitSystem.METRIC,
      )
    }

    val withoutFix = surveys.standaloneSubmissions.first()
    assertNull(withoutFix.location)
    assertNull(withoutFix.locationAltitudeMeters)
    assertNull(withoutFix.locationAccuracyMeters)

    // New entity and existing entity submissions also carry altitude and accuracy when present.
    surveys.forms = listOf(form(targetDatasetId = "plots", requiresEntity = false))
    runNow {
      useCase.submit(
        submission(record("/data/land_use" to "Forest"), formRunner = null),
        collector = AuthProfile("Ana", "ana@example.org", ""),
        location = fixSnapshot,
        unitSystem = MeasurementUnitSystem.METRIC,
      )
    }
    val createdEntity = surveys.entities.single()
    val createdSub = createdEntity.submissions.single()
    assertEquals(LatLng(-1.2921, 36.8219), createdSub.location)
    assertEquals(1795.5, createdSub.locationAltitudeMeters)
    assertEquals(4.2, createdSub.locationAccuracyMeters)

    runNow {
      useCase.submit(
        submission(record("/data/land_use" to "Shrubland"), formRunner = null)
          .copy(activeEntityId = createdEntity.id, wasFormLaunchedWithoutEntity = false),
        collector = AuthProfile("Ana", "ana@example.org", ""),
        location = fixSnapshot,
        unitSystem = MeasurementUnitSystem.METRIC,
      )
    }
    val followupSub = surveys.entities.single().submissions.first()
    assertEquals(LatLng(-1.2921, 36.8219), followupSub.location)
    assertEquals(1795.5, followupSub.locationAltitudeMeters)
    assertEquals(4.2, followupSub.locationAccuracyMeters)
  }

  @Test
  fun unknownEntityOnAFormThatRequiresOne_returnsNull() {
    surveys.forms = listOf(form(targetDatasetId = "plots"))

    val result = complete(activeEntityId = "missing")

    assertNull(result)
    assertTrue(mutations.mutations.isEmpty())
  }

  @Test
  fun activeFormIdPicksTheFormAmongSeveral() {
    surveys.forms =
      listOf(form(id = "other", targetDatasetId = "plots"), form(id = "log", targetDatasetId = ""))

    complete(activeFormId = "log")

    assertEquals("log", surveys.standaloneSubmissions.single().formId)
  }

  private fun form(
    id: String = "plot-visit",
    targetDatasetId: String,
    requiresEntity: Boolean = targetDatasetId.isNotBlank(),
  ) =
    FormPreviewItem(
      id = id,
      title = "Fallback title",
      description = "",
      version = "1",
      targetDatasetId = targetDatasetId,
      targetDatasetName = "",
      questionCount = 2,
      collectDataButtonLabel = "Visit",
      requiresEntity = requiresEntity,
    )

  private fun layer(id: String, colorArgb: Long) =
    MapLayerItem(id = id, label = id, colorArgb = colorArgb, geometryType = null, isVisible = true)

  private fun entity(id: String, markerSymbol: String) =
    GeospatialEntityItem(
      id = id,
      label = "Plot one",
      datasetId = "plots",
      datasetName = "Plots",
      layerId = "layer-plots",
      geoId = "P-1",
      geometry = null,
      areaHectares = 1.0,
      perimeterMeters = 400,
      colorArgb = 0xFF000000,
      properties = mapOf("marker-symbol" to markerSymbol),
      submissions = emptyList(),
      typeNoun = "Plot",
    )

  /** Labels questions by their last path segment and shows string answers as they are. */
  private object LabelsFromPathsAnswerDisplay : AnswerDisplay {
    override fun questionLabels(state: FormState): Map<String, String> =
      state.fieldStates.values
        .filter { !it.canonicalPath.contains("/meta") }
        .associate { it.canonicalPath to LABELS.getValue(it.canonicalPath.substringAfterLast('/')) }

    override fun displayValue(value: FieldValue?, dataType: DataType): String =
      value?.scalar_value?.string_value.orEmpty()
  }

  private companion object {
    val LABELS = mapOf("land_use" to "Land use", "notes" to "Notes")

    val PLOT_VISIT_FORM =
      """
      form_id: "plot_visit"
      title: "Plot visit"
      version: "7"
      model {
        primary_instance {
          record_schema {
            name: "data"
            title: "Plot visit"
            fields { name: "land_use" type: DATA_TYPE_STRING }
            fields { name: "notes" type: DATA_TYPE_STRING }
          }
        }
        bindings { field_path: "land_use" type: DATA_TYPE_STRING }
        bindings { field_path: "notes" type: DATA_TYPE_STRING }
      }
      view {
        components {
          control { field_ref: "land_use" type: CONTROL_TYPE_INPUT label { text: "Land use" } }
        }
        components { control { field_ref: "notes" type: CONTROL_TYPE_INPUT label { text: "Notes" } } }
      }
      """
        .trimIndent()
  }
}
