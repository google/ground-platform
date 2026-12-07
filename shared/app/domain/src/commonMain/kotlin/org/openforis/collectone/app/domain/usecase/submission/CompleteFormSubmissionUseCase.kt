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
package org.openforis.collectone.app.domain.usecase.submission

import kotlin.time.Clock
import openforis.collectone.v1.forms.FormDef
import openforis.collectone.v1.forms.RecordInstance
import org.openforis.collectone.app.domain.model.AnswerDisplay
import org.openforis.collectone.app.domain.model.AuthProfile
import org.openforis.collectone.app.domain.model.EntityShape
import org.openforis.collectone.app.domain.model.FormRunner
import org.openforis.collectone.app.domain.model.GeometryMeasures
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.Measurement
import org.openforis.collectone.app.domain.model.MeasurementUnitSystem
import org.openforis.collectone.app.domain.model.MutationLogItem
import org.openforis.collectone.app.domain.model.MutationOperationKind
import org.openforis.collectone.app.domain.model.MutationSyncState
import org.openforis.collectone.app.domain.model.SubmissionFieldEntry
import org.openforis.collectone.app.domain.model.SubmissionNotice
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.SurveyMapAnchor
import org.openforis.collectone.app.domain.model.SyncStatus
import org.openforis.collectone.app.domain.model.computeAgStackGeoId
import org.openforis.collectone.app.domain.model.deriveEntitySyncStatus
import org.openforis.collectone.app.domain.model.formatMutationTime
import org.openforis.collectone.app.domain.model.matchesAgStackGeoId
import org.openforis.collectone.app.domain.model.measures
import org.openforis.collectone.app.domain.model.message
import org.openforis.collectone.app.domain.model.odkGeometry
import org.openforis.collectone.app.domain.model.thumbnail.SurveyThumbnailGenerator
import org.openforis.collectone.app.domain.repository.DeviceLocationSnapshot
import org.openforis.collectone.app.domain.repository.MutationRepository
import org.openforis.collectone.app.domain.repository.SubmissionAttachmentRepository
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.domain.repository.TransactionRunner
import org.openforis.collectone.app.domain.usecase.ResolveFormDefForLaunchUseCase
import org.openforis.collectone.core.forms.model.EntityState
import org.openforis.collectone.core.forms.model.EntityWorkflowStep
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.forms.model.formatSaveToValue
import org.openforis.collectone.core.ids.RecordIds
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng

/**
 * Multi-repository domain use case orchestrating [SurveyRepository] and [MutationRepository] when a
 * collector completes a form submission:
 * 1. Extracts answered [SubmissionFieldEntry] items from the finalized [RecordInstance].
 * 2. Evaluates XForms `save_to` / `entities:entity` bindings to either create a new
 *    [GeospatialEntityItem], record a standalone [SubmissionPreviewItem], or advance an existing
 *    entity's 3-stage `simplestyle-spec` workflow (`○` → `◐` → `✓`).
 * 3. Queues the resulting [MutationLogItem]s in [MutationRepository].
 * 4. Hands the submission's media to the [SubmissionAttachmentRepository], when the device has one.
 */
