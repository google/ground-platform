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
package org.openforis.collectone.app.domain.importer

import com.squareup.wire.ProtoAdapter
import com.squareup.wire.ProtoWriter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import okio.Buffer
import okio.ByteString
import org.openforis.collectone.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.core.forms.model.LegacyTranslations
import org.openforis.collectone.core.forms.model.secondaryInstanceRow
import org.openforis.collectone.proto.forms.ChoiceItem
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.ItemsetDef
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.SecondaryInstance
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef

/**
 * Forms saved before form translations were removed: their labels still carry a text ID (field 2 of
 * `LabelDef`) and their model the translations (field 4 of `ModelDef`) as unknown fields, and
 * [FormImport] imports them with the texts of their default language.
 */
class LegacyTranslationsImportTest {

  @Test
  fun translatedForm_importsLabelsAndHintsInItsDefaultLanguage() {
    val name = imported.question("name")

    assertEquals("Nombre", name.label)
    assertEquals("Como en su documento", name.hint)
  }

  @Test
  fun translatedForm_importsInlineChoicesInItsDefaultLanguage_orTheFirstLanguageWithText() {
    val crop = imported.question("crop")

    assertEquals("Crop", crop.label)
    assertEquals(listOf("Café", "Cocoa"), crop.choices.map { it.label })
  }

  @Test
  fun translatedForm_importsChoiceListsInItsDefaultLanguage_andKeepsTheirImages() {
    val shade = imported.question("shade")

    assertEquals(listOf("Sí", "No"), shade.choices.map { it.label })
    assertNotNull(shade.choices[0].image)
    assertNull(shade.choices[1].image)
  }

  @Test
  fun translatedForm_importsTheQuestionsOfItsGroupsInItsDefaultLanguage() {
    val age = imported.question("age")

    assertEquals("Edad", age.label)
  }

  @Test
  fun importedForm_isExportedWithPlainTextsOnly() {
    val exported = EditorXFormsGenerator.compile(imported.form).proto

    assertNull(LegacyTranslations.of(exported))
    val controls = exported.view?.components.orEmpty().mapNotNull { it.control }
    assertEquals(listOf("Nombre", "Crop", "shade", "Edad"), controls.map { it.label?.text })
    assertTrue(controls.all { it.label?.unknownFields?.size == 0 })
    assertEquals("label", controls.single { it.field_ref == "shade" }.itemset?.label_ref)
  }

  private val imported: ImportedForm by lazy { FormImport.fromFormDef(storedForm()) }

  private fun ImportedForm.question(name: String): EditorQuestion =
    assertNotNull(form.questions.firstOrNull { it.name == name }, name)

  private fun encoded(write: ProtoWriter.() -> Unit): ByteString {
    val buffer = Buffer()
    ProtoWriter(buffer).write()
    return buffer.readByteString()
  }

  private fun ProtoWriter.string(tag: Int, value: String) =
    ProtoAdapter.STRING.encodeWithTag(this, tag, value)

  private fun ProtoWriter.message(tag: Int, value: ByteString) =
    ProtoAdapter.BYTES.encodeWithTag(this, tag, value)

  /** A `LabelDef` saved with the removed `text_id` (tag 2). */
  private fun translated(textId: String) = LabelDef(unknownFields = encoded { string(2, textId) })

  /** A removed `LocalizedString`: `value` (tag 1) and `media.image_uri` (tag 4, then tag 1). */
  private fun localized(value: String, imageUri: String = "") = encoded {
    string(1, value)
    if (imageUri.isNotEmpty()) message(4, encoded { string(1, imageUri) })
  }

  /**
   * A removed `LanguageTranslation`: `language` (tag 1), `is_default` (tag 2) and the `strings` map
   * (tag 3, entries of key tag 1 and value tag 2).
   */
  private fun language(name: String, isDefault: Boolean, strings: Map<String, ByteString>) =
    encoded {
      string(1, name)
      ProtoAdapter.BOOL.encodeWithTag(this, 2, isDefault)
      strings.forEach { (id, string) ->
        message(
          3,
          encoded {
            string(1, id)
            message(2, string)
          },
        )
      }
    }

