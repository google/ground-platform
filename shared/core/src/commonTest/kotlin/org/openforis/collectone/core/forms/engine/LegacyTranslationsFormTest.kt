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
package org.openforis.collectone.core.forms.engine

import com.squareup.wire.ProtoAdapter
import com.squareup.wire.ProtoWriter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import okio.Buffer
import okio.ByteString
import org.openforis.collectone.core.forms.media.ChoiceImages
import org.openforis.collectone.core.forms.model.ControlState
import org.openforis.collectone.core.forms.model.FormState
import org.openforis.collectone.core.forms.model.LegacyTranslations
import org.openforis.collectone.core.forms.model.secondaryInstanceRow
import org.openforis.collectone.core.forms.model.withLegacyTranslationsResolved
import org.openforis.collectone.proto.forms.ChoiceItem
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.ItemsetDef
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.PrimaryInstance
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.forms.SecondaryInstance
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef

/**
 * A form saved while forms could be translated still decodes: the removed fields arrive as Wire
 * unknown fields. The engine must run such a form with the texts of its default language.
 */
class LegacyTranslationsFormTest {

  @Test
  fun initialize_legacyTranslatedForm_showsTheDefaultLanguageLabelAndHint() {
    val name = FormEngine.initialize(legacyForm()).control("/data/name")

    assertEquals("Nombre", name.label?.text)
    assertEquals("Como en su documento", name.hint?.text)
  }

  @Test
  fun initialize_textMissingInTheDefaultLanguage_showsTheFirstLanguageThatHasIt() {
    val crop = FormEngine.initialize(legacyForm()).control("/data/crop")

    assertEquals("Crop", crop.label?.text)
  }

  @Test
  fun initialize_withoutADefaultLanguageName_usesTheLanguageMarkedDefault() {
    val name = FormEngine.initialize(legacyForm(defaultLanguage = "")).control("/data/name")

    assertEquals("Nombre", name.label?.text)
  }

  @Test
  fun initialize_inlineChoices_showTheDefaultLanguageLabels() {
    val crop = FormEngine.initialize(legacyForm()).control("/data/crop")

    assertEquals(listOf("Café", "Cocoa"), crop.options.map { it.label.text })
  }

  @Test
  fun initialize_choiceList_showsTheDefaultLanguageLabelsAndKeepsImages() {
    val shade = FormEngine.initialize(legacyForm()).control("/data/shade")

    assertEquals(listOf("Sí", "No"), shade.options.map { it.label.text })
    assertEquals(
      listOf("jr://images/shade-yes.png", null),
      shade.options.map { it.properties[ChoiceImages.IMAGE_COLUMN] },
    )
  }

  @Test
  fun initialize_choiceListWithTextIdsAsLabels_showsTheDefaultLanguageLabels() {
    val soil = FormEngine.initialize(legacyForm()).control("/data/soil")

    assertEquals(listOf("Arcilla", "sand"), soil.options.map { it.label.text })
  }

  @Test
  fun validation_legacyTranslatedMessages_areReportedInTheDefaultLanguage() {
    val initial = FormEngine.initialize(legacyForm())
    val state = FormEngine.updateFieldValue(initial, "/data/name", text("x"))

    assertEquals(
      listOf("El cultivo es obligatorio", "Demasiado corto"),
      state.validationErrors.map { it.message }.sorted().reversed(),
    )
  }

  @Test
  fun compile_legacyTranslatedForm_dropsTheLegacyFields() {
    val formDef = FormEngine.compile(legacyForm()).formDef

    assertNull(LegacyTranslations.of(formDef))
    assertEquals(0, formDef.unknownFields.size)
    assertEquals(0, formDef.model?.unknownFields?.size)
    assertEquals("label", formDef.view?.components?.get(2)?.control?.itemset?.label_ref)
  }

  @Test
  fun formWithoutTranslations_isLeftAsIs() {
    val plain = FormDef(form_id = "plain", view = ViewDef(components = listOf(input("name"))))

    assertSame(plain, plain.withLegacyTranslationsResolved())
  }

  private fun FormState.control(path: String): ControlState = controls.single {
    it.canonicalPath == path
  }

