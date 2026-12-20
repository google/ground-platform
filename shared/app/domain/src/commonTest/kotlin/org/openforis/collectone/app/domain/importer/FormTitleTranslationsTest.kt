/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.app.domain.importer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.collectDataButtonLabelIn
import org.openforis.collectone.app.domain.model.editor.titleIn
import org.openforis.collectone.app.domain.model.editor.withCollectDataButtonLabelIn
import org.openforis.collectone.app.domain.model.editor.withTitleIn

/** The Form's title and button label are translatable, like question labels. */
class FormTitleTranslationsTest {
  private val form =
    EditorForm(
      formId = "f1",
      title = "Tree survey",
      collectDataButtonLabel = "Measure a tree",
      questions =
        listOf(
          EditorQuestion(
            key = "q1",
            name = "height",
            type = EditorQuestionType.NUMBER,
            label = "Height",
          )
        ),
    )

  @Test
  fun titleAndButtonLabel_areEditedPerLanguage() {
    val translated =
      form
        .withTitleIn("fr", "en", "Inventaire des arbres")
        .withCollectDataButtonLabelIn("fr", "en", "Mesurer un arbre")
    assertEquals("Tree survey", translated.title)
    assertEquals("Tree survey", translated.titleIn("en", "en"))
    assertEquals("Inventaire des arbres", translated.titleIn("fr", "en"))
    assertEquals("Mesurer un arbre", translated.collectDataButtonLabelIn("fr", "en"))
    assertEquals("", translated.titleIn("es", "en"))
    assertEquals(listOf("fr"), translated.translationLanguages)
    // The default language edits the title itself and leaves the translations alone.
    val renamed = translated.withTitleIn("en", "en", "Tree inventory")
    assertEquals("Tree inventory", renamed.title)
    assertEquals("Inventaire des arbres", renamed.titleIn("fr", "en"))
    // Clearing a translation removes it.
    assertTrue(translated.withTitleIn("fr", "en", "").titleTranslations.isEmpty())
  }

  @Test
  fun translations_surviveExportAndImport() {
    val translated =
      form
        .withTitleIn("fr", "en", "Inventaire des arbres")
        .withCollectDataButtonLabelIn("fr", "en", "Mesurer un arbre")
    val definition = EditorXFormsGenerator.compile(translated, defaultLanguage = "en")
    val imported =
      assertNotNull(FormImport.fromFormDefinition(definition, "f1", "Tree survey")).form
    assertEquals(mapOf("fr" to "Inventaire des arbres"), imported.titleTranslations)
    assertEquals(mapOf("fr" to "Mesurer un arbre"), imported.collectDataButtonLabelTranslations)
  }

  @Test
  fun untranslatedForm_exportsNoTitleText() {
    val definition = EditorXFormsGenerator.compile(form, defaultLanguage = "en")
    val imported =
      assertNotNull(FormImport.fromFormDefinition(definition, "f1", "Tree survey")).form
    assertTrue(imported.titleTranslations.isEmpty())
    assertTrue(imported.collectDataButtonLabelTranslations.isEmpty())
  }
}
