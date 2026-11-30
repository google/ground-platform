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
package org.openforis.collectone.v2.web.domain.model.editor

import org.openforis.collectone.v2.app.domain.model.DomainMessage
import org.openforis.collectone.v2.app.domain.model.ImpactEvent
import org.openforis.collectone.v2.app.domain.model.LibraryConcept
import org.openforis.collectone.v2.app.domain.model.SurveyLifecycleState
import org.openforis.collectone.v2.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.v2.app.domain.model.editor.FormPreviewTarget
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft

/** The part of a survey the Survey editor shows: its details, its sharing, a Form, or a dataset. */
sealed interface SurveyEditorSection {
  data object Details : SurveyEditorSection

  data object Sharing : SurveyEditorSection

  data class Form(val key: String) : SurveyEditorSection

  data class Dataset(val key: String) : SurveyEditorSection
}

/** What is stored about the active survey, as the Survey editor reads it. */
data class ActiveSurveyDraft(
  val surveyId: String = "",
  /** The survey's saved design. */
  val saved: SurveyEditorDraft = SurveyEditorDraft.blank(surveyId = ""),
  /** The survey's stored unsaved edits, or `null` if it has none. */
  val workingCopy: SurveyEditorDraft? = null,
  /** The number of submissions of each dataset, by dataset ID. */
  val submissionCounts: Map<String, Int> = emptyMap(),
  /** The survey's list entry (lifecycle state and outcome), or `null` if it isn't stored. */
  val survey: SurveyPreviewItem? = null,
  /** "Data was used" events of the survey, newest first. */
  val activity: List<ImpactEvent> = emptyList(),
)

/** A question of a just-imported Form that matches a dictionary concept. */
data class ImportMatch(
  val questionKey: String,
  val questionLabel: String,
  val concept: LibraryConcept,
  /** Where the concept comes from: its organization's name or its vocabulary. */
  val sourceLabel: String,
  /** Whether the match is exact or near-exact (pre-checked). */
  val isStrong: Boolean,
  val isChecked: Boolean = isStrong,
)

/**
 * What the editor of one Form shows and remembers that other parts of the console also read and
 * change: the selection, the preview target, the Form's undo and redo history, and the concepts on
 * offer for a just-imported Form.
 */
data class FormEditingState(
  /** Key of the selected question, or `null` when a section or the Form's settings are open. */
  val selectedKey: String? = null,
  /** ID of the section open for editing, or `null`. */
  val selectedSectionId: String? = null,
  val selectedLanguage: String? = null,
  val previewTarget: FormPreviewTarget = FormPreviewTarget.MOBILE,
  val undoRedo: SurveyUndoRedoStack = SurveyUndoRedoStack(),
  /** Concepts suggested for the unlinked questions of the Form, after it was imported. */
  val importMatches: List<ImportMatch> = emptyList(),
)

/** Why the sample plots of a layer couldn't be generated. */
sealed interface SampleGenerationFailure {
  /** Another generation is still running. */
  data object AlreadyGenerating : SampleGenerationFailure

  /** The survey is closed or archived ([state]), so its draft can't change. */
  data class SurveyReadOnly(val state: SurveyLifecycleState) : SampleGenerationFailure

  /** The draft has no such layer. */
  data object LayerMissing : SampleGenerationFailure

  /** The design or its sampling area doesn't allow it; [message] says why. */
  data class Message(val message: DomainMessage) : SampleGenerationFailure

  /** The sampling engine can't satisfy the design, as its [explanation] (a sentence) says. */
  data class DesignRejected(val explanation: String) : SampleGenerationFailure

  /** The design produced [totalPlots] plots, more than the [limit] that applies to the survey. */
  data class QuotaExceeded(val totalPlots: Int, val limit: Int) : SampleGenerationFailure
}

/** How generating the sample plots of a layer of the draft ended. */
sealed interface DraftSampleGenerationResult {
  data class Generated(val plotCount: Int) : DraftSampleGenerationResult

  /** Stopped by a cancel request; existing plots are unchanged. */
  data object Cancelled : DraftSampleGenerationResult

  /** The design couldn't be generated; existing plots are unchanged. */
  data class Failed(val failure: SampleGenerationFailure) : DraftSampleGenerationResult

  /** Regeneration isn't allowed: [submissions] submissions reference the layer's plots. */
  data class Blocked(val submissions: Int) : DraftSampleGenerationResult
}