  private fun text(value: String) = FieldValue(scalar_value = TypedValue(string_value = value))

  private fun input(fieldRef: String) =
    ViewComponent(control = ControlDef(field_ref = fieldRef, type = ControlType.CONTROL_TYPE_INPUT))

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
            "English",
            isDefault = false,
            mapOf(
              "name:label" to localized("Name"),
              "crop:label" to localized("Crop"),
              "crop:coffee" to localized("Coffee"),
              "crop:cocoa" to localized("Cocoa"),
              "shade-0" to localized("Yes"),
              "shade-1" to localized("No"),
            ),
          ),
        )
        message(
          1,
          language(
            "Español",
            isDefault = true,
            mapOf(
              "name:label" to localized("Nombre"),
              "name:hint" to localized("Como en su documento"),
              "crop:label" to localized(""),
              "crop:coffee" to localized("Café"),
              "shade-0" to localized("Sí", imageUri = "jr://images/shade-yes.png"),
              "clay_id" to localized("Arcilla"),
              "/data/name:jr:constraintMsg" to localized("Demasiado corto"),
              "crop_required" to localized("El cultivo es obligatorio"),
            ),
          ),
        )
      },
    )
  }

  private fun choices(fieldRef: String, instance: String, labelRef: String) =
    ViewComponent(
      control =
        ControlDef(
          field_ref = fieldRef,
          type = ControlType.CONTROL_TYPE_SELECT_ONE,
          itemset = ItemsetDef(instance_id = instance, value_ref = "name", label_ref = labelRef),
        )
    )

  private val legacyView =
    ViewDef(
      components =
        listOf(
          ViewComponent(
            control =
              ControlDef(
                field_ref = "/data/name",
                type = ControlType.CONTROL_TYPE_INPUT,
                label = translated("name:label"),
                hint = translated("name:hint"),
              )
          ),
          ViewComponent(
            control =
              ControlDef(
                field_ref = "/data/crop",
                type = ControlType.CONTROL_TYPE_SELECT_ONE,
                label = translated("crop:label"),
                choices =
                  listOf(
                    ChoiceItem(value_ = "coffee", label = translated("crop:coffee")),
                    ChoiceItem(value_ = "cocoa", label = translated("crop:cocoa")),
                  ),
              )
          ),
          choices("/data/shade", instance = "shade", labelRef = "jr:itext(itextId)"),
          choices("/data/soil", instance = "soil", labelRef = "label"),
        )
    )

  /** A form saved in Spanish (the default, removed tag 4 of `FormDef`) and English. */
  private fun legacyForm(defaultLanguage: String = "español") =
    FormDef(
      form_id = "legacy_translated",
      model =
        ModelDef(
          primary_instance =
            PrimaryInstance(
              record_schema =
                RecordSchema(
                  name = "data",
                  fields =
                    listOf("name", "crop", "shade", "soil").map {
                      FieldDefinition(name = it, type = DataType.DATA_TYPE_STRING)
                    },
                )
            ),
          secondary_instances =
            listOf(
              SecondaryInstance(
                id = "shade",
                rows =
                  listOf(
                    secondaryInstanceRow("name" to "yes", "itextId" to "shade-0"),
                    secondaryInstanceRow("name" to "no", "itextId" to "shade-1"),
                  ),
              ),
              SecondaryInstance(
                id = "soil",
                rows =
                  listOf(
                    secondaryInstanceRow("name" to "clay", "label" to "clay_id"),
                    secondaryInstanceRow("name" to "sand", "label" to "sand"),
                  ),
              ),
            ),
          bindings =
            listOf(
              FieldBinding(
                field_path = "/data/name",
                constraint_expression = "string-length(.) > 2",
              ),
              FieldBinding(
                field_path = "/data/crop",
                required_expression = "true()",
                required_message = "jr:itext('crop_required')",
              ),
            ),
          unknownFields = translations,
        ),
      view = legacyView,
      unknownFields =
        if (defaultLanguage.isEmpty()) ByteString.EMPTY else encoded { string(4, defaultLanguage) },
    )
}