  /** The removed `ModelDef.translations` (tag 4): a catalog of `languages` (tag 1). */
  private val translations = encoded {
    message(
      4,
      encoded {
        message(
          1,
          language(
            "es",
            isDefault = true,
            mapOf(
              "/data/name:label" to localized("Nombre"),
              "/data/name:hint" to localized("Como en su documento"),
              "/data/crop/coffee:label" to localized("Café"),
              "shade-0" to localized("Sí", imageUri = "jr://images/land_use-primary_forest.png"),
              "shade-1" to localized("No"),
              "/data/age:label" to localized("Edad"),
            ),
          ),
        )
        message(
          1,
          language(
            "en",
            isDefault = false,
            mapOf(
              "/data/name:label" to localized("Name"),
              "/data/crop:label" to localized("Crop"),
              "/data/crop/coffee:label" to localized("Coffee"),
              "/data/crop/cocoa:label" to localized("Cocoa"),
              "shade-0" to localized("Yes"),
              "/data/age:label" to localized("Age"),
            ),
          ),
        )
      },
    )
  }

  private fun question(ref: String, hint: LabelDef? = null) =
    ViewComponent(
      control =
        ControlDef(
          field_ref = ref,
          type = ControlType.CONTROL_TYPE_INPUT,
          label = translated("/data/$ref:label"),
          hint = hint,
        )
    )

  /** A component as the removed `group` field (tag 2) of `ViewComponent`. */
  private fun group(ref: String, vararg children: ViewComponent) =
    ViewComponent(
      unknownFields =
        encoded {
          message(
            2,
            encoded {
              string(1, ref)
              children.forEach { ViewComponent.ADAPTER.encodeWithTag(this, 5, it) }
            },
          )
        }
    )

  /**
   * A stored Form translated to Spanish (its default language) and English, encoded and decoded
   * again as it is when read from storage.
   */
  private fun storedForm(): FormDef {
    val form =
      FormDef(
        form_id = "plot_visit",
        title = "Visita",
        model =
          ModelDef(
            secondary_instances =
              listOf(
                SecondaryInstance(
                  id = "shade",
                  rows =
                    listOf(
                      secondaryInstanceRow("name" to "yes", "itextId" to "shade-0"),
                      secondaryInstanceRow("name" to "no", "itextId" to "shade-1"),
                    ),
                )
              ),
            bindings =
              listOf("name", "crop", "shade", "household/age").map {
                FieldBinding(field_path = it)
              },
            unknownFields = translations,
          ),
        view =
          ViewDef(
            components =
              listOf(
                question("name", hint = translated("/data/name:hint")),
                ViewComponent(
                  control =
                    ControlDef(
                      field_ref = "crop",
                      type = ControlType.CONTROL_TYPE_SELECT_ONE,
                      label = translated("/data/crop:label"),
                      choices =
                        listOf(
                          ChoiceItem(
                            value_ = "coffee",
                            label = translated("/data/crop/coffee:label"),
                          ),
                          ChoiceItem(
                            value_ = "cocoa",
                            label = translated("/data/crop/cocoa:label"),
                          ),
                        ),
                    )
                ),
                ViewComponent(
                  control =
                    ControlDef(
                      field_ref = "shade",
                      type = ControlType.CONTROL_TYPE_SELECT_ONE,
                      label = LabelDef(text = "shade"),
                      itemset =
                        ItemsetDef(
                          instance_id = "shade",
                          value_ref = "name",
                          label_ref = "jr:itext(itextId)",
                        ),
                    )
                ),
                group("household", question("age")),
              )
          ),
        unknownFields = encoded { string(4, "es") },
      )
    return FormDef.ADAPTER.decode(FormDef.ADAPTER.encode(form))
  }
}
