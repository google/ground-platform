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
package org.openforis.collectone.app.ui.datacollection

import openforis.collectone.v1.forms.FormDef
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.SubmissionGeometryPolygon
import org.openforis.collectone.app.domain.model.SubmissionPreviewItem
import org.openforis.collectone.app.domain.model.accepts
import org.openforis.collectone.app.domain.model.recordingDataAbout
import org.openforis.collectone.app.domain.model.selectableEntities
import org.openforis.collectone.app.domain.model.targetEntities
import org.openforis.collectone.app.ui.map.DraftGeometry
import org.openforis.collectone.app.ui.map.FormGeometryOverlay
import org.openforis.collectone.app.ui.navigation.MainSurveyViewMode
import org.openforis.collectone.app.ui.text.UiText

/**
 * Outcomes of data collection actions that reach beyond the slice, applied by the app shell to the
 * map viewport, the dashboard, or the shell's own navigation.
 */
sealed interface DataCollectionEvent {
  /** The map should pan to [entity] (a feature picked at the `entityref` step). */
  data class MapRecenteredOnEntity(val entity: GeospatialEntityItem) : DataCollectionEvent

  /** The entity bottom sheet should expand (full details) or collapse (peek). */
  data class EntityBottomSheetExpanded(val expanded: Boolean) : DataCollectionEvent

  /** The `Layers` sheet should close (a record took over the map). */
  data object LayersSheetClosed : DataCollectionEvent

  /** The selected place (search result) should clear (a record took over the map). */
  data object PlaceSelectionCleared : DataCollectionEvent

  /** The available-forms sheet opened: the shell closes the navigation drawer. */
  data object FormsSheetOpened : DataCollectionEvent

  /**
   * A submission was opened for inspection: the dashboard shows the submissions pane and switches
   * its table to [tableDatasetId] (the parent feature's dataset) when given.
   */
  data class SubmissionOpened(val tableDatasetId: String?) : DataCollectionEvent

  /** The details surface returned to the selected feature's properties. */
  data object DetailsReturnedToProperties : DataCollectionEvent

  /** The mobile bottom sheet should show the searchable list again. */
  data object ListShown : DataCollectionEvent

  /** A form opened: the shell shows the Main Survey screen and closes the drawer. */
  data object FormOpened : DataCollectionEvent

  /** The active form closed (cancelled or submitted). */
  data object FormClosed : DataCollectionEvent

  /** A message to show in the active survey notice. */
  data class Notice(val message: UiText) : DataCollectionEvent
}

/**
 * Screen state of data collection: the selected record (map feature and / or submission) shown in
 * the entity bottom sheet and the dashboard's details card, the open form (its step flags, geometry
 * overlays, target feature, and `entityref` picker), and the web dashboard's draw-on-map session.
 *
 * [WebFormMapState.webMapDrawing] is UI infrastructure from `shared/ui`: the drawing host writes
 * map clicks into the active form runner owned by [DataCollectionViewModel]. The form's geometry
 * overlays and step flags are projected as immutable values on [OpenFormState] whenever the active
 * form runner emits a new state.
 */
