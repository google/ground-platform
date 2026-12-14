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
package org.openforis.collectone.core.forms.model

import com.squareup.wire.ProtoAdapter
import com.squareup.wire.ProtoReader
import okio.Buffer
import okio.ByteString
import org.openforis.collectone.core.forms.media.ChoiceImages
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.SecondaryInstance
import org.openforis.collectone.proto.forms.TypedValue

// Forms saved before form translations were removed still carry them: the removed
// `FormDef.default_language` (4), `ModelDef.translations` (4) and `LabelDef.text_id` (2) fields
// decode as unknown fields. This reads just enough of them to turn every translated text into the
// plain text of the Form's default language.

/**
 * The texts of a Form saved before form translations were removed: for each text ID, the text in
 * the Form's default language, or in the first other language that has one.
 */
public class LegacyTranslations
private constructor(
  private val texts: Map<String, String>,
  private val images: Map<String, String>,
) {

  /** The text saved for [textId], or `null` when no language has one. */
  public fun text(textId: String): String? = texts[textId]

  /** The image URI saved for [textId], or `null` when it has none. */
  public fun imageUri(textId: String): String? = images[textId]

  /** [label] as plain text: the text of the ID it was saved with, when it has one. */
  public fun resolve(label: LabelDef): LabelDef {
    val textId = label.legacyTextId() ?: return label
    return label.copy(text = text(textId) ?: label.text, unknownFields = ByteString.EMPTY)
  }

  /** [control] with its label, hint and choice labels as plain text. */
  public fun resolve(control: ControlDef): ControlDef =
    control.copy(
      label = control.label?.let(::resolve),
      hint = control.hint?.let(::resolve),
      choices = control.choices.map { choice -> choice.copy(label = choice.label?.let(::resolve)) },
      itemset =
        control.itemset?.let { itemset ->
          if (legacyTextIdColumn(itemset.label_ref) != null) {
            itemset.copy(label_ref = LABEL_COLUMN)
          } else {
            itemset
          }
        },
    )

  /**
   * [instance] with the text IDs in [textIdColumn] replaced by their text: in place when rows hold
   * the IDs in their [labelColumn], else in a new label column.
   */
  internal fun resolve(
    instance: SecondaryInstance,
    textIdColumn: String,
    labelColumn: String = LABEL_COLUMN,
  ): SecondaryInstance =
    instance.copy(rows = instance.rows.map { row -> resolve(row, textIdColumn, labelColumn) })

  private fun resolve(row: RecordNode, textIdColumn: String, labelColumn: String): RecordNode {
    val textId = row.fields[textIdColumn]?.scalar_value?.string_value.orEmpty()
    val text = text(textId)
    if (textId.isEmpty() || (text == null && textIdColumn == labelColumn)) return row
    val fields = row.fields.toMutableMap()
    fields.remove(textIdColumn)
    fields[labelColumn] =
      row.fields[labelColumn]?.takeIf { text == null } ?: stringValue(text ?: textId)
    val imageUri = imageUri(textId)
    if (imageUri != null && ChoiceImages.IMAGE_COLUMN !in fields) {
      fields[ChoiceImages.IMAGE_COLUMN] = stringValue(imageUri)
    }
    return row.copy(fields = fields)
  }

  internal fun resolve(binding: FieldBinding): FieldBinding =
    binding.copy(
      constraint_message = message(binding.constraint_message, binding.field_path, "constraintMsg"),
      required_message = message(binding.required_message, binding.field_path, "requiredMsg"),
    )

  private fun message(raw: String, fieldPath: String, kind: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) {
      val path = fieldPath.trim('/')
      val paths = listOf("/$path", path, path.substringAfter('/'))
      return paths.firstNotNullOfOrNull { text("$it:jr:$kind") ?: text("$it:$kind") }.orEmpty()
    }
    val textId = ITEXT_CALL.matchEntire(trimmed)?.groupValues?.get(1)?.trim('\'', '"')
    return if (textId != null) text(textId).orEmpty() else text(trimmed) ?: raw
  }

  public companion object {
    /** The translations [formDef] was saved with, or `null` when it never had any. */
    public fun of(formDef: FormDef): LegacyTranslations? {
      val languages = formDef.model?.unknownFields?.let(::readLanguages).orEmpty()
      if (languages.isEmpty()) return null
      val defaultName = readString(formDef.unknownFields, DEFAULT_LANGUAGE_TAG)
      val default =
        languages.firstOrNull { defaultName.isNotBlank() && it.name.equals(defaultName, true) }
          ?: languages.firstOrNull { it.isDefault }
          ?: languages.first()
      val ordered = listOf(default) + (languages - default)
      val texts = mutableMapOf<String, String>()
      val images = mutableMapOf<String, String>()
      ordered.forEach { language ->
        language.strings.forEach { (id, string) ->
          if (id !in texts && string.text.isNotEmpty()) texts[id] = string.text
          if (id !in images && string.imageUri.isNotBlank()) images[id] = string.imageUri
        }
      }
      return LegacyTranslations(texts, images)
    }

    /**
     * The column holding each row's text ID when [labelRef] is `jr:itext(<column>)`, else `null`.
     */
    internal fun legacyTextIdColumn(labelRef: String): String? =
      ITEXT_CALL.matchEntire(labelRef.trim())?.groupValues?.get(1)?.takeIf(COLUMN_NAME::matches)

    private val ITEXT_CALL = Regex("""^jr:itext\(\s*(.+?)\s*\)$""")
    private val COLUMN_NAME = Regex("""[A-Za-z_][A-Za-z0-9_.-]*""")
    private const val LABEL_COLUMN = "label"
  }
}