/** Why the editor changed something of the draft by itself, for the organizer to read. */
sealed interface SurveyDraftNotice {
  /** Moving the survey out of its organization restricted who can open it. */
  data object AccessRestrictedWithoutOrganization : SurveyDraftNotice

  /** The draft exceeds a quota of its organization; [message] says which. */
  data class QuotaExceeded(val message: DomainMessage) : SurveyDraftNotice
}

/**
 * One editing session of a survey's draft: the working copy being edited and what goes with it. It
 * isn't stored; the working copy is autosaved while it's edited.
 */
data class SurveyDraftEditingSession(
  /** Survey the session belongs to; a different active survey starts a fresh session. */
  val surveyId: String? = null,
  /** The draft the edits started from, or `null` while the editor shows the saved draft. */
  val opened: SurveyEditorDraft? = null,
  /** The edited draft, or `null` while the editor shows the saved draft. */
  val draft: SurveyEditorDraft? = null,
  /**
   * Whether the editor is prompting the organizer to continue editing or discard a previous unsaved
   * working copy.
   */
  val isPromptingWorkingCopy: Boolean = false,
  /** Whether the draft is being saved; autosave and discarding are paused meanwhile. */
  val isSaving: Boolean = false,
  val section: SurveyEditorSection = SurveyEditorSection.Details,
  val notice: SurveyDraftNotice? = null,
  /** The undo and redo history of each dataset edited in this session, by dataset key. */
  val datasetUndoRedo: Map<String, SurveyUndoRedoStack> = emptyMap(),
  /** The running sample plot generation's progress, or `null` while none is running. */
  val generation: SampleGenerationProgress? = null,
  /** Why the last sample plot generation of a layer failed, by dataset key. */
  val generationErrors: Map<String, SampleGenerationFailure> = emptyMap(),
  /** The editing state of each Form whose editor was opened in this session, by Form key. */
  val forms: Map<String, FormEditingState> = emptyMap(),
) {
  /** Whether [active] is the survey of this session (a session without a survey follows it). */
  fun matches(active: ActiveSurveyDraft): Boolean = surveyId == null || surveyId == active.surveyId

  /** This session's edits, or `null` while it shows the saved draft of [active]. */
  private fun edits(active: ActiveSurveyDraft): SurveyDraftEditingSession? = takeIf {
    it.surveyId == active.surveyId || it.surveyId != null
  }

  /** The survey being edited: the session's, or [active] before the session has one. */
  fun surveyId(active: ActiveSurveyDraft): String =
    surveyId?.takeIf { it.isNotBlank() } ?: active.surveyId

  /** The draft under edit, or the saved draft of [active] until the first edit. */
  fun draft(active: ActiveSurveyDraft): SurveyEditorDraft = edits(active)?.draft ?: active.saved

  /** The draft the edits started from, or the saved draft of [active] until the first edit. */
  fun opened(active: ActiveSurveyDraft): SurveyEditorDraft = edits(active)?.opened ?: active.saved

  /**
   * Whether the draft can't be edited because [active], the session's survey, is closed or
   * archived. A session that runs ahead of the store (its survey isn't the active one yet) is
   * editable.
   */
  fun isReadOnly(active: ActiveSurveyDraft): Boolean = readOnlyState(active) != null

  /** The lifecycle state that makes the draft read-only (see [isReadOnly]), or `null`. */
  fun readOnlyState(active: ActiveSurveyDraft): SurveyLifecycleState? =
    active.survey?.state?.takeIf {
      matches(active) && (it == SurveyLifecycleState.CLOSED || it == SurveyLifecycleState.ARCHIVED)
    }

  /**
   * The number of submissions that reference the features of dataset [datasetId] of this session's
   * survey; 0 while [active] isn't that survey yet.
   */
  fun submissionsReferencing(active: ActiveSurveyDraft, datasetId: String): Int =
    active.submissionCounts.takeIf { matches(active) }?.get(datasetId) ?: 0

  /** This session with the undo and redo history of every Form emptied. */
  fun withoutFormUndoRedo(): SurveyDraftEditingSession =
    copy(forms = forms.mapValues { (_, form) -> form.copy(undoRedo = form.undoRedo.clear()) })
}

/** A draft with the section and notice the editor shows with it, as one edit changes them. */
data class SurveyDraftEdit(
  val draft: SurveyEditorDraft,
  val section: SurveyEditorSection,
  val notice: SurveyDraftNotice?,
)
