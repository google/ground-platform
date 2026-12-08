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

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.openforis.collectone.app.domain.model.editor.ConceptLinking
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.library.LibraryConcept
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn
import org.openforis.collectone.web.domain.model.editor.ImportMatchState
import org.openforis.collectone.web.domain.repository.SurveyDraftEditingRepository
import org.openforis.collectone.web.domain.usecase.BuildConceptFromQuestionUseCase
import org.openforis.collectone.web.domain.usecase.SearchConceptsUseCase
import org.openforis.collectone.web.domain.usecase.SuggestImportConceptMatchesUseCase
import org.openforis.collectone.web.resources.Res
import org.openforis.collectone.web.resources.formeditor_error_dictionary_managers_only
import org.openforis.collectone.web.resources.formeditor_error_enter_label
import org.openforis.collectone.web.resources.formeditor_error_notes_cant_be_linked
import org.openforis.collectone.web.resources.formeditor_error_question_not_found

/** A question of a just-imported Form matched to a dictionary concept, with UI labels. */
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

/** State of dictionary concept suggestions and post-import matches for one Form. */
data class FormConceptLinkUiState(
  /** Concept suggestions open for a question, or `null`. */
  val conceptSuggestions: ConceptSuggestionsState? = null,
  /**
   * Questions of a just-imported Form that match standard fields, or empty when the card is closed.
   */
  val importMatches: List<ImportMatch> = emptyList(),
)

/**
 * ViewModel for suggesting, linking, and adding dictionary concepts for questions of one Form in
 * [draftEditing].
 */
