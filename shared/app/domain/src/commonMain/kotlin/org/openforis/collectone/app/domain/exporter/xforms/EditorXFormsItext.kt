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
package org.openforis.collectone.app.domain.exporter.xforms

import org.openforis.collectone.app.domain.model.editor.EditorChoice
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.collectDataButtonLabelIn
import org.openforis.collectone.app.domain.model.editor.titleIn
import org.openforis.collectone.proto.forms.LanguageTranslation
import org.openforis.collectone.proto.forms.LocalizedString
import org.openforis.collectone.proto.forms.MediaRef
import org.openforis.collectone.proto.forms.TranslationCatalog

/**
 * Builds the itext of a generated XForms definition: the translation catalog and the text IDs of
 * labels, hints, and choices.
 */
internal object EditorXFormsItext {
  private fun choiceImageMediaRef(question: EditorQuestion, choice: EditorChoice): MediaRef? {
    val fileName = EditorXFormsGenerator.choiceImageFileName(question, choice) ?: return null
    return MediaRef(image_uri = "jr://images/$fileName")
  }

  /**
   * Whether [question]'s choice labels go through itext (`itextId`) because of media or
   * multi-language translations.
   */
  internal fun choicesRequireItext(
    question: EditorQuestion,
    hasMultiLanguageTranslations: Boolean = false,
  ): Boolean = hasMultiLanguageTranslations || question.choices.any { it.image != null }

  /** pyxform's positional itext id for choice [index] of [listName], e.g. `fruits-0`. */
  internal fun choiceTextId(listName: String, index: Int): String = "$listName-$index"

  internal fun questionLabelId(form: EditorForm, question: EditorQuestion): String =
    "${form.instancePath(question)}:label"

  internal fun questionHintId(form: EditorForm, question: EditorQuestion): String =
    "${form.instancePath(question)}:hint"

  internal fun choiceInlineTextId(
    form: EditorForm,
    question: EditorQuestion,
    choice: EditorChoice,
    index: Int,
  ): String {
    val baseVal = choice.value.ifBlank { index.toString() }
    val suffix =
      if (question.choices.count { it.value == choice.value } > 1) "${baseVal}_$index" else baseVal
    return "${form.instancePath(question)}/$suffix:label"
  }

  /**
   * itext id of the Form's translated title. `h:title` itself is plain text (ODK XForms spec,
   * "Structure"), so the translations travel as an itext entry no control refers to, which other
   * XForms tools ignore.
   */
  internal const val FORM_TITLE_TEXT_ID = "form_title"

  /** itext id of the Form's translated button label; unreferenced, like [FORM_TITLE_TEXT_ID]. */
  internal const val FORM_CTA_LABEL_TEXT_ID = "form_collect_data_button_label"

  /**
   * The itext strings of [form] in its default language: labels, hints, and choice labels, and the
   * title and button label when they are translated.
   */
  private fun defaultLanguageStrings(form: EditorForm): Map<String, LocalizedString> = buildMap {
    if (form.titleTranslations.any { it.value.isNotBlank() }) {
      put(FORM_TITLE_TEXT_ID, LocalizedString(value_ = form.title))
    }
    if (form.collectDataButtonLabelTranslations.any { it.value.isNotBlank() }) {
      put(FORM_CTA_LABEL_TEXT_ID, LocalizedString(value_ = form.collectDataButtonLabel))
    }
    form.questions.forEach { question ->
      put(questionLabelId(form, question), LocalizedString(value_ = question.label))
      if (question.hint.isNotBlank() || question.hintTranslations.any { it.value.isNotBlank() }) {
        put(questionHintId(form, question), LocalizedString(value_ = question.hint))
      }
      if (question.type.hasChoices && !question.usesDatasetChoices) {
        if (EditorXFormsGenerator.usesChoiceInstance(question)) {
          val listName = EditorXFormsGenerator.choiceListName(question)
          question.choices.forEachIndexed { index, choice ->
            val media = choiceImageMediaRef(question, choice)
            put(
              choiceTextId(listName, index),
              LocalizedString(value_ = choice.label, media = media),
            )
          }
        } else {
          question.choices.forEachIndexed { index, choice ->
            put(
              choiceInlineTextId(form, question, choice, index),
              LocalizedString(value_ = choice.label),
            )
          }
        }
      }
    }
  }