data class DataCollectionUiState(
  /**
   * The active survey's records and Forms, from the local data store, and what the user may do with
   * them.
   */
  val survey: DataCollectionSurveyState = DataCollectionSurveyState(),
  /** The map feature and the submission that are selected. */
  val selection: RecordSelectionState = RecordSelectionState(),
  /** The Form being filled in, and how it was opened. */
  val openForm: OpenFormState = OpenFormState(),
  /**
   * The web dashboard's main map and form panel while a Form is open: drawing, framing, and focus.
   */
  val webMap: WebFormMapState = WebFormMapState(),
) {
  /** Forms collectors can start from the mobile app's entry points. */
  val mobileForms: List<FormPreviewItem>
    get() = survey.forms.filter { it.availability.includesMobile }

  /** Forms collectors can start from the web dashboard's entry points. */
  val webForms: List<FormPreviewItem>
    get() = survey.forms.filter { it.availability.includesWeb }

  /** All submissions (both entity-attached and standalone) in the active survey. */
  val allSubmissions: List<SubmissionPreviewItem>
    get() = survey.entities.flatMap { it.submissions } + survey.standaloneSubmissions

  val selectedEntity: GeospatialEntityItem?
    get() = selection.selectedEntityId?.let { id -> survey.entities.firstOrNull { it.id == id } }

  val selectedSubmission: SubmissionPreviewItem?
    get() = selection.selectedSubmissionId?.let { id -> allSubmissions.firstOrNull { it.id == id } }

  /** Whether a map feature or submission is selected. */
  val hasSelectedRecord: Boolean
    get() = selection.selectedEntityId != null || selection.selectedSubmissionId != null

  /** True when a form is open (the embedded runner or the web form panel). */
  val isDataCollectionFormOpen: Boolean
    get() = openForm.isFormOpen

  val activeDataCollectionEntity: GeospatialEntityItem?
    get() =
      openForm.activeDataCollectionEntityId?.let { id ->
        survey.entities.firstOrNull { it.id == id }
      }

  val activeDataCollectionForm: FormPreviewItem?
    get() =
      openForm.activeDataCollectionFormId?.let { id -> survey.forms.firstOrNull { it.id == id } }

  /**
   * The forms that request entities of [entity]'s dataset type and are available on the asking
   * platform: the web dashboard when [onWeb], otherwise the mobile app.
   */
  fun formsForEntity(entity: GeospatialEntityItem, onWeb: Boolean = false): List<FormPreviewItem> =
    survey.forms.recordingDataAbout(entity, onWeb)

  /**
   * Whether the organizer-defined action button for [form] is enabled on [entity]. Because all
   * forms are `1:N` with entities, any form targeting [entity]'s dataset is enabled.
   */
  fun isFormButtonEnabled(entity: GeospatialEntityItem, form: FormPreviewItem): Boolean =
    survey.canCollectData && form.accepts(entity)

  /** All map features in [form]'s target dataset (`form.targetDatasetId`). */
  fun allDatasetEntitiesForForm(form: FormPreviewItem): List<GeospatialEntityItem> =
    form.targetEntities(survey.entities)

  /** The map features in [form]'s target dataset that can accept a new submission for [form]. */
  fun eligibleEntitiesForForm(form: FormPreviewItem): List<GeospatialEntityItem> =
    form.selectableEntities(survey.entities, survey.canCollectData)

  /**
   * The selected map feature, when the open form is still waiting for its target (`entityref`) and
   * that feature can answer it: it is in the form's target dataset and accepts a new submission.
   * The web dashboard links the form to it, whether it was selected before or after the form
   * opened, instead of asking the collector to pick the feature already selected on the map.
   */
  val entityRefTargetFromSelection: GeospatialEntityItem?
    get() {
      val form = activeDataCollectionForm ?: return null
      if (!form.requiresEntity || activeDataCollectionEntity != null) return null
      return selectedEntity?.takeIf {
        it.datasetId == form.targetDatasetId && isFormButtonEnabled(it, form)
      }
    }

  /** Eligible map features for the open form. */
  val eligibleEntitiesForActiveForm: List<GeospatialEntityItem>
    get() = activeDataCollectionForm?.let { eligibleEntitiesForForm(it) } ?: emptyList()

  /**
   * Candidate features of the open form's target dataset filtered by
   * [OpenFormState.entityRefSearchQuery] (the `entityref` step's `List` picker).
   */
  val filteredEntityRefCandidates: List<GeospatialEntityItem>
    get() {
      val form = activeDataCollectionForm ?: return emptyList()
      val base = allDatasetEntitiesForForm(form)
      val q = openForm.entityRefSearchQuery.trim()
      if (q.isEmpty()) return base
      return base.filter { entity ->
        entity.label.contains(q, ignoreCase = true) ||
          entity.geoId.contains(q, ignoreCase = true) ||
          entity.datasetName.contains(q, ignoreCase = true) ||
          entity.properties.values.any { it.contains(q, ignoreCase = true) }
      }
    }

  /** True when the open form's current step is an `entityref` step (pick the target feature). */
  val isCurrentFormStepEntityRef: Boolean
    get() = openForm.isCurrentStepEntityRef

  /** True when the open form's current step holds a geometry question. */
  val isCurrentFormStepGeoPoint: Boolean
    get() = openForm.isCurrentStepGeometry

  /** True while the dashboard's main map is turning clicks into a geometry answer. */
  val isWebMapDrawing: Boolean
    get() = webMap.webMapDrawing?.isDrawing == true

  /** The geometry being drawn on the main map, for its overlay, or `null` when not drawing. */
  val webMapDraftGeometry: DraftGeometry?
    get() = webMap.webMapDrawing?.draftGeometry

  /**
   * Every geometry answer held by the open form (web dashboard), for the main map's in-flow
   * overlay: each `geopoint` / `geotrace` / `geoshape` field with a value, except the one being
   * drawn right now (the draft overlay shows that one). Empty when no form is open.
   */
  val webFormGeometries: List<FormGeometryOverlay>
    get() {
      val activePath = webMap.webMapDrawing?.activeDrawingPath
      return if (activePath == null) {
        openForm.formGeometryOverlays
      } else {
        openForm.formGeometryOverlays.filter { it.path != activePath }
      }
    }
}

/**
 * The active survey's records and Forms, from the local data store, and what the user may do with
 * them.
 */
