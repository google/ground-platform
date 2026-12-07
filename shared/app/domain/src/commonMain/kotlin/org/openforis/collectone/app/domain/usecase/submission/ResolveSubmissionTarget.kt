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

import openforis.collectone.v1.forms.FormDef
import openforis.collectone.v1.forms.RecordInstance
import org.openforis.collectone.app.domain.model.AnswerDisplay
import org.openforis.collectone.app.domain.model.AuthProfile
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.FormRunner
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.Measurement
import org.openforis.collectone.app.domain.model.MeasurementUnitSystem
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.SurveyMapAnchor
import org.openforis.collectone.app.domain.repository.DeviceLocationSnapshot
import org.openforis.collectone.app.domain.repository.SurveyRepository
import org.openforis.collectone.app.domain.usecase.LaunchFormUseCase
import org.openforis.collectone.app.domain.usecase.ResolveFormDefForLaunchUseCase
import org.openforis.collectone.core.forms.model.EntityState
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.map.LatLng

/** Normalized device location carried through the submission completion pipeline. */
internal data class SubmissionLocation(
  val rawCoordinates: String,
  val normalizedX: Float,
  val normalizedY: Float,
  val gnssAccuracy: Measurement?,
  val latLng: LatLng? = null,
  val altitudeMeters: Double? = null,
  val accuracyMeters: Double? = null,
) {
  /** Altitude in meters only when real coordinates are present; `null` without a live fix. */
  val recordedAltitudeMeters: Double?
    get() = if (latLng != null) altitudeMeters else null

  /** Accuracy in meters only when real coordinates are present; `null` without a live fix. */
  val recordedAccuracyMeters: Double?
    get() = if (latLng != null) accuracyMeters else null

  /** Raw coordinates string with any trailing parenthesized accuracy suffix stripped. */
  fun coordinatesWithoutAccuracySuffix(): String = rawCoordinates.substringBefore(" (").trim()

  /** Placeholder geometry center for newly created entities that did not save a geometry. */
  fun placeholderCenter(surveyId: String): LatLng =
    latLng
      ?: SurveyMapAnchor.forSurvey(surveyId)
        .toLatLng(normalizedX.toDouble(), normalizedY.toDouble())

  companion object {
    fun from(
      snapshot: DeviceLocationSnapshot,
      unitSystem: MeasurementUnitSystem,
    ): SubmissionLocation =
      SubmissionLocation(
        rawCoordinates = snapshot.coordinatesLabel,
        normalizedX = snapshot.normalizedX,
        normalizedY = snapshot.normalizedY,
        gnssAccuracy = snapshot.gnssAccuracyMeters?.let(unitSystem::gnssAccuracy),
        latLng = snapshot.latLngOrNull(),
        altitudeMeters = snapshot.altitudeMeters,
        accuracyMeters = snapshot.gnssAccuracyMeters,
      )
  }
}

/** Normalized submission request passed to the internal completion collaborators. */
internal data class SubmissionRequest(
  val recordInstance: RecordInstance,
  val entityStates: List<EntityState> = emptyList(),
  val formRunner: FormRunner? = null,
  val customFormDef: FormDef? = null,
  val activeFormId: String? = null,
  val activeEntityId: String? = null,
  val selectedEntityId: String? = null,
  val wasFormLaunchedWithoutEntity: Boolean = false,
  val collector: AuthProfile,
  val location: SubmissionLocation,
)

/** Active survey data read at the start of a submission transaction. */
internal data class SurveySnapshot(
  val surveyId: String,
  val entities: List<GeospatialEntityItem>,
  val mapLayers: List<MapLayerItem>,
  val standaloneSubmissions: List<SubmissionPreviewItem>,
)

/** How a resolved submission applies to the active survey. */
internal sealed interface SubmissionTargetMode {
  /** Creates a new geospatial entity and attaches the submission to it. */
  data class CreateEntity(
    val datasetId: String,
    val datasetName: String,
    val createState: EntityState?,
  ) : SubmissionTargetMode

  /** Records a standalone ("Log Only") submission without an attached entity. */
  data object Standalone : SubmissionTargetMode

  /** Appends the submission to an existing [entity] and updates its properties and status. */
  data class UpdateEntity(val entity: GeospatialEntityItem) : SubmissionTargetMode
}

/** Fully resolved survey, form, entity states, and completion mode for a submission. */
internal data class ResolvedSubmissionTarget(
  val snapshot: SurveySnapshot,
  val form: FormPreviewItem,
  val resolvedFormDef: FormDef,
  val entityStates: List<EntityState>,
  val mode: SubmissionTargetMode,
) {
  val resolvedTitle: String
    get() = resolvedFormDef.title.ifBlank { form.title }

  val resolvedVersion: String
    get() = resolvedFormDef.version.ifBlank { form.version }
}

/** Result of [ResolveSubmissionTarget.resolve]. */
internal sealed interface TargetResolution {
  data class Resolved(val target: ResolvedSubmissionTarget) : TargetResolution

  data class Failure(val outcome: SubmissionCompletionOutcome) : TargetResolution
}

/**
 * Resolves the active survey, form definition, target dataset, entity states, and target entity /
 * completion mode for an incoming [SubmissionRequest].
 */
