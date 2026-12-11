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
package org.openforis.collectone.web.ui.surveyeditor

import org.jetbrains.compose.resources.StringResource
import org.openforis.collectone.app.domain.exporter.toEditorDataset
import org.openforis.collectone.app.domain.model.DomainMessage
import org.openforis.collectone.app.domain.model.ImpactEvent
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.app.domain.model.SurveyPlaceItem
import org.openforis.collectone.app.domain.model.editor.DatasetIssue
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.app.domain.model.editor.SharingSettings
import org.openforis.collectone.app.domain.model.editor.SurveyAccess
import org.openforis.collectone.app.domain.model.editor.SurveyDetails
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.app.domain.validation.EditorIssue
import org.openforis.collectone.app.domain.validation.EntityDatasetValidator
import org.openforis.collectone.app.domain.validation.FormEditorValidator
import org.openforis.collectone.app.domain.validation.SaveToValidator
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.web.domain.model.editor.SampleGenerationProgress
import org.openforis.collectone.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.web.domain.model.editor.SurveyUndoRedoStack
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.surveyeditor_read_only_archived
import org.openforis.collectone.web.resources.surveyeditor_read_only_closed
import org.openforis.collectone.web.resources.surveyeditor_regenerate_blocked
import org.openforis.collectone.web.resources.surveyeditor_republish
import org.openforis.collectone.web.resources.surveyeditor_save_changes
import org.openforis.collectone.web.resources.surveyeditor_survey_area_required
import org.openforis.collectone.web.ui.formeditor.FormLibraryContext
import org.openforis.collectone.web.ui.surveyoutcome.SurveyOutcomeCardState
import org.openforis.collectone.web.ui.text.EditorText

/**
 * Screen state of the Survey editor page (survey details, sharing, Forms, Map layers, and Data
 * tables), observed as an immutable snapshot.
 *
 * [draft] holds the edits; [opened] is the draft the editor started from, which unpublished edits
 * are compared against. Until the first edit both are the survey's live draft from the local data
 * store; from then on they're frozen until the edits are published or discarded.
 */