/**
 * This Form with every translated text replaced by its text in the Form's default language (the
 * first other language that has one otherwise), for a Form saved before form translations were
 * removed. A Form that never had translations is returned as is.
 */
public fun FormDef.withLegacyTranslationsResolved(): FormDef {
  val translations = LegacyTranslations.of(this) ?: return this
  val itemsets = view?.components.orEmpty().mapNotNull { it.control?.itemset }
  // Choice lists whose labels are text IDs: looked up with `jr:itext(<column>)`, or held in the
  // label column itself. A list no question at the top level uses may belong to a question of a
  // group or repeat, which the editor wrote with its text IDs in `itextId`.
  val textIdColumns =
    itemsets
      .mapNotNull { itemset ->
        LegacyTranslations.legacyTextIdColumn(itemset.label_ref)?.let { itemset.instance_id to it }
      }
      .toMap()
  val labelColumns =
    itemsets
      .filter { it.label_ref.isNotBlank() }
      .associate { it.instance_id to it.label_ref.trim() }
  return copy(
    model =
      model?.copy(
        secondary_instances =
          model.secondary_instances.map { instance ->
            val textIdColumn = textIdColumns[instance.id]
            val labelColumn = labelColumns[instance.id]
            when {
              textIdColumn != null -> translations.resolve(instance, textIdColumn)
              labelColumn != null -> translations.resolve(instance, labelColumn, labelColumn)
              else -> translations.resolve(instance, EDITOR_TEXT_ID_COLUMN)
            }
          },
        bindings = model.bindings.map(translations::resolve),
        unknownFields = ByteString.EMPTY,
      ),
    view =
      view?.copy(
        components =
          view.components.map { component ->
            component.control?.let { component.copy(control = translations.resolve(it)) }
              ?: component
          }
      ),
    unknownFields = ByteString.EMPTY,
  )
}

private class LegacyLanguage(
  val name: String,
  val isDefault: Boolean,
  val strings: Map<String, LegacyString>,
)

private class LegacyString(val text: String, val imageUri: String)

private fun stringValue(value: String): FieldValue =
  FieldValue(scalar_value = TypedValue(string_value = value))