internal class ResolveSubmissionTarget(
  private val surveyRepository: SurveyRepository,
  private val answerDisplay: AnswerDisplay,
  private val resolveFormDefForLaunchUseCase: ResolveFormDefForLaunchUseCase,
) {
  suspend fun resolve(request: SubmissionRequest): TargetResolution {
    val activeSurveyId = surveyRepository.getActiveSurveyId()
    if (activeSurveyId.isBlank()) {
      return TargetResolution.Failure(SubmissionCompletionOutcome.MissingSurvey)
    }

    val entities = surveyRepository.getEntities()
    val forms = surveyRepository.getForms()
    val mapLayers = surveyRepository.getMapLayers()
    val standaloneSubmissions = surveyRepository.getStandaloneSubmissions()

    val resolvedEntityStates = resolveEntityStates(request.entityStates, request.formRunner)
    val selectedEntity =
      request.selectedEntityId?.let { id -> entities.firstOrNull { it.id == id } }
    val form =
      resolveForm(
        forms = forms,
        activeFormId = request.activeFormId,
        selectedEntity = selectedEntity,
      )
        ?: return TargetResolution.Failure(
          SubmissionCompletionOutcome.FormNotFound(request.activeFormId)
        )

    val surveyConfig = surveyRepository.getSurveyConfig(activeSurveyId)
    val resolvedFormDef =
      request.formRunner?.formState?.formDef
        ?: resolveFormDefForLaunchUseCase(
          customFormDef = request.customFormDef,
          form = form,
          surveyConfig = surveyConfig,
        )

    val entityRefFromForm = resolveEntityRefFromForm(request.formRunner)
    val entityId = resolveEntityId(request, entityRefFromForm, entities)
    val createEntityState = resolvedEntityStates.firstOrNull { it.shouldCreate }
    val mode =
      resolveMode(
        entityId = entityId,
        createEntityState = createEntityState,
        form = form,
        entities = entities,
      )

    return when (mode) {
      is ModeResolution.Matched ->
        TargetResolution.Resolved(
          ResolvedSubmissionTarget(
            snapshot =
              SurveySnapshot(
                surveyId = activeSurveyId,
                entities = entities,
                mapLayers = mapLayers,
                standaloneSubmissions = standaloneSubmissions,
              ),
            form = form,
            resolvedFormDef = resolvedFormDef,
            entityStates = resolvedEntityStates,
            mode = mode.mode,
          )
        )
      is ModeResolution.Failed -> TargetResolution.Failure(mode.outcome)
    }
  }

  private fun resolveEntityStates(
    entityStates: List<EntityState>,
    formRunner: FormRunner?,
  ): List<EntityState> {
    if (entityStates.isNotEmpty() || formRunner == null) return entityStates
    val finalization = formRunner.finalizeForm()
    return if (finalization is FinalizationResult.Success) {
      finalization.entityStates
    } else {
      formRunner.formState.entityStates
    }
  }

  private fun resolveEntityRefFromForm(formRunner: FormRunner?): String? {
    val fieldStates = formRunner?.formState?.fieldStates ?: return null
    val entityRefFieldState =
      LaunchFormUseCase.ENTITY_REFERENCE_PATHS.firstNotNullOfOrNull { path -> fieldStates[path] }
    return entityRefFieldState
      ?.takeIf { !it.isEmpty }
      ?.let { answerDisplay.displayValue(it.value, it.dataType).trim() }
      ?.takeIf { it.isNotBlank() }
  }

  private fun resolveForm(
    forms: List<FormPreviewItem>,
    activeFormId: String?,
    selectedEntity: GeospatialEntityItem?,
  ): FormPreviewItem? {
    val formId =
      activeFormId
        ?: selectedEntity?.let { ent ->
          forms.firstOrNull { it.targetDatasetId == ent.datasetId }?.id
        }
        ?: forms.firstOrNull()?.id
        ?: return null
    return forms.firstOrNull { it.id == formId } ?: forms.firstOrNull()
  }

  private fun resolveEntityId(
    request: SubmissionRequest,
    entityRefFromForm: String?,
    entities: List<GeospatialEntityItem>,
  ): String? {
    val explicitId = request.activeEntityId ?: entityRefFromForm
    if (explicitId != null) return explicitId
    if (request.wasFormLaunchedWithoutEntity) return null
    return request.selectedEntityId ?: entities.firstOrNull()?.id
  }

  private fun resolveMode(
    entityId: String?,
    createEntityState: EntityState?,
    form: FormPreviewItem,
    entities: List<GeospatialEntityItem>,
  ): ModeResolution =
    when {
      shouldCreateEntity(entityId, createEntityState, form) -> {
        val datasetId =
          createEntityState?.dataset?.takeIf { it.isNotBlank() }
            ?: form.targetDatasetId.ifBlank { DEFAULT_DATASET_ID }
        val datasetName = form.targetDatasetName.ifBlank { datasetId.replace('_', ' ') }
        ModeResolution.Matched(
          SubmissionTargetMode.CreateEntity(
            datasetId = datasetId,
            datasetName = datasetName,
            createState = createEntityState,
          )
        )
      }
      entityId == null && !form.requiresEntity ->
        ModeResolution.Matched(SubmissionTargetMode.Standalone)
      entityId == null ->
        ModeResolution.Failed(SubmissionCompletionOutcome.MissingRequiredEntity(form.id))
      else -> {
        val entity = entities.firstOrNull { it.id == entityId }
        if (entity != null) {
          ModeResolution.Matched(SubmissionTargetMode.UpdateEntity(entity))
        } else {
          ModeResolution.Failed(SubmissionCompletionOutcome.TargetEntityNotFound(entityId))
        }
      }
    }

  private fun shouldCreateEntity(
    entityId: String?,
    createEntityState: EntityState?,
    form: FormPreviewItem,
  ): Boolean {
    if (entityId != null) return false
    val createsImplicitly = form.targetDatasetId.isNotBlank() && !form.requiresEntity
    return createEntityState != null || createsImplicitly
  }

  private sealed interface ModeResolution {
    data class Matched(val mode: SubmissionTargetMode) : ModeResolution

    data class Failed(val outcome: SubmissionCompletionOutcome) : ModeResolution
  }

  private companion object {
    const val DEFAULT_DATASET_ID = "locations"
  }
}