data class SurveyEditorUiState(
  val survey: SurveyEditorSurveyState = SurveyEditorSurveyState(),
  val context: SurveyEditorContextState = SurveyEditorContextState(),
  val session: SurveyEditorSessionState = SurveyEditorSessionState(),
  val sampling: SampleGenerationState = SampleGenerationState(),
) {
  /** Whether the survey is in draft mode and not yet published for field collection. */
  val isDraft: Boolean
    get() = survey.lifecycleState == SurveyLifecycleState.DRAFT

  /** Whether the survey is closed or archived, so edits are ignored until it's reopened. */
  val isReadOnly: Boolean
    get() =
      survey.lifecycleState == SurveyLifecycleState.CLOSED ||
        survey.lifecycleState == SurveyLifecycleState.ARCHIVED

  /**
   * Label of the primary header button that commits working changes and returns to the dashboard.
   */
  val saveActionLabel: StringResource
    get() = if (isDraft) Res.string.surveyeditor_save_changes else Res.string.surveyeditor_republish

  /** Why the survey can't be edited (e.g. "This survey is closed…"), or `null` if it can. */
  val readOnlyMessage: StringResource?
    get() =
      when (survey.lifecycleState) {
        SurveyLifecycleState.CLOSED -> Res.string.surveyeditor_read_only_closed
        SurveyLifecycleState.ARCHIVED -> Res.string.surveyeditor_read_only_archived
        else -> null
      }

  val details: SurveyDetails
    get() = survey.draft.details

  val sharing: SharingSettings
    get() = survey.draft.sharing

  val forms: List<SurveyEditorForm>
    get() = survey.draft.forms

  val datasets: List<EntityDataset>
    get() = survey.draft.datasets

  /**
   * Whether the draft differs from the opened survey. The key counter is ignored, so adding and
   * then deleting an item doesn't count as a change.
   */
  val hasUnpublishedChanges: Boolean
    get() = survey.draft.copy(nextKeyId = 0) != survey.opened.copy(nextKeyId = 0)

  /** Problems in the survey details (e.g. a missing survey area). */
  val detailsIssues: List<StringResource>
    get() {
      val area = details.surveyArea
      return if (area == null || area.parts.isEmpty()) {
        listOf(Res.string.surveyeditor_survey_area_required)
      } else {
        emptyList()
      }
    }

  /**
   * Problems in the sharing settings (e.g. an organization-only policy without an organization).
   */
  val sharingIssues: List<DomainMessage>
    get() = SurveyAccess.issues(sharing, details.organizationId)

  /**
   * Number of validation issues across survey details, sharing, and all Forms, Map layers, and Data
   * tables.
   */
  val issueCount: Int
    get() =
      detailsIssues.size +
        sharingIssues.size +
        forms.sumOf { formIssues(it).size } +
        datasets.sumOf { datasetIssueCount(it) }

  /**
   * Whether the draft can be saved/published: the survey is editable (draft or published, not
   * closed or archived), and the draft has uncommitted changes and no validation issues.
   */
  val canPublish: Boolean
    get() = !isReadOnly && hasUnpublishedChanges && issueCount == 0 && !session.isSaving

  val mapLayers: List<EntityDataset>
    get() = datasets.filter { it.kind == DatasetKind.MAP_LAYER }

  val dataTables: List<EntityDataset>
    get() = datasets.filter { it.kind == DatasetKind.DATA_TABLE }

  val selectedForm: SurveyEditorForm?
    get() = (session.section as? SurveyEditorSection.Form)?.let { s -> form(s.key) }

  val selectedDataset: EntityDataset?
    get() = (session.section as? SurveyEditorSection.Dataset)?.let { s -> dataset(s.key) }

  fun form(key: String): SurveyEditorForm? = forms.firstOrNull { it.key == key }

  fun dataset(key: String): EntityDataset? = datasets.firstOrNull { it.key == key }

  /** The survey's Map layers and Data tables as seen by the save-to logic of Form [formKey]. */
  fun datasetCatalog(formKey: String): List<EditorDataset> = datasets.map {
    it.toEditorDataset(formKey, forms)
  }

  /**
   * Validation issues of every Form of [SurveyEditorSurveyState.draft], by Form key. Validating is
   * costly, so it runs once per state rather than on every [formIssues] call; being derived from
   * [SurveyEditorSurveyState.draft], it stays correct for copies with another draft.
   */
  private val formIssuesByKey: Map<String, List<EditorIssue>> by lazy {
    forms.associate { it.key to validateForm(it) }
  }

  /** Validation issues of [entry]'s Form, including its save-to logic. */
  fun formIssues(entry: SurveyEditorForm): List<EditorIssue> =
    formIssuesByKey[entry.key]?.takeIf { form(entry.key) === entry } ?: validateForm(entry)

  private fun validateForm(entry: SurveyEditorForm): List<EditorIssue> {
    val catalog = datasetCatalog(entry.key)
    return FormEditorValidator.validate(entry.form, catalog) +
      SaveToValidator.validate(entry.form, catalog)
  }

  /**
   * Validation issues of every dataset of [SurveyEditorSurveyState.draft], by dataset key.
   * Validating scans every row and property, so it runs once per state rather than on every
   * [datasetIssues] call; being derived from [SurveyEditorSurveyState.draft], it stays correct for
   * copies with another draft.
   */
  private val datasetIssuesByKey: Map<String, List<DatasetIssue>> by lazy {
    val allIds = datasets.map { it.id }
    datasets.associate {
      it.key to EntityDatasetValidator.validate(it, allIds, context.lazyLoadedProperties)
    }
  }

  /**
   * Validation issues of [dataset]. Its last sample generation error, if any, isn't included; see
   * [generationError] and [datasetIssueCount].
   */
  fun datasetIssues(dataset: EntityDataset): List<DatasetIssue> =
    datasetIssuesByKey[dataset.key]?.takeIf { dataset(dataset.key) === dataset }
      ?: EntityDatasetValidator.validate(
        dataset,
        datasets.map { it.id },
        context.lazyLoadedProperties,
      )

  /** Whether dataset [key] has an edit on its undo stack and the survey is editable. */
  fun canUndoDataset(key: String): Boolean =
    !isReadOnly && session.datasetUndoRedo[key]?.canUndo == true

  /** Whether dataset [key] has a rewound edit on its redo stack and the survey is editable. */
  fun canRedoDataset(key: String): Boolean =
    !isReadOnly && session.datasetUndoRedo[key]?.canRedo == true

  /** Number of validation issues of [dataset], plus its last sample generation error, if any. */
  fun datasetIssueCount(dataset: EntityDataset): Int =
    datasetIssues(dataset).size + if (dataset.key in sampling.generationErrors) 1 else 0

  /** Forms whose submissions update features of [dataset]. */
  fun formsUpdating(dataset: EntityDataset): List<SurveyEditorForm> = forms.filter {
    val saveTo = it.form.saveTo
    saveTo.mode == SaveToMode.UPDATE && saveTo.targetDatasetId == dataset.id
  }

  // --- Sample plots ---

  /** Polygon Map layers that can provide strata (generated sample plots and form layers can't). */
  val strataLayers: List<EntityDataset>
    get() = mapLayers.filter {
      it.geometryType == GeometryType.POLYGON &&
        !it.isGenerated &&
        it.linkedFormKey == null &&
        formsUpdating(it).isEmpty() &&
        it.rows.isNotEmpty()
    }

  /** Whether sample plots can be generated: there's a survey area or a polygon Map layer. */
  val canGenerateSamplePlots: Boolean
    get() = !details.surveyArea?.parts.isNullOrEmpty() || strataLayers.isNotEmpty()

  /** The last generation error for dataset [key], if any. */
  fun generationError(key: String): EditorText? = sampling.generationErrors[key]

  /** Number of submissions that reference [dataset]'s features. */
  fun submissionsReferencing(dataset: EntityDataset): Int =
    survey.submissionCountByDatasetId[dataset.id] ?: 0

  /** Why [dataset]'s sample plots can't be regenerated, or `null` if they can. */
  fun regenerateBlockedReason(dataset: EntityDataset): EditorText? {
    if (dataset.generator?.lastRun == null) return null
    val n = submissionsReferencing(dataset)
    if (n == 0) return null
    return regenerateBlockedText(n)
  }

  // --- Organizations ---

  fun organization(organizationId: String?): Organization? = organizationId?.let { id ->
    context.organizations.firstOrNull { it.id == id }
  }

  /** Organizations the signed-in user is an active member of. */
  val signedInUserOrganizations: List<Organization>
    get() = context.organizations.filter { it.isMember(context.signedInUserEmail) }

  companion object {
    /** Default width of the Survey editor's left-hand navigation panel, in dp. */
    const val DEFAULT_SIDE_PANEL_WIDTH_DP = 280f

    /** Narrowest the Survey editor's left-hand navigation panel can be dragged, in dp. */
    const val MIN_SIDE_PANEL_WIDTH_DP = 240f

    /** Widest the Survey editor's left-hand navigation panel can be dragged, in dp. */
    const val MAX_SIDE_PANEL_WIDTH_DP = 560f
  }
}

