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
package org.openforis.collectone.v2.web.ui.text

import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.openforis.collectone.v2.app.data.datasource.local.store.InMemoryLocalStore
import org.openforis.collectone.v2.app.data.repository.SettingsRepositoryImpl
import org.openforis.collectone.v2.app.data.seed.SurveyEditorSamples
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.v2.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.v2.web.ui.surveyeditor.SurveyEditorViewModels
import org.openforis.collectone.v2.web.ui.surveyeditor.surveyEditorViewModel

/**
 * The editors' starting names for new items: in English, in the display language of the user's
 * settings, and as the Survey editor follows that setting.
 */
class EditorDefaultNamesTest {
  // On the JVM the app locale is the default locale, which the other tests expect in English.
  private val defaultLocale = Locale.getDefault()

  @AfterTest
  fun restoreJvmLocale() {
    Locale.setDefault(defaultLocale)
  }

  @Test
  fun englishResources_areTheEnglishDefaults() {
    val english = runBlocking { editorDefaultNamesOf { getString(it) } }

    assertEquals(EditorDefaultNames.ENGLISH, english)
  }

  @Test
  fun loadedForKhmer_namesNewItemsInKhmer() {
    val names = namesIn("km")

    assertEquals("ស្រទាប់ផែនទីថ្មី", names.dataset(DatasetKind.MAP_LAYER))
    assertEquals("សំណួររូបថតថ្មី", names.question(EditorQuestionType.PHOTO))
  }

  @Test
  fun loadedForThai_namesNewItemsInThai() {
    val names = namesIn("th")

    assertEquals("ตารางข้อมูลใหม่", names.dataset(DatasetKind.DATA_TABLE))
    assertEquals("แบบฟอร์มใหม่", names.form)
  }

  @Test
  fun loadedForALanguage_whateverLanguageTheAppShowedBefore() {
    Locale.setDefault(Locale.forLanguageTag("th"))

    assertEquals("ស្រទាប់ផែនទីថ្មី", namesIn("km").dataset(DatasetKind.MAP_LAYER))
    assertEquals(EditorDefaultNames.ENGLISH, namesIn("en"))
  }

  @Test
  fun editor_namesNewItemsInTheDisplayLanguageOfTheSettings() {
    val editor = editorWithSettings()

    editor.setLanguage("km")
    editor.viewModel.addDataset(DatasetKind.MAP_LAYER)

    val added = assertNotNull(editor.viewModel.uiState.value.selectedDataset)
    assertEquals("ស្រទាប់ផែនទីថ្មី", added.displayName)
    assertEquals("dataset_1", added.id)
  }

  @Test
  fun editor_followsAChangeOfTheDisplayLanguage() {
    val editor = editorWithSettings()
    editor.setLanguage("km")

    editor.setLanguage("th")
    editor.viewModel.addForm()

    val formKey = (editor.viewModel.uiState.value.section as SurveyEditorSection.Form).key
    editor.viewModel.formEditor(formKey).questions.addQuestion(EditorQuestionType.PHOTO)
    val form = assertNotNull(editor.viewModel.uiState.value.form(formKey)).form
    assertEquals("แบบฟอร์มใหม่", form.title)
    assertTrue(form.questions.any { it.label == "คำถามรูปภาพใหม่" })
  }

  @Test
  fun names_outlastAResetOfTheEditor() {
    val editor = editorWithSettings()
    editor.setLanguage("km")

    editor.viewModel.reset()
    editor.viewModel.addDataset(DatasetKind.MAP_LAYER)

    assertEquals(
      "ស្រទាប់ផែនទីថ្មី",
      editor.viewModel.uiState.value.selectedDataset?.displayName,
    )
  }

  @Test
  fun names_outlastOpeningAnotherDraft() {
    val draft = SurveyEditorSamples.draft()
    val editor = editorWithSettings()
    editor.setLanguage("km")

    editor.viewModel.openSurveyDraft(editor.viewModel.uiState.value.surveyId, draft)
    editor.viewModel.addDataset(DatasetKind.MAP_LAYER)

    assertEquals(
      "ស្រទាប់ផែនទីថ្មី",
      editor.viewModel.uiState.value.selectedDataset?.displayName,
    )
  }

  @Test
  fun editor_withoutSettings_namesNewItemsInEnglish() {
    val viewModel = surveyEditorViewModel(SurveyEditorSamples.draft())

    viewModel.addDataset(DatasetKind.MAP_LAYER)

    assertEquals(
      EditorDefaultNames.ENGLISH.dataset(DatasetKind.MAP_LAYER),
      viewModel.uiState.value.selectedDataset?.displayName,
    )
  }

  /** The [EditorDefaultNames] loaded for [languageCode]. */
  private fun namesIn(languageCode: String): EditorDefaultNames = runBlocking {
    loadEditorDefaultNames(languageCode)
  }

  /** A Survey editor that follows the display language of [settings]. */
  private class EditorWithSettings(
    val viewModel: SurveyEditorViewModels,
    private val settings: SettingsRepositoryImpl,
  ) {
    fun setLanguage(languageCode: String) {
      runBlocking { settings.updateLanguage(languageCode) }
    }
  }

  /**
   * A Survey editor over the sample survey and a settings repository. Its names are loaded ahead
   * (by [loadEditorDefaultNames]) and handed over without suspending, so a language change has
   * taken effect when [EditorWithSettings.setLanguage] returns.
   */
  private fun editorWithSettings(): EditorWithSettings {
    val names = listOf("en", "km", "th").associateWith(::namesIn)
    val settings = SettingsRepositoryImpl(InMemoryLocalStore())
    return EditorWithSettings(
      surveyEditorViewModel(
        SurveyEditorSamples.draft(),
        settingsRepository = settings,
        loadDefaultNames = { names.getValue(it) },
      ),
      settings,
    )
  }
}