class FormConceptLinkViewModel(
  private val formKey: String,
  private val draftEditing: SurveyDraftEditingRepository,
  private val libraryFlow: StateFlow<FormLibraryContext>,
  private val searchConcepts: SearchConceptsUseCase = SearchConceptsUseCase(),
  private val addOrganizationConcept: (LibraryConcept) -> String? = {
    "This survey has no organization dictionary."
  },
  private val coroutineScope: CoroutineScope = viewModelScopeOn(ViewModelDispatcher),
) : ViewModel(coroutineScope), ConceptLinkActions {

  private val buildConceptFromQuestion = BuildConceptFromQuestionUseCase()
  private val suggestImportConceptMatches = SuggestImportConceptMatchesUseCase(searchConcepts)
  private val mutableSuggestions = MutableStateFlow<ConceptSuggestionsState?>(null)

  val uiState: StateFlow<FormConceptLinkUiState> =
    combine(
        mutableSuggestions,
        draftEditing.session,
        draftEditing.activeSurvey,
        libraryFlow,
      ) { suggestions, session, active, context ->
        val readOnly = session.isReadOnly(active)
        val questionsByKey =
          (session.draft ?: active.saved)
            ?.forms
            ?.firstOrNull { it.key == formKey }
            ?.form
            ?.questions
            ?.associateBy { it.key }
            .orEmpty()
        val matches =
          if (readOnly) {
            emptyList()
          } else {
            session.forms[formKey]?.importMatches.orEmpty().map { match ->
              val question = questionsByKey[match.questionKey]
              ImportMatch(
                questionKey = match.questionKey,
                questionLabel = question?.label?.ifBlank { question.name }.orEmpty(),
                concept = match.concept,
                sourceLabel = context.sourceLabel(match.concept),
                isStrong = match.isStrong,
                isChecked = match.isChecked,
              )
            }
          }
        FormConceptLinkUiState(
          conceptSuggestions = if (readOnly) null else suggestions,
          importMatches = matches,
        )
      }
      .stateIn(coroutineScope, SharingStarted.Eagerly, FormConceptLinkUiState())

  init {
    // Open concept suggestions may refer to a question that an undo/redo removed.
    coroutineScope.launch {
      draftEditing.session
        .map { it.forms[formKey]?.undoRedo?.redoStack }
        .distinctUntilChanged()
        .collect { redoStack ->
          if (!redoStack.isNullOrEmpty()) mutableSuggestions.value = null
        }
    }
  }

  private val library: FormLibraryContext
    get() = libraryFlow.value

  private fun suggestionsFor(question: EditorQuestion, query: String): List<ConceptSuggestion> {
    val context = library
    val activeLang = draftEditing.activeLanguage(formKey, context)
    val results =
      searchConcepts(
        context.library.concepts,
        query,
        SearchConceptsUseCase.SearchOptions(
          limit = SUGGESTION_POOL,
          organizationId = context.library.organizationId,
          boostedConceptIds = context.purposeConceptIds,
        ),
      )
    return results
      .map { it.concept }
      .sortedBy { !it.dataType.isCompatibleWith(question.type) }
      .take(FormEditorViewModel.MAX_SUGGESTIONS)
      .map { concept ->
        ConceptSuggestion(
          concept = concept,
          sourceLabel = context.sourceLabel(concept),
          label = concept.label.get(activeLang),
          description = concept.description.get(activeLang),
          isTypeCompatible = concept.dataType.isCompatibleWith(question.type),
        )
      }
  }

  private fun addToDictionaryLabel(query: String): String? =
    query.trim().takeIf {
      it.isNotEmpty() && library.canAddToDictionary && library.library.organizationId != null
    }

  override fun requestConceptSuggestions(key: String, query: String) {
    if (draftEditing.isReadOnly) return
    val question = draftEditing.form(formKey).find(key) ?: return
    val current = mutableSuggestions.value
    if (current?.isExplicitSearch == true && current.questionKey == key) return
    val trimmed = query.trim()
    if (trimmed.length < FormEditorViewModel.MIN_SUGGESTION_QUERY || question.conceptLink != null) {
      if (current?.questionKey == key) mutableSuggestions.value = null
      return
    }
    val suggestions = suggestionsFor(question, trimmed)
    mutableSuggestions.value =
      if (suggestions.isEmpty() && addToDictionaryLabel(trimmed) == null) null
      else
        ConceptSuggestionsState(
          questionKey = key,
          query = trimmed,
          suggestions = suggestions,
          addToDictionaryLabel = addToDictionaryLabel(trimmed),
        )
  }

  override fun openConceptSearch(key: String) {
    if (draftEditing.isReadOnly) return
    val question = draftEditing.form(formKey).find(key) ?: return
    val context = library
    val activeLabel =
      question.displayLabel(
        draftEditing.activeLanguage(formKey, context),
        draftEditing.defaultLanguage(context),
      )
    mutableSuggestions.value =
      ConceptSuggestionsState(
        questionKey = key,
        query = activeLabel,
        suggestions = suggestionsFor(question, activeLabel),
        isExplicitSearch = true,
        addToDictionaryLabel = addToDictionaryLabel(activeLabel),
      )
  }

  override fun updateConceptSearchQuery(query: String) {
    val current = mutableSuggestions.value ?: return
    val question = draftEditing.form(formKey).find(current.questionKey) ?: return
    val context = library
    val activeLabel =
      question.displayLabel(
        draftEditing.activeLanguage(formKey, context),
        draftEditing.defaultLanguage(context),
      )
    mutableSuggestions.value =
      current.copy(
        query = query,
        suggestions = suggestionsFor(question, query),
        addToDictionaryLabel = addToDictionaryLabel(activeLabel),
      )
  }

  override fun dismissConceptSuggestions() {
    mutableSuggestions.value = null
  }

  override fun linkConcept(key: String, conceptId: String) {
    val concept = library.concept(conceptId) ?: return
    val takenNames = draftEditing.form(formKey).questions.map { it.name }.toSet()
    val context = library
    draftEditing.updateFormQuestion(formKey, key) { q ->
      ConceptLinking.link(
        question = q,
        concept = concept,
        takenNames = takenNames,
        language = draftEditing.defaultLanguage(context),
        supportedLanguages = context.supportedLanguages,
      )
    }
    mutableSuggestions.value = null
  }

  override fun unlinkConcept(key: String) =
    draftEditing.updateFormQuestion(formKey, key, ConceptLinking::unlink)

  override fun useStandardLabel(key: String) {
    val question = draftEditing.form(formKey).find(key) ?: return
    val concept = library.concept(question.conceptLink?.conceptId) ?: return
    val context = library
    val activeLang = draftEditing.activeLanguage(formKey, context)
    val defaultLang = draftEditing.defaultLanguage(context)
    draftEditing.updateFormQuestion(formKey, key) {
      it.withLabelIn(activeLang, defaultLang, concept.label.get(activeLang))
    }
  }

  override fun addLabelToDictionary(key: String): FormEditorMessage? {
    if (draftEditing.isReadOnly) return null
    val question = draftEditing.form(formKey).find(key)
    val organizationId = library.library.organizationId
    val built =
      if (question != null && library.canAddToDictionary && organizationId != null) {
        buildConceptFromQuestion(question, organizationId)
      } else {
        null
      }
    return when {
      question == null -> FormEditorMessage.Resource(Res.string.formeditor_error_question_not_found)
      !library.canAddToDictionary || organizationId == null ->
        FormEditorMessage.Resource(Res.string.formeditor_error_dictionary_managers_only)
      built is BuildConceptFromQuestionUseCase.Result.NoLabel ->
        FormEditorMessage.Resource(Res.string.formeditor_error_enter_label)
      built is BuildConceptFromQuestionUseCase.Result.UnsupportedType ->
        FormEditorMessage.Resource(Res.string.formeditor_error_notes_cant_be_linked)
      built is BuildConceptFromQuestionUseCase.Result.Built ->
        addOrganizationConcept(built.concept)?.let(FormEditorMessage::Text)
          ?: run {
            draftEditing.updateFormQuestion(formKey, key) {
              ConceptLinking.linkToConceptMadeFrom(it, built.concept)
            }
            mutableSuggestions.value = null
            null
          }
      else -> null
    }
  }

  override fun setChoiceCode(key: String, index: Int, code: String?) =
    draftEditing.updateFormChoiceAt(formKey, key, index) {
      it.copy(code = code?.takeIf { c -> c.isNotBlank() })
    }

  override fun suggestImportMatches() {
    if (draftEditing.isReadOnly) return
    val context = library
    val matches =
      suggestImportConceptMatches(
          questions = draftEditing.form(formKey).questions,
          concepts = context.library.concepts,
          organizationId = context.library.organizationId,
          boostedConceptIds = context.purposeConceptIds,
        )
        .map { match ->
          ImportMatchState(
            questionKey = match.question.key,
            concept = match.concept,
            isStrong = match.isStrong,
          )
        }
    draftEditing.updateFormEditing(formKey) { it.copy(importMatches = matches) }
  }

  override fun setImportMatchChecked(key: String, checked: Boolean) {
    draftEditing.updateFormEditing(formKey) { s ->
      s.copy(
        importMatches =
          s.importMatches.map { if (it.questionKey == key) it.copy(isChecked = checked) else it }
      )
    }
  }

  override fun linkImportMatches() {
    val checked = draftEditing.formEditing(formKey).importMatches.filter { it.isChecked }
    if (checked.isNotEmpty()) {
      val context = library
      draftEditing.mutateForm(formKey) { currentForm ->
        val links = checked.mapNotNull { match ->
          context.concept(match.concept.id)?.let { match.questionKey to it }
        }
        ConceptLinking.linkAll(
          currentForm,
          links,
          draftEditing.defaultLanguage(context),
          context.supportedLanguages,
        )
      }
      mutableSuggestions.value = null
    }
    dismissImportMatches()
  }

  override fun dismissImportMatches() {
    draftEditing.updateFormEditing(formKey) { it.copy(importMatches = emptyList()) }
  }

  /** Cancels this ViewModel's coroutine scope when used outside a ViewModelStore. */
  fun close() = coroutineScope.cancel()

  private companion object {
    const val SUGGESTION_POOL = 25
  }
}
