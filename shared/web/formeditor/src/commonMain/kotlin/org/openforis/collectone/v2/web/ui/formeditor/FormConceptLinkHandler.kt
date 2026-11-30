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
package org.openforis.collectone.v2.web.ui.formeditor

import kotlinx.coroutines.flow.StateFlow
import org.openforis.collectone.v2.app.domain.model.LibraryConcept
import org.openforis.collectone.v2.app.domain.model.editor.ConceptLinking
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.web.domain.model.editor.ImportMatch
import org.openforis.collectone.v2.web.domain.usecase.BuildConceptFromQuestionUseCase
import org.openforis.collectone.v2.web.domain.usecase.SearchConceptsUseCase
import org.openforis.collectone.v2.web.domain.usecase.SuggestImportConceptMatchesUseCase
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.formeditor_error_dictionary_managers_only
import org.openforis.collectone.v2.web.resources.formeditor_error_enter_label
import org.openforis.collectone.v2.web.resources.formeditor_error_notes_cant_be_linked
import org.openforis.collectone.v2.web.resources.formeditor_error_question_not_found

/**
 * [ConceptLinkActions] of the Form editor: suggesting, linking, and adding dictionary concepts for
 * questions, applied to the Form of [session]. Suggestions and import matches live in [linkState];
 * the dictionary comes from [libraryFlow] and new concepts go through [addOrganizationConcept].
 */