/** The text ID this label was saved with, or `null` when it never had one. */
private fun LabelDef.legacyTextId(): String? =
  readString(unknownFields, TEXT_ID_TAG).takeIf { it.isNotEmpty() }

/** The last string saved under [tag] in [unknownFields], or "" when there is none. */
private fun readString(unknownFields: ByteString, tag: Int): String {
  if (unknownFields.size == 0) return ""
  var value = ""
  readMessage(ProtoReader(Buffer().write(unknownFields))) { reader, fieldTag ->
    if (fieldTag == tag) value = ProtoAdapter.STRING.decode(reader) else reader.skip()
  }
  return value
}

/** The languages of the `TranslationCatalog` saved in a `ModelDef`'s [unknownFields]. */
private fun readLanguages(unknownFields: ByteString): List<LegacyLanguage> {
  if (unknownFields.size == 0) return emptyList()
  val languages = mutableListOf<LegacyLanguage>()
  readMessage(ProtoReader(Buffer().write(unknownFields))) { model, modelTag ->
    if (modelTag == TRANSLATIONS_TAG) {
      readMessage(model) { catalog, catalogTag ->
        if (catalogTag == LANGUAGES_TAG) languages += readLanguage(catalog) else catalog.skip()
      }
    } else {
      model.skip()
    }
  }
  return languages
}

private fun readLanguage(reader: ProtoReader): LegacyLanguage {
  var name = ""
  var isDefault = false
  val strings = mutableMapOf<String, LegacyString>()
  readMessage(reader) { language, tag ->
    when (tag) {
      LANGUAGE_NAME_TAG -> name = ProtoAdapter.STRING.decode(language)
      LANGUAGE_IS_DEFAULT_TAG -> isDefault = ProtoAdapter.BOOL.decode(language)
      LANGUAGE_STRINGS_TAG -> {
        var id = ""
        var string = LegacyString(text = "", imageUri = "")
        readMessage(language) { entry, entryTag ->
          when (entryTag) {
            MAP_KEY_TAG -> id = ProtoAdapter.STRING.decode(entry)
            MAP_VALUE_TAG -> string = readLocalizedString(entry)
            else -> entry.skip()
          }
        }
        strings[id] = string
      }
      else -> language.skip()
    }
  }
  return LegacyLanguage(name, isDefault, strings)
}

private fun readLocalizedString(reader: ProtoReader): LegacyString {
  var text = ""
  var imageUri = ""
  readMessage(reader) { string, tag ->
    when (tag) {
      STRING_VALUE_TAG -> text = ProtoAdapter.STRING.decode(string)
      STRING_MEDIA_TAG ->
        readMessage(string) { media, mediaTag ->
          if (mediaTag == MEDIA_IMAGE_URI_TAG) {
            imageUri = ProtoAdapter.STRING.decode(media)
          } else {
            media.skip()
          }
        }
      else -> string.skip()
    }
  }
  return LegacyString(text, imageUri)
}

/** Reads the message [reader] is positioned on, handing each field's tag to [readField]. */
private inline fun readMessage(reader: ProtoReader, readField: (ProtoReader, Int) -> Unit) {
  val token = reader.beginMessage()
  while (true) {
    val tag = reader.nextTag()
    if (tag == -1) break
    readField(reader, tag)
  }
  reader.endMessageAndGetUnknownFields(token)
}

private const val EDITOR_TEXT_ID_COLUMN = "itextId"
private const val DEFAULT_LANGUAGE_TAG = 4
private const val TRANSLATIONS_TAG = 4
private const val TEXT_ID_TAG = 2
private const val LANGUAGES_TAG = 1
private const val LANGUAGE_NAME_TAG = 1
private const val LANGUAGE_IS_DEFAULT_TAG = 2
private const val LANGUAGE_STRINGS_TAG = 3
private const val MAP_KEY_TAG = 1
private const val MAP_VALUE_TAG = 2
private const val STRING_VALUE_TAG = 1
private const val STRING_MEDIA_TAG = 4
private const val MEDIA_IMAGE_URI_TAG = 1