class CompleteFormSubmissionUseCase(
  private val surveyRepository: SurveyRepository,
  private val mutationRepository: MutationRepository,
  private val transactionRunner: TransactionRunner,
  /** Labels and values of answered questions as the form runner shows them. */
  private val answerDisplay: AnswerDisplay,
  /** The device clock, recorded as each submission's `clientUpdatedAt` when it is saved. */
  private val clock: Clock,
  private val resolveFormDefForLaunchUseCase: ResolveFormDefForLaunchUseCase =
    ResolveFormDefForLaunchUseCase(),
  /** IDs of new map features and submissions (random UUIDs). */
  private val newId: () -> String = RecordIds::newId,
  /**
   * Keeps the media of submissions on the device. Null where nothing does (the web console), and
   * the media of a submission is then dropped once its form closes.
   */
  private val attachmentRepository: SubmissionAttachmentRepository? = null,
) {
  private val submissionFieldExtractor = SubmissionFieldExtractor(answerDisplay, clock)

  /**
   * Records the submission and queues its upload in one atomic change to the local data store.
   * Returns null if the submission can't be completed.
   */
  suspend operator fun invoke(
    recordInstance: RecordInstance,
    entityStates: List<EntityState>,
    formRunner: FormRunner?,
    customFormDef: FormDef?,
    activeDataCollectionFormId: String?,
    activeDataCollectionEntityId: String?,
    selectedEntityId: String?,
    wasFormLaunchedWithoutEntity: Boolean,
    signedInUserName: String,
    signedInUserEmail: String,
    userGpsCoordinatesLabel: String,
    userGpsNormalizedX: Float,
    userGpsNormalizedY: Float,
    gnssAccuracy: Measurement?,
    userLatLng: LatLng? = null,
    userAltitudeMeters: Double? = null,
    userAccuracyMeters: Double? = null,
  ): FormSubmissionCompletionResult? = transactionRunner {
    complete(
      recordInstance = recordInstance,
      entityStates = entityStates,
      formRunner = formRunner,
      customFormDef = customFormDef,
      activeDataCollectionFormId = activeDataCollectionFormId,
      activeDataCollectionEntityId = activeDataCollectionEntityId,
      selectedEntityId = selectedEntityId,
      wasFormLaunchedWithoutEntity = wasFormLaunchedWithoutEntity,
      signedInUserName = signedInUserName,
      signedInUserEmail = signedInUserEmail,
      userGpsCoordinatesLabel = userGpsCoordinatesLabel,
      userGpsNormalizedX = userGpsNormalizedX,
      userGpsNormalizedY = userGpsNormalizedY,
      gnssAccuracy = gnssAccuracy,
      userLatLng = userLatLng,
      userAltitudeMeters = userAltitudeMeters,
      userAccuracyMeters = userAccuracyMeters,
    )
  }

  /**
   * Records [submission] as collected by [collector] at [location], with the location's accuracy
   * reported in [unitSystem], and hands its media to the device's attachment repository. Returns
   * null if the submission can't be completed.
   *
   * The media is saved inside the transaction that records the submission, before it is committed:
   * if the media can't be saved this throws (an `IOException`) and nothing is recorded, so a
   * recorded submission always has its media.
   */
  suspend fun submit(
    submission: FormSubmission,
    collector: AuthProfile,
    location: DeviceLocationSnapshot,
    unitSystem: MeasurementUnitSystem,
  ): FormSubmissionCompletionResult? = transactionRunner {
    record(submission, collector, location, unitSystem)?.also { result ->
      val attachments = submission.attachments
      if (attachments.isNotEmpty()) attachmentRepository?.save(result.submissionId, attachments)
    }
  }

  private suspend fun record(
    submission: FormSubmission,
    collector: AuthProfile,
    location: DeviceLocationSnapshot,
    unitSystem: MeasurementUnitSystem,
  ): FormSubmissionCompletionResult? {
    val runnerState = submission.formRunner?.formState
    // Joins the transaction of [submit].
    return invoke(
      recordInstance = submission.recordInstance ?: runnerState?.recordInstance ?: RecordInstance(),
      entityStates = submission.entityStates ?: runnerState?.entityStates ?: emptyList(),
      formRunner = submission.formRunner,
      customFormDef = submission.customFormDef,
      activeDataCollectionFormId = submission.activeFormId,
      activeDataCollectionEntityId = submission.activeEntityId,
      selectedEntityId = submission.selectedEntityId,
      wasFormLaunchedWithoutEntity = submission.wasFormLaunchedWithoutEntity,
      signedInUserName = collector.displayName,
      signedInUserEmail = collector.email,
      userGpsCoordinatesLabel = location.coordinatesLabel,
      userGpsNormalizedX = location.normalizedX,
      userGpsNormalizedY = location.normalizedY,
      gnssAccuracy = location.gnssAccuracyMeters?.let(unitSystem::gnssAccuracy),
      userLatLng = location.latLngOrNull(),
      userAltitudeMeters = location.altitudeMeters,
      userAccuracyMeters = location.gnssAccuracyMeters,
    )
  }

  private suspend fun complete(
    recordInstance: RecordInstance,
    entityStates: List<EntityState>,
    formRunner: FormRunner?,
    customFormDef: FormDef?,
    activeDataCollectionFormId: String?,
    activeDataCollectionEntityId: String?,
    selectedEntityId: String?,
    wasFormLaunchedWithoutEntity: Boolean,
    signedInUserName: String,
    signedInUserEmail: String,
    userGpsCoordinatesLabel: String,
    userGpsNormalizedX: Float,
    userGpsNormalizedY: Float,
    gnssAccuracy: Measurement?,
    userLatLng: LatLng? = null,
    userAltitudeMeters: Double? = null,
    userAccuracyMeters: Double? = null,
  ): FormSubmissionCompletionResult? {
    val locationAltitudeMeters = if (userLatLng != null) userAltitudeMeters else null
    val locationAccuracyMeters = if (userLatLng != null) userAccuracyMeters else null
    val entities = surveyRepository.getEntities()
    val forms = surveyRepository.getForms()
    val mapLayers = surveyRepository.getMapLayers()
    val standaloneSubmissions = surveyRepository.getStandaloneSubmissions()
    val activeSurveyId = surveyRepository.getActiveSurveyId()
    val savedAt = clock.now()
    val opTime = formatMutationTime(savedAt)
    val placeholderCenter =
      userLatLng
        ?: SurveyMapAnchor.forSurvey(activeSurveyId)
          .toLatLng(userGpsNormalizedX.toDouble(), userGpsNormalizedY.toDouble())

    val resolvedEntityStates =
      if (entityStates.isEmpty() && formRunner != null) {
        val fin = formRunner.finalizeForm()
        if (fin is FinalizationResult.Success) {
          fin.entityStates
        } else {
          formRunner.formState.entityStates
        }
      } else {
        entityStates
      }

    val entityRefFieldState =
      formRunner?.formState?.fieldStates?.get(ENTITY_REF_FIELD_PATH)
        ?: formRunner?.formState?.fieldStates?.get("/data/sample_plot_entity")
        ?: formRunner?.formState?.fieldStates?.get("/data/past_individual_id")
        ?: formRunner?.formState?.fieldStates?.get("/data/primary_respondent_id")
    val entityRefFromForm =
      entityRefFieldState
        ?.takeIf { !it.isEmpty }
        ?.let { answerDisplay.displayValue(it.value, it.dataType).trim() }
        ?.takeIf { it.isNotBlank() }

    val selectedEntity = selectedEntityId?.let { id -> entities.firstOrNull { it.id == id } }
    val formId =
      activeDataCollectionFormId
        ?: selectedEntity?.let { ent ->
          forms.firstOrNull { it.targetDatasetId == ent.datasetId }?.id
        }
        ?: forms.firstOrNull()?.id
        ?: return null
    val form = forms.firstOrNull { it.id == formId } ?: forms.first()
    val surveyConfig = surveyRepository.getSurveyConfig(activeSurveyId)

    val resolvedFormDef =
      formRunner?.formState?.formDef
        ?: resolveFormDefForLaunchUseCase(
          customFormDef = customFormDef,
          form = form,
          surveyConfig = surveyConfig,
        )

    val extractedFields =
      submissionFieldExtractor.extractSubmissionFields(
        recordInstance = recordInstance,
        formRunner = formRunner,
        resolvedFormDef = resolvedFormDef,
        form = form,
        gnssAccuracy = gnssAccuracy,
      )

    val resolvedTitle = resolvedFormDef.title.ifBlank { form.title }
    val resolvedVersion = resolvedFormDef.version.ifBlank { form.version }

    val saveToProps = mutableMapOf<String, String>()
    resolvedEntityStates.forEach { es ->
      es.properties.forEach { (k, v) ->
        val formatted = formatSaveToValue(v)
        if (formatted.isNotBlank()) {
          saveToProps[k] = formatted
        }
      }
    }
    // Answers by question name, used only to label new features. A feature's properties are what
    // the Form's `save_to` bindings write (ODK Entities): copying every answer onto it duplicated
    // bound questions, e.g. a geopoint saved to `geometry` also stored under its question name.
    val answers = extractedFields.associate { it.questionName to it.answerValue } + saveToProps
    // Forms without `save_to` bindings keep their answers on the feature, as before.
    if (saveToProps.isEmpty()) saveToProps.putAll(answers)

    val createEntityState = resolvedEntityStates.firstOrNull { it.shouldCreate }

    val entityId =
      activeDataCollectionEntityId
        ?: entityRefFromForm
        ?: if (wasFormLaunchedWithoutEntity) {
          null
        } else {
          selectedEntityId ?: entities.firstOrNull()?.id
        }

    // 1. Check if an entity should be created via XForms save_to / entities:entity create="1"
    if (
      entityId == null &&
        (createEntityState != null || (form.targetDatasetId.isNotBlank() && !form.requiresEntity))
    ) {
      val targetDataset =
        createEntityState?.dataset?.takeIf { it.isNotBlank() }
          ?: form.targetDatasetId.ifBlank { "locations" }
      val targetDatasetName = form.targetDatasetName.ifBlank { targetDataset.replace('_', ' ') }
      val newEntId = createEntityState?.entityId?.takeIf { it.isNotBlank() } ?: newId()
      // Without an entity label expression, the label falls back to answers of the sample
      // commodity / land use Forms, then to "<dataset> #n".
      val labelCandidate =
        createEntityState?.label?.takeIf { it.isNotBlank() }
          ?: answers["farmer_parcel_code"]
          ?: answers["producer_farm_id"]
          ?: answers["land_use"]?.substringBefore(" (")
          ?: "$targetDatasetName #${entities.size + 1}"
      val finalEntLabel =
        if (labelCandidate.contains("•")) {
          labelCandidate
        } else {
          val subCategory =
            answers["commodity_type"]?.substringBefore(" (")
              ?: answers["land_use"]?.substringBefore(" (")
          if (subCategory != null) "$labelCandidate • $subCategory" else labelCandidate
        }

      val newSubId = newId()
      val newSubmission =
        SubmissionPreviewItem(
          id = newSubId,
          entityId = newEntId,
          entityLabel = finalEntLabel,
          formId = form.id,
          formTitle = resolvedTitle,
          formVersion = resolvedVersion,
          collectorName = signedInUserName,
          collectorEmail = signedInUserEmail,
          clientUpdatedAt = savedAt,
          fields = extractedFields,
          targetTypeNoun = form.targetTypeNoun,
          syncStatus = SyncStatus.UPLOADING,
          location = userLatLng,
          locationAltitudeMeters = locationAltitudeMeters,
          locationAccuracyMeters = locationAccuracyMeters,
        )

      val targetDatasetDashed = targetDataset.replace('_', '-')
      val matchingLayer =
        mapLayers.firstOrNull {
          it.id == "layer-$targetDataset" || it.id == "layer-$targetDatasetDashed"
        }
          ?: mapLayers.firstOrNull { it.id == "layer-form-${form.id}" }
          ?: mapLayers.firstOrNull {
            it.id == "layer-form-commodity-perimeter" && targetDataset == "commodity_plots"
          }
          ?: mapLayers.firstOrNull {
            it.id == "layer-form-single-point-land-use" && targetDataset == "land_use_observations"
          }
      val layerId = matchingLayer?.id ?: "layer-$targetDatasetDashed"
      val layerColorHex = matchingLayer?.colorHex ?: 0xFF2E7D32

      val geomWkt = saveToProps["geometry"]
      val isPolygonGeom =
        geomWkt?.contains(";") == true ||
          geomWkt?.startsWith("POLYGON", ignoreCase = true) == true ||
          extractedFields.any { it.questionName.contains("perimeter") }
      // The geometry the form saved, else the shape drawn at the collector's position.
      val savedGeometry = geomWkt?.let(::odkGeometry)
      val newGeometry =
        savedGeometry
          ?: EntityShape.placeholder(
            type = if (isPolygonGeom) GeometryType.POLYGON else GeometryType.POINT,
            center = placeholderCenter,
          )
      val newGeoId = newGeometry.computeAgStackGeoId()
      // Measured from the geometry the form saved. A placeholder shape wasn't surveyed, so it
      // has no area or perimeter to record.
      val newMeasures = savedGeometry?.measures() ?: GeometryMeasures.NONE

      // Workflow status (`status`, `marker-symbol`, `marker-color`) comes only from the form's
      // `save_to` bindings; entities created without them show no status rather than a default.
      val entityProps = saveToProps.toMutableMap()

      val newEntity =
        GeospatialEntityItem(
          id = newEntId,
          label = finalEntLabel,
          datasetId = targetDataset,
          datasetName = targetDatasetName,
          layerId = layerId,
          geoId = newGeoId,
          geometry = newGeometry,
          areaHectares = newMeasures.areaHectares,
          perimeterMeters = newMeasures.perimeterMeters,
          colorHex = layerColorHex,
          properties = entityProps,
          submissions = listOf(newSubmission),
          typeNoun = form.targetTypeNoun,
          syncStatus = SyncStatus.UPLOADING,
          isFieldCreated = true,
        )

      val updatedEntities = listOf(newEntity) + entities
      surveyRepository.setEntities(updatedEntities)
      surveyRepository.updateSurvey(activeSurveyId) { item ->
        item.copy(
          entityCount = updatedEntities.size,
          thumbnail =
            SurveyThumbnailGenerator.updateFeatures(
              existing = item.thumbnail,
              surveyId = activeSurveyId,
              mapLayers = mapLayers,
              entities = updatedEntities,
            ),
        )
      }

      val newEntityMutation =
        MutationLogItem(
          id = "mut-create-ent-$newEntId",
          surveyId = activeSurveyId,
          operationKind = MutationOperationKind.CREATE_ENTITY,
          title = "Created entity $finalEntLabel",
          targetLabel = finalEntLabel,
          entityId = newEntId,
          submissionId = newSubId,
          actorName = signedInUserName,
          state = MutationSyncState.QUEUED,
          stateDetail = "Waiting to upload new entity",
          operationTimestamp = opTime,
          startedTimestamp = opTime,
          completedTimestamp = null,
          payloadSummary = "Created new entity via save_to",
        )
      val newSubmissionMutation =
        MutationLogItem(
          id = "mut-sub-$newSubId",
          surveyId = activeSurveyId,
          operationKind = MutationOperationKind.CREATE_SUBMISSION,
          title = resolvedTitle,
          targetLabel = finalEntLabel,
          entityId = newEntId,
          submissionId = newSubId,
          actorName = signedInUserName,
          state = MutationSyncState.UPLOADING,
          stateDetail = "Uploading",
          operationTimestamp = opTime,
          startedTimestamp = opTime,
          completedTimestamp = null,
          payloadSummary = "${extractedFields.size} responses",
        )
      mutationRepository.prependMutations(listOf(newEntityMutation, newSubmissionMutation))
      return FormSubmissionCompletionResult(
        submissionId = newSubId,
        selectedEntityId = newEntId,
        selectedSubmissionId = newSubId,
        notice = SubmissionNotice.ENTITY_CREATED.message(finalEntLabel),
      )
    }

    // 2. Handle standalone ("Log Only") form submissions without an attached entity
    if (entityId == null && !form.requiresEntity) {
      val newSubId = newId()
      val newStandaloneSubmission =
        SubmissionPreviewItem(
          id = newSubId,
          entityId = "",
          entityLabel = "",
          formId = form.id,
          formTitle = resolvedTitle,
          formVersion = resolvedVersion,
          collectorName = signedInUserName,
          collectorEmail = signedInUserEmail,
          clientUpdatedAt = savedAt,
          fields = extractedFields,
          syncStatus = SyncStatus.UPLOADING,
          location = userLatLng,
          locationAltitudeMeters = locationAltitudeMeters,
          locationAccuracyMeters = locationAccuracyMeters,
        )
      surveyRepository.setStandaloneSubmissions(
        listOf(newStandaloneSubmission) + standaloneSubmissions
      )
      val coordSummary = userGpsCoordinatesLabel.substringBefore(" (").trim()
      val newSubmissionMutation =
        MutationLogItem(
          id = "mut-sub-$newSubId",
          surveyId = activeSurveyId,
          operationKind = MutationOperationKind.CREATE_SUBMISSION,
          title = resolvedTitle,
          targetLabel =
            if (coordSummary.isNotBlank()) "Standalone Field Log ($coordSummary)"
            else "Standalone Field Log",
          entityId = "",
          submissionId = newSubId,
          actorName = signedInUserName,
          state = MutationSyncState.UPLOADING,
          stateDetail =
            "Uploading standalone submission (${extractedFields.size} fields) to Collect One Cloud",
          operationTimestamp = opTime,
          startedTimestamp = opTime,
          completedTimestamp = null,
          payloadSummary = "${extractedFields.size} fields • Standalone Field Log",
        )
      mutationRepository.prependMutations(listOf(newSubmissionMutation))
      return FormSubmissionCompletionResult(
        submissionId = newSubId,
        selectedEntityId = null,
        selectedSubmissionId = newSubId,
        notice = SubmissionNotice.STANDALONE_SUBMITTED.message(resolvedTitle, coordSummary),
      )
    }

    // 3. Update existing entity with submission and merged save_to properties
    val resolvedEntityId = entityId ?: return null
    val entity = entities.firstOrNull { it.id == resolvedEntityId } ?: return null
    val newSubId = newId()
    val newSubmission =
      SubmissionPreviewItem(
        id = newSubId,
        entityId = entity.id,
        entityLabel = entity.label,
        formId = form.id,
        formTitle = resolvedTitle,
        formVersion = resolvedVersion,
        collectorName = signedInUserName,
        collectorEmail = signedInUserEmail,
        clientUpdatedAt = savedAt,
        fields = extractedFields,
        targetTypeNoun = entity.typeNoun,
        syncStatus = SyncStatus.UPLOADING,
        location = userLatLng,
        locationAltitudeMeters = locationAltitudeMeters,
        locationAccuracyMeters = locationAccuracyMeters,
      )

    val previousMarkerSymbol = entity.markerSymbol
    val (fallbackMarkerSymbol, fallbackMarkerColor, fallbackStatus) =
      EntityWorkflowStep.after(previousMarkerSymbol)
    val nextStatus = saveToProps["status"] ?: fallbackStatus
    val nextMarkerSymbol = saveToProps["marker-symbol"] ?: fallbackMarkerSymbol
    val nextMarkerColor = saveToProps["marker-color"] ?: fallbackMarkerColor
    val updatedProperties =
      entity.properties.toMutableMap().apply {
        putAll(saveToProps)
        put("status", nextStatus)
        put("marker-symbol", nextMarkerSymbol)
        // Status color for the status chip only: map features keep their layer's color, so the
        // geometry `stroke` / `fill` styling isn't changed with the status.
        put("marker-color", nextMarkerColor)
      }

    val updatedGeometry = saveToProps["geometry"]?.let(::odkGeometry) ?: entity.geometry
    val updatedMeasures =
      if (updatedGeometry != entity.geometry) {
        updatedGeometry?.measures() ?: GeometryMeasures.NONE
      } else {
        GeometryMeasures(entity.areaHectares, entity.perimeterMeters)
      }
    val updatedGeoId =
      if (
        updatedGeometry != entity.geometry ||
          (updatedGeometry != null && !updatedGeometry.matchesAgStackGeoId(entity.geoId))
      ) {
        updatedGeometry.computeAgStackGeoId()
      } else {
        entity.geoId
      }
    val updatedSubmissions = listOf(newSubmission) + entity.submissions
    surveyRepository.upsertEntities(
      listOf(
        entity.copy(
          geoId = updatedGeoId,
          geometry = updatedGeometry,
          areaHectares = updatedMeasures.areaHectares,
          perimeterMeters = updatedMeasures.perimeterMeters,
          properties = updatedProperties,
          submissions = updatedSubmissions,
          syncStatus = deriveEntitySyncStatus(updatedSubmissions, fallback = SyncStatus.UPLOADING),
        )
      )
    )

    val newSubmissionMutation =
      MutationLogItem(
        id = "mut-sub-$newSubId",
        surveyId = activeSurveyId,
        operationKind = MutationOperationKind.CREATE_SUBMISSION,
        title = resolvedTitle,
        targetLabel = entity.label,
        entityId = entity.id,
        submissionId = newSubId,
        actorName = signedInUserName,
        state = MutationSyncState.UPLOADING,
        stateDetail = "Uploading",
        operationTimestamp = opTime,
        startedTimestamp = opTime,
        completedTimestamp = null,
        payloadSummary = "${extractedFields.size} responses",
      )
    val newEntityUpdateMutation =
      MutationLogItem(
        id = "mut-ent-$newSubId",
        surveyId = activeSurveyId,
        operationKind = MutationOperationKind.UPDATE_ENTITY,
        title =
          "Marked ${entity.typeNoun.ifBlank { entity.datasetName }.lowercase()} as $nextStatus",
        targetLabel = entity.label,
        entityId = entity.id,
        submissionId = newSubId,
        actorName = signedInUserName,
        state = MutationSyncState.QUEUED,
        stateDetail = "Waiting to upload",
        operationTimestamp = opTime,
        startedTimestamp = opTime,
        completedTimestamp = null,
        payloadSummary = "${entity.typeNoun.ifBlank { entity.datasetName }} status updated",
      )
    mutationRepository.prependMutations(listOf(newSubmissionMutation, newEntityUpdateMutation))

    return FormSubmissionCompletionResult(
      submissionId = newSubId,
      selectedEntityId = entity.id,
      selectedSubmissionId = null,
      notice =
        SubmissionNotice.ENTITY_SUBMITTED.message(
          resolvedTitle,
          entity.label,
          previousMarkerSymbol,
          nextMarkerSymbol,
          nextStatus,
        ),
      updateSelectedSubmissionId = false,
    )
  }

  companion object {
    const val ENTITY_REF_FIELD_PATH: String = "/data/target_entity"
  }
}
