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
package org.openforis.collectone.web.ui.formeditor

import org.openforis.collectone.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.app.domain.model.editor.ChoiceSource
import org.openforis.collectone.app.domain.model.editor.EditorDataset
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorFormTemplates
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.FlowEdge
import org.openforis.collectone.app.domain.model.editor.FormFlowGraph
import org.openforis.collectone.app.domain.model.editor.FormIds
import org.openforis.collectone.app.domain.model.editor.SaveToRules
import org.openforis.collectone.app.domain.model.editor.estimatedMinutes
import org.openforis.collectone.app.domain.model.editor.longestPathQuestionCount
import org.openforis.collectone.app.domain.validation.EditorIssue
import org.openforis.collectone.app.domain.validation.FormEditorValidator
import org.openforis.collectone.app.domain.validation.SaveToValidator
import org.openforis.collectone.core.forms.model.FormDefinition
import org.openforis.collectone.web.domain.model.editor.SurveyEditorMutation

/**
 * Screen state of the Form editor page: the [EditorForm] under edit, the selected screen, and the
 * in-browser flow preview session, observed as an immutable snapshot.
 *
 * [datasets] lists the survey's Map layers and Data tables, which the Form's save-to logic adds
 * features to or updates.
 */
data class FormEditorUiState(
  // --- Data ---
  val form: EditorForm =
    EditorFormTemplates.blank(formId = FormIds.newFormId(), title = "Untitled form"),
  /** The survey's Map layers and Data tables. */
  val datasets: List<EditorDataset> = emptyList(),

  // --- Session ---
  /** Selected question, or `null` when the Form itself is selected (Form properties). */
  val selectedKey: String? = null,
  /**
   * Language tag currently being edited and previewed in the Form editor, or `null` to follow the
   * survey's default language ([defaultLanguage]).
   */
  val selectedLanguage: String? = null,
  /**
   * Whether the question panel's "Advanced" section is open. Kept here, like the app's other panel
   * expansion flags, so it stays open or closed as the author moves between questions.
   */
  val isAdvancedExpanded: Boolean = false,
  /**
   * Width of the editor's right-hand properties panel, in dp; always within
   * [MIN_SIDE_PANEL_WIDTH_DP]..[MAX_SIDE_PANEL_WIDTH_DP].
   */
  val sidePanelWidthDp: Float = DEFAULT_SIDE_PANEL_WIDTH_DP,
  /** Survey mutations recorded in this Form editor that can be rewound, oldest first. */
  val undoStack: List<SurveyEditorMutation> = emptyList(),
  /** Rewound survey mutations in this Form editor that can be replayed, oldest first. */
  val redoStack: List<SurveyEditorMutation> = emptyList(),

  /** Language settings of the enclosing survey. */
  val languages: FormLanguageContext = FormLanguageContext(),
  /** True when the enclosing survey is closed or archived and cannot be edited. */
  val isReadOnly: Boolean = false,
) {
  /** Primary (default) language of the survey, e.g. `"en"`. */
  val defaultLanguage: String
    get() = languages.language.ifBlank { "en" }

  /**
   * Languages selected for the survey, starting with [defaultLanguage], plus any additional
   * languages present in the Form's question or choice translations (e.g. from an imported XForm).
   */
  val supportedLanguages: List<String>
    get() =
      (listOf(defaultLanguage) + languages.supportedLanguages + form.translationLanguages)
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.equals("default", ignoreCase = true) }
        .distinctBy { it.lowercase() }

  /** Language currently being edited and previewed in the Form editor. */
  val activeLanguage: String
    get() =
      selectedLanguage?.let { sel ->
        supportedLanguages.firstOrNull { it.equals(sel, ignoreCase = true) }
      } ?: defaultLanguage

  /** Whether the Form editor is currently editing the survey's default language. */
  val isDefaultLanguageSelected: Boolean
    get() = activeLanguage.equals(defaultLanguage, ignoreCase = true)

  /** Whether there is at least one survey mutation to rewind. */
  val canUndo: Boolean
    get() = !isReadOnly && undoStack.isNotEmpty()

  /** Whether there is at least one rewound survey mutation to replay. */
  val canRedo: Boolean
    get() = !isReadOnly && redoStack.isNotEmpty()

  val selectedQuestion: EditorQuestion?
    get() = form.find(selectedKey)

  val selectedIndex: Int
    get() = selectedKey?.let { form.indexOf(it) } ?: -1

  /** Whether the Form itself (rather than a question) is selected. */
  val isFormSelected: Boolean
    get() = selectedQuestion == null

  /** Whether the properties panel shows Form settings rather than a question. */
  val isFormSettingsSelected: Boolean
    get() = selectedQuestion == null

  val flowEdges: List<FlowEdge>
    get() = FormFlowGraph.edges(form)

  val pathCount: Long
    get() = FormFlowGraph.countPaths(form)

  /** Maximum number of question screens along any valid path from Start to Review & submit. */
  val longestPathQuestionCount: Int
    get() = FormFlowGraph.longestPathQuestionCount(form, flowEdges)

  /** Estimated completion time in minutes (~2 min per question along the longest path). */
  val estimatedCompletionMinutes: Int
    get() = FormFlowGraph.estimatedMinutes(form, flowEdges)

  /**
   * Whether the longest path exceeds [FATIGUE_WARNING_QUESTION_THRESHOLD] questions (> 20 min
   * estimated duration), indicating potential respondent fatigue.
   */
  val isFatigueWarning: Boolean
    get() = longestPathQuestionCount > FATIGUE_WARNING_QUESTION_THRESHOLD

  /** Dataset a submission adds a feature to or updates, if any. */
  val saveTarget: EditorDataset?
    get() = SaveToRules.saveTarget(form, datasets)

  /** Datasets this Form can update: all but the one it adds features to. */
  val updateTargets: List<EditorDataset>
    get() = datasets.filterNot { it.isLinkedToThisForm }

  /**
   * Datasets a select question can pull choices from: all but the one this Form adds features to.
   */
  val choiceDatasets: List<EditorDataset>
    get() = datasets.filterNot { it.isLinkedToThisForm }

  /** Datasets matching [source] (Map layers or Data tables) that a select question can use. */
  fun choiceDatasetsFor(source: ChoiceSource): List<EditorDataset> =
    when (source) {
      ChoiceSource.MANUAL -> emptyList()
      ChoiceSource.MAP_LAYER -> choiceDatasets.filter { it.isMapLayer }
      ChoiceSource.DATA_TABLE -> choiceDatasets.filterNot { it.isMapLayer }
    }

  /** Effective [ChoiceSource] for [question] resolved against [datasets]. */
  fun choiceSourceFor(question: EditorQuestion): ChoiceSource =
    question.effectiveChoiceSource(datasets)

  /** Dataset backing [question]'s choices, if any. */
  fun choiceDatasetFor(question: EditorQuestion): EditorDataset? =
    question.choiceDatasetId
      ?.takeIf { it.isNotBlank() }
      ?.let { id -> datasets.firstOrNull { it.id == id } }

  /** Validation issues. */
  val issues: List<EditorIssue>
    get() = FormEditorValidator.validate(form, datasets) + SaveToValidator.validate(form, datasets)

  /** Issues that aren't about a single question, shown in Form properties. */
  val formIssues: List<EditorIssue>
    get() = issues.filter { it.questionKey == null }

  fun issuesFor(key: String): List<EditorIssue> = issues.filter { it.questionKey == key }

  /** Exported XForms; updates reference the target's features as a CSV attachment. */
  val xformsXml: String
    get() =
      EditorXFormsGenerator.toXml(
        form,
        saveTarget,
        datasets = datasets,
        defaultLanguage = defaultLanguage,
      )

  /** Compiled [FormDefinition] run by the preview, with the target's features embedded. */
  val previewForm: FormDefinition
    get() =
      EditorXFormsGenerator.compile(
        form,
        saveTarget,
        inlineRows = true,
        datasets = datasets,
        defaultLanguage = defaultLanguage,
      )

  /**
   * Instance path (`/data/<name>`) of question [key] in the generated XForms, used to match the
   * compact web cards to editor questions.
   */
  fun pathOf(key: String): String? = form.find(key)?.let(form::instancePath)

  /** Editor question whose generated instance node is [path], if any. */
  fun keyForPath(path: String): String? =
    form.questions.firstOrNull { form.instancePath(it) == path }?.key

  /**
   * Question types that cannot be added to this Form. None in the MVP: only the Google Earth
   * variant, which is held out, disabled any.
   */
  val disabledQuestionTypes: Set<EditorQuestionType>
    get() = emptySet()

  companion object {
    /** Default width of the Form editor's right-hand properties panel, in dp. */
    const val DEFAULT_SIDE_PANEL_WIDTH_DP = 380f

    /** Narrowest the Form editor's right-hand properties panel can be dragged, in dp. */
    const val MIN_SIDE_PANEL_WIDTH_DP = 280f

    /** Widest the Form editor's right-hand properties panel can be dragged, in dp. */
    const val MAX_SIDE_PANEL_WIDTH_DP = 640f

    /** Longest-path question count above which the fatigue warning triggers (> 10 questions). */
    const val FATIGUE_WARNING_QUESTION_THRESHOLD = 10
  }
}