/** The survey being edited: its draft, and what the local data store says about it. */
data class SurveyEditorSurveyState(
  /** ID of the survey being edited (the active survey). */
  val surveyId: String = "",
  /** The draft the editor opened, which unpublished edits are compared against. */
  val opened: SurveyEditorDraft = SurveyEditorDraft.blank(surveyId = ""),
  /** The draft being edited. */
  val draft: SurveyEditorDraft = opened,
  /** Lifecycle state of the survey; closed and archived surveys are read-only. */
  val lifecycleState: SurveyLifecycleState = SurveyLifecycleState.PUBLISHED,
  /** When the survey was closed (ISO 8601 UTC), or `null` while it's published. */
  val closedAt: String? = null,
  /**
   * Whether the signed-in user can manage the survey (close, archive, or reopen it); see
   * [SurveyAccess.canManage].
   */
  val canManageSurvey: Boolean = false,
  /** "Data was used" events recorded for the survey, newest first (the Activity list). */
  val activity: List<ImpactEvent> = emptyList(),
  /** Submissions that reference each dataset's features, by dataset ID. */
  val submissionCountByDatasetId: Map<String, Int> = emptyMap(),
)

/** What the editor offers around the survey: organizations, places, and the library. */
data class SurveyEditorContextState(
  /** All organizations, for the survey's organization picker and header. */
  val organizations: List<Organization> = emptyList(),
  val signedInUserEmail: String = "",
  /**
   * The local gazetteer, searched by the survey area picker; empty where a live geocoder answers
   * place searches instead.
   */
  val localPlaces: List<SurveyPlaceItem> = emptyList(),
  /**
   * The survey's resolved library (Purpose Packs, templates, and concepts), who may add to it, and
   * its purposes' concepts.
   */
  val library: FormLibraryContext = FormLibraryContext(),
  /** Whether remote map-layer entity properties are lazy-loaded on scroll rather than all local. */
  val lazyLoadedProperties: Boolean = false,
)