  /** The itext strings of [form] that have a translation to [lang]. */
  private fun translatedStrings(
    form: EditorForm,
    lang: String,
    defaultLanguage: String,
  ): Map<String, LocalizedString> = buildMap {
    form
      .titleIn(lang, defaultLanguage)
      .takeIf { it.isNotBlank() }
      ?.let { put(FORM_TITLE_TEXT_ID, LocalizedString(value_ = it)) }
    form
      .collectDataButtonLabelIn(lang, defaultLanguage)
      .takeIf { it.isNotBlank() }
      ?.let { put(FORM_CTA_LABEL_TEXT_ID, LocalizedString(value_ = it)) }
    form.questions.forEach { question ->
      question
        .labelIn(lang, defaultLanguage)
        .takeIf { it.isNotBlank() }
        ?.let { put(questionLabelId(form, question), LocalizedString(value_ = it)) }
      question
        .hintIn(lang, defaultLanguage)
        .takeIf { it.isNotBlank() }
        ?.let { put(questionHintId(form, question), LocalizedString(value_ = it)) }
      if (question.type.hasChoices && !question.usesDatasetChoices) {
        if (EditorXFormsGenerator.usesChoiceInstance(question)) {
          val listName = EditorXFormsGenerator.choiceListName(question)
          question.choices.forEachIndexed { index, choice ->
            choice
              .labelIn(lang, defaultLanguage)
              .takeIf { it.isNotBlank() }
              ?.let { translated ->
                val media = choiceImageMediaRef(question, choice)
                put(
                  choiceTextId(listName, index),
                  LocalizedString(value_ = translated, media = media),
                )
              }
          }
        } else {
          question.choices.forEachIndexed { index, choice ->
            choice
              .labelIn(lang, defaultLanguage)
              .takeIf { it.isNotBlank() }
              ?.let { translated ->
                put(
                  choiceInlineTextId(form, question, choice, index),
                  LocalizedString(value_ = translated),
                )
              }
          }
        }
      }
    }
  }

  /**
   * The itext of [form]: every label, hint, and choice label per language when the Form is
   * translated ([translatedLanguages]); otherwise only the choice lists of [itextQuestions], or
   * `null` when no text needs itext.
   */
  internal fun itextCatalog(
    form: EditorForm,
    defaultLanguage: String,
    translatedLanguages: List<String>,
    itextQuestions: List<EditorQuestion>,
  ): TranslationCatalog? {
    val hasMultiLanguageTranslations = translatedLanguages.isNotEmpty()
    val effectiveDefaultLang = defaultLanguage.ifBlank { "default" }
    return when {
      hasMultiLanguageTranslations -> {
        val defaultStrings = defaultLanguageStrings(form)
        val otherTranslations = translatedLanguages.map { lang ->
          val langStrings = translatedStrings(form, lang, defaultLanguage)
          LanguageTranslation(language = lang, is_default = false, strings = langStrings)
        }
        TranslationCatalog(
          languages =
            listOf(
              LanguageTranslation(
                language = effectiveDefaultLang,
                is_default = true,
                strings = defaultStrings,
              )
            ) + otherTranslations
        )
      }
      itextQuestions.isNotEmpty() -> {
        val strings = buildMap {
          itextQuestions.forEach { question ->
            val listName = EditorXFormsGenerator.choiceListName(question)
            question.choices.forEachIndexed { index, choice ->
              val media = choiceImageMediaRef(question, choice)
              put(
                choiceTextId(listName, index),
                LocalizedString(value_ = choice.label, media = media),
              )
            }
          }
        }
        TranslationCatalog(
          languages =
            listOf(LanguageTranslation(language = "default", is_default = true, strings = strings))
        )
      }
      else -> null
    }
  }
}