data class DataCollectionSurveyState(
  val activeSurveyId: String = "",
  val activeSurveyTitle: String = "",
  val forms: List<FormPreviewItem> = emptyList(),
  val formDefs: List<FormDef> = emptyList(),
  val entities: List<GeospatialEntityItem> = emptyList(),
  /** Submissions recorded without an attached map feature (`entityId == ""`). */
  val standaloneSubmissions: List<SubmissionPreviewItem> = emptyList(),
  val submissionGeometries: List<SubmissionGeometryPolygon> = emptyList(),
  /** The signed-in collector's name, shown on standalone records. */
  val collectorName: String = "",
  /** Whether anyone who opens the active survey can view all submissions and map features. */
  val isActiveSurveyPublicData: Boolean = false,
  /** Whether anyone can collect data, but participants only see their own submissions. */
  val isActiveSurveyPrivateSubmissions: Boolean = false,
  /** Whether the current user is authorized to collect data in the active survey. */
  val canCollectData: Boolean = true,
  /**
   * Informed consent notice waiting for participant acceptance before opening a form, or `null`.
   */
  val pendingCollectorConsent: CollectorConsentPrompt? = null,
)

/** The map feature and the submission that are selected. */
data class RecordSelectionState(
  /** ID of the selected map feature (the entity bottom sheet / details card), or `null`. */
  val selectedEntityId: String? = null,
  /** ID of the submission open for inspection, or `null`. */
  val selectedSubmissionId: String? = null,
)

/** The Form being filled in, and how it was opened. */
data class OpenFormState(
  /** True when an active form runner is open (embedded runner on mobile or form panel on web). */
  val isFormOpen: Boolean = false,
  /** Title from the open form's definition, or empty when no form is open or it has no title. */
  val formTitle: String = "",
  /** True when the open form's current step is an `entityref` step (pick the target feature). */
  val isCurrentStepEntityRef: Boolean = false,
  /** True when the open form's current step holds a geometry question. */
  val isCurrentStepGeometry: Boolean = false,
  /**
   * All geometry answers held by the open form (unfiltered by active map drawing), projected from
   * the active form runner whenever its answers change.
   */
  val formGeometryOverlays: List<FormGeometryOverlay> = emptyList(),
  /** Target map feature of the open form, or `null` (not picked yet, or a standalone form). */
  val activeDataCollectionEntityId: String? = null,
  /** The Form that is open, or `null`. */
  val activeDataCollectionFormId: String? = null,
  /**
   * True when the open form was launched from the FAB / **Collect data** menu without a target
   * feature, so a form that needs one shows the `entityref` Map or List selector.
   */
  val wasFormLaunchedWithoutEntity: Boolean = false,
  /**
   * True once the open form's submission was recorded and the form shows its confirmation (the
   * mobile success screen) until [DataCollectionActions.dismissSubmissionConfirmation].
   */
  val isSubmissionConfirmationShown: Boolean = false,
  /** Whether the Available Forms sheet (mobile FAB) is open. */
  val isAvailableFormsSheetOpen: Boolean = false,
  /** Whether the discard-collected-data confirmation dialog is shown before closing the form. */
  val isConfirmingDiscard: Boolean = false,
  /** `Map` or `List` picker at the `entityref` step. */
  val entityRefSelectorViewMode: MainSurveyViewMode = MainSurveyViewMode.MAP,
  /** Search query of the `entityref` step's `List` picker. */
  val entityRefSearchQuery: String = "",
  /**
   * Incremented each time a map feature is picked at the `entityref` step, so the step's map frames
   * it again even when the same feature is picked twice.
   */
  val entityRefFramingEpoch: Long = 0L,
  /**
   * The workbench's custom XForms definition, run instead of a Form's built-in definition when a
   * form opens (`null` runs the built-in one).
   */
  val customFormDef: FormDef? = null,
)

/**
 * The web dashboard's main map and form panel while a Form is open: drawing, framing, and focus.
 */
data class WebFormMapState(
  /** Draw-on-map host for the open form's geometry questions (web dashboard). */
  val webMapDrawing: WebMapDrawingHost? = null,
  /** Bounds the dashboard's main map should frame next (**Zoom to fit**), or `null`. */
  val webMapFramingRequest: MapFramingRequest? = null,
  /** The question the web form panel should scroll to and highlight, or `null`. */
  val webFormFocusRequest: FormFocusRequest? = null,
)

/**
 * Just-in-time informed consent prompt shown once per survey before a participant starts collecting
 * data in a **Public data** survey or a survey with custom organizer consent terms.
 */
data class CollectorConsentPrompt(
  val surveyId: String,
  val surveyTitle: String,
  val isPublicData: Boolean,
  val customConsentText: String = "",
)