/**
 * The editing session: what is open, what is unsaved, and what the editor is telling the organizer.
 */
data class SurveyEditorSessionState(
  /** Whether [draft] holds edits made since [opened] (even ones that cancel out). */
  val isDirty: Boolean = false,
  /**
   * Whether the editor is prompting the organizer to continue editing or discard a previous unsaved
   * working copy.
   */
  val isPromptingWorkingCopy: Boolean = false,
  /** Whether the draft is being published to the local data store. */
  val isSaving: Boolean = false,
  val section: SurveyEditorSection = SurveyEditorSection.Details,
  /**
   * Width of the editor's left-hand navigation panel, in dp; always within
   * [SurveyEditorUiState.MIN_SIDE_PANEL_WIDTH_DP]..[SurveyEditorUiState.MAX_SIDE_PANEL_WIDTH_DP].
   */
  val sidePanelWidthDp: Float = SurveyEditorUiState.DEFAULT_SIDE_PANEL_WIDTH_DP,
  /**
   * Notice about a side effect of the last organization change (the general access policy was
   * changed back to "Restricted"), or `null`.
   */
  val organizationNotice: EditorText? = null,
  /** The "What happened with this data?" card shown after closing the survey, or `null`. */
  val outcomeCard: SurveyOutcomeCardState? = null,
  /** Per-dataset undo/redo stacks for Map layer and Data table edits in this session. */
  val datasetUndoRedo: Map<String, SurveyUndoRedoStack> = emptyMap(),
)

/** Sample plot generation: the one in progress, and the last error per dataset. */
data class SampleGenerationState(
  /** The sample generation in progress, if any. */
  val generation: SampleGenerationProgress? = null,
  /** Last generation error per dataset key, shown as a dataset issue until the next attempt. */
  val generationErrors: Map<String, EditorText> = emptyMap(),
)

/** One-off outcomes of Survey editor actions that the app shell applies outside this slice. */
sealed interface SurveyEditorEvent {
  /** The draft was published to the local data store; the shell leaves the editor. */
  data object Published : SurveyEditorEvent

  /** Unpublished edits were discarded and the editor closed; the shell leaves the editor. */
  data object Closed : SurveyEditorEvent

  /** The survey was moved to Trash; the shell leaves the editor and the survey's pages. */
  data object Deleted : SurveyEditorEvent
}

/** Why sample plots that [submissions] submissions reference can't be regenerated. */
internal fun regenerateBlockedText(submissions: Int): EditorText =
  EditorText.Plural(Res.plurals.surveyeditor_regenerate_blocked, submissions)