internal class FormConceptLinkHandler(
  private val session: FormDraftSession,
  private val linkState: ConceptLinkState,
  private val libraryFlow: StateFlow<FormLibraryContext>,
  private val searchConcepts: SearchConceptsUseCase,
  private val addOrganizationConcept: (LibraryConcept) -> String?,
) : ConceptLinkActions {
  private val library: FormLibraryContext
    get() = libraryFlow.value

  private val buildConceptFromQuestion = BuildConceptFromQuestionUseCase()

  private val suggestImportConceptMatches = SuggestImportConceptMatchesUseCase(searchConcepts)

  /** Top concepts for [query] for [question]: type-compatible ones first. */
  private fun suggestionsFor(question: EditorQuestion, query: String): List<ConceptSuggestion> {
    val context = library
    val activeLang = session.uiState.activeLanguage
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
    if (session.isReadOnly) return
    val question = session.form.find(key) ?: return
    val current = linkState.conceptSuggestions
    if (current?.isExplicitSearch == true && current.questionKey == key) return
    val trimmed = query.trim()
    if (trimmed.length < FormEditorViewModel.MIN_SUGGESTION_QUERY || question.conceptLink != null) {
      if (current?.questionKey == key) linkState.conceptSuggestions = null
      return
    }
    val suggestions = suggestionsFor(question, trimmed)
    linkState.conceptSuggestions =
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
    if (session.isReadOnly) return
    val question = session.form.find(key) ?: return
    val state = session.uiState
    val activeLabel = question.displayLabel(state.activeLanguage, state.defaultLanguage)
    linkState.conceptSuggestions =
      ConceptSuggestionsState(
        questionKey = key,
        query = activeLabel,
        suggestions = suggestionsFor(question, activeLabel),
        isExplicitSearch = true,
        addToDictionaryLabel = addToDictionaryLabel(activeLabel),
      )
  }

  override fun updateConceptSearchQuery(query: String) {
    val current = linkState.conceptSuggestions ?: return
    val question = session.form.find(current.questionKey) ?: return
    val state = session.uiState
    val activeLabel = question.displayLabel(state.activeLanguage, state.defaultLanguage)
    linkState.conceptSuggestions =
      current.copy(
        query = query,
        suggestions = suggestionsFor(question, query),
        addToDictionaryLabel = addToDictionaryLabel(activeLabel),
      )
  }

  override fun dismissConceptSuggestions() {
    linkState.conceptSuggestions = null
  }

  override fun linkConcept(key: String, conceptId: String) {
    val concept = library.concept(conceptId) ?: return
    val takenNames = session.form.questions.map { it.name }.toSet()
    val state = session.uiState
    session.updateQuestion(key) { q ->
      ConceptLinking.link(
        question = q,
        concept = concept,
        takenNames = takenNames,
        language = state.defaultLanguage,
        supportedLanguages = state.supportedLanguages,
      )
    }
    linkState.conceptSuggestions = null
  }

  override fun unlinkConcept(key: String) = session.updateQuestion(key, ConceptLinking::unlink)

  override fun useStandardLabel(key: String) {
    val question = session.form.find(key) ?: return
    val concept = library.concept(question.conceptLink?.conceptId) ?: return
    val state = session.uiState
    session.updateQuestion(key) {
      it.withLabelIn(
        state.activeLanguage,
        state.defaultLanguage,
        concept.label.get(state.activeLanguage),
      )
    }
  }

  override fun addLabelToDictionary(key: String): FormEditorMessage? {
    if (session.isReadOnly) return null
    val question =
      session.form.find(key)
        ?: return FormEditorMessage.Resource(Res.string.formeditor_error_question_not_found)
    val organizationId = library.library.organizationId
    if (!library.canAddToDictionary || organizationId == null) {
      return FormEditorMessage.Resource(Res.string.formeditor_error_dictionary_managers_only)
    }
    val concept =
      when (val built = buildConceptFromQuestion(question, organizationId)) {
        BuildConceptFromQuestionUseCase.Result.NoLabel ->
          return FormEditorMessage.Resource(Res.string.formeditor_error_enter_label)
        BuildConceptFromQuestionUseCase.Result.UnsupportedType ->
          return FormEditorMessage.Resource(Res.string.formeditor_error_notes_cant_be_linked)
        is BuildConceptFromQuestionUseCase.Result.Built -> built.concept
      }
    addOrganizationConcept(concept)?.let {
      return FormEditorMessage.Text(it)
    }
    session.updateQuestion(key) { ConceptLinking.linkToConceptMadeFrom(it, concept) }
    linkState.conceptSuggestions = null
    return null
  }

  override fun setChoiceCode(key: String, index: Int, code: String?) =
    session.updateChoiceAt(key, index) { it.copy(code = code?.takeIf { c -> c.isNotBlank() }) }

  /**
   * Offers a dictionary concept for the unlinked questions of a just-imported Form (see
   * [SuggestImportConceptMatchesUseCase]).
   */
  override fun suggestImportMatches() {
    if (session.isReadOnly) return
    val context = library
    linkState.importMatches =
      suggestImportConceptMatches(
          questions = session.form.questions,
          concepts = context.library.concepts,
          organizationId = context.library.organizationId,
          boostedConceptIds = context.purposeConceptIds,
        )
        .map { match ->
          ImportMatch(
            questionKey = match.question.key,
            questionLabel = match.question.label,
            concept = match.concept,
            sourceLabel = context.sourceLabel(match.concept),
            isStrong = match.isStrong,
          )
        }
  }

  override fun setImportMatchChecked(key: String, checked: Boolean) {
    linkState.importMatches =
      linkState.importMatches.map {
        if (it.questionKey == key) it.copy(isChecked = checked) else it
      }
  }

  override fun linkImportMatches() {
    val checked = linkState.importMatches.filter { it.isChecked }
    if (checked.isNotEmpty()) {
      val state = session.uiState
      session.mutateForm { currentForm ->
        val links = checked.mapNotNull { match ->
          library.concept(match.concept.id)?.let { match.questionKey to it }
        }
        ConceptLinking.linkAll(currentForm, links, state.defaultLanguage, state.supportedLanguages)
      }
      linkState.conceptSuggestions = null
    }
    dismissImportMatches()
  }

  override fun dismissImportMatches() {
    linkState.importMatches = emptyList()
  }

  private companion object {
    const val SUGGESTION_POOL = 25
  }
}

/** Where [FormConceptLinkHandler] keeps the concept suggestions and import matches on offer. */
internal interface ConceptLinkState {
  /** Concepts suggested for the question being labeled, or `null` when none are shown. */
  var conceptSuggestions: ConceptSuggestionsState?

  /** Concepts suggested for an imported Form's unlinked questions. */
  var importMatches: List<ImportMatch>
}
