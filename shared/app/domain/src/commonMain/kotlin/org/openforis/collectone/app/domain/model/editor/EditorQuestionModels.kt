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
package org.openforis.collectone.app.domain.model.editor

/**
 * Platform the Form editor's canvas and **Preview** reproduce. Mobile shows the one-question-per-
 * screen flow; web shows the dashboard's compact layout, where every question is a collapsible card
 * stacked in the right-hand panel.
 */
enum class FormPreviewTarget {
  MOBILE,
  WEB,
}

/**
 * Question types offered by the visual Form editor, each mapped to the XForms bind `type` and body
 * control element it generates (per the ODK XForms specification, "Bind attributes" and "Body
 * elements" sections).
 */
enum class EditorQuestionType(
  val defaultNamePrefix: String,
  val bindType: String,
  val bodyElement: String,
  val appearance: String = "",
  val mediaType: String = "",
  val isReadOnly: Boolean = false,
  val hasChoices: Boolean = false,
  val isNumeric: Boolean = false,
  /**
   * Whether the answer is a geometry (`geopoint`, `geotrace`, or `geoshape`). The first geometry
   * question becomes a new map feature's geometry; see [EditorQuestion.capture] for how collectors
   * record it.
   */
  val isGeometry: Boolean = false,
) {
  TEXT("text", bindType = "string", bodyElement = "input"),
  LONG_TEXT(
    "notes",
    bindType = "string",
    bodyElement = "input",
    appearance = "multiline",
  ),
  NUMBER("number", bindType = "int", bodyElement = "input", isNumeric = true),
  SELECT_ONE(
    "choice",
    bindType = "select1",
    bodyElement = "select1",
    hasChoices = true,
  ),
  SELECT_MULTIPLE(
    "choices",
    bindType = "select",
    bodyElement = "select",
    hasChoices = true,
  ),
  DATE("date", bindType = "date", bodyElement = "input"),
  LOCATION("location", bindType = "geopoint", bodyElement = "input", isGeometry = true),
  LINE("line", bindType = "geotrace", bodyElement = "input", isGeometry = true),
  POLYGON("polygon", bindType = "geoshape", bodyElement = "input", isGeometry = true),
  PHOTO("photo", bindType = "binary", bodyElement = "upload", mediaType = "image/*"),
  VIDEO("video", bindType = "binary", bodyElement = "upload", mediaType = "video/*"),
  AUDIO("audio", bindType = "binary", bodyElement = "upload", mediaType = "audio/*"),
  NOTE("note", bindType = "string", bodyElement = "input", isReadOnly = true);

  /**
   * Whether the answer is a media file (photo, video, or audio) collected through an XForms
   * `<upload mediatype="…">` control; see [EditorQuestion.mediaSource] for how collectors provide
   * it.
   */
  val isMedia: Boolean
    get() = bodyElement == "upload"

  /** Whether this question type is available when adding or choosing questions for web forms. */
  val isSupportedOnWeb: Boolean
    get() = true

  /** Whether this question type can be displayed and answered inside Google Earth map balloons. */
  val isSupportedInGoogleEarth: Boolean
    get() = !isGeometry && !isMedia

  /** Whether a question of this type can be toggled on to label map features. */
  val canLabelMapFeature: Boolean
    get() = this == TEXT || this == SELECT_ONE
}

/**
 * How collectors provide a media question's answer. Mirrors the shared form runner's reading of the
 * ODK `new` appearance: with it, collectors must capture a fresh photo / video / recording; without
 * it they may also pick an existing file from their device.
 */
enum class MediaSource(val appearance: String) {
  CAPTURE_OR_UPLOAD(""),
  CAPTURE_ONLY("new"),
}

/**
 * How collectors record a geometry question's answer on mobile. Mirrors the shared form runner's
 * reading of the body `appearance`: without `placement-map` a `geopoint` is locked to the device's
 * live GPS fix and a `geotrace` / `geoshape` to a GPS walk. On the web dashboard, all geometry
 * questions are drawn directly on the map regardless of this setting.
 */
enum class GeometryCapture(val appearance: String) {
  GPS_ONLY(""),
  GPS_OR_MAP("placement-map"),
}

/**
 * A single `<item>` of a `select1` / `select` question.
 *
 * @property image optional picture shown next to the label; exported as an XForms itext `image`
 *   form (XLSForm `media::image` column).
 * @property colorHex optional `#RRGGBB` display color. Specific to Collect One, so it is never
 *   written to XForms.
 * @property code code-list value of the question's linked concept that this choice stands for (e.g.
 *   the choice "Café" → `coffee`), exported as the `collectone_code` extra choice column
 *   (`ChoiceItem.properties["collectone_code"]`), or `null` when unmapped.
 */
data class EditorChoice(
  val value: String,
  val label: String,
  val image: EditorChoiceImage? = null,
  val colorHex: String? = null,
  val code: String? = null,
  /** Translations of [label] keyed by language code (excluding the survey's default language). */
  val labelTranslations: Map<String, String> = emptyMap(),
  val parentValue: String = "",
) {
  /**
   * Returns the raw label authored for [language], or [label] when [language] is blank or matches
   * [defaultLanguage].
   */
  fun labelIn(language: String, defaultLanguage: String = "default"): String =
    if (isDefaultEditorLanguage(language, defaultLanguage)) {
      label
    } else {
      lookupEditorTranslation(labelTranslations, language).orEmpty()
    }

  /**
   * Returns the label to display in [language], falling back to the default [label] when no
   * translation has been entered yet.
   */
  fun displayLabel(language: String, defaultLanguage: String = "default"): String =
    labelIn(language, defaultLanguage).ifBlank { label }

  /** Returns a copy with the label for [language] set to [value]. */
  fun withLabelIn(language: String, defaultLanguage: String, value: String): EditorChoice =
    if (isDefaultEditorLanguage(language, defaultLanguage)) {
      copy(label = value)
    } else {
      copy(labelTranslations = updateEditorTranslationMap(labelTranslations, language, value))
    }
}

/**
 * An attribute of a question's XForms `<bind>` in a namespace the editor doesn't model (another
 * tool's extension, or a `collectone:concept` naming a concept outside the survey's library), kept
 * so it round-trips (`FieldBinding.foreign_attributes`).
 */
data class EditorForeignAttribute(
  val namespaceUri: String,
  /** Qualified name as written (e.g. `acme:hint-style`). */
  val qualifiedName: String,
  val value: String,
)

/** A small image attached to an [EditorChoice], stored inline as base64. */
data class EditorChoiceImage(val mimeType: String, val base64: String) {
  /** Approximate decoded size in bytes. */
  val sizeBytes: Int
    get() = base64.length / 4 * 3 - base64.takeLast(2).count { it == '=' }

  /** File extension used for the exported media file name. */
  val fileExtension: String
    get() =
      when (mimeType.lowercase()) {
        "image/png" -> "png"
        "image/jpeg",
        "image/jpg" -> "jpg"
        "image/gif" -> "gif"
        "image/webp" -> "webp"
        "image/svg+xml" -> "svg"
        else -> "img"
      }

  companion object {
    /** Long-edge limit, in pixels, applied when picking a choice image. */
    const val MAX_PIXELS = 256

    /** Largest accepted choice image, in bytes, so Forms stay light for offline download. */
    const val MAX_BYTES = 200 * 1024
  }
}

/** Preset choice colors offered by the Form editor, as `name` to `#RRGGBB`. */
object ChoiceColors {
  val palette: List<Pair<String, String>> =
    listOf(
      "Orange" to "#F37C22",
      "Red" to "#D13135",
      "Purple" to "#7A279F",
      "Blue" to "#2278CF",
      "Green" to "#3C8D40",
      "Yellow" to "#F9BF40",
      "Teal" to "#129EAF",
      "Pink" to "#E52592",
      "Brown" to "#8D6E63",
      "Gray" to "#80868B",
    )

  private val HEX_PATTERN = Regex("^#[0-9A-Fa-f]{6}$")

  fun isValidHex(hex: String): Boolean = HEX_PATTERN.matches(hex)

  /** Parses `#RRGGBB` into an opaque ARGB value, or `null` if malformed. */
  fun argb(hex: String?): Long? =
    hex?.takeIf(::isValidHex)?.substring(1)?.toLongOrNull(16)?.let { 0xFF000000 or it }

  fun nameOf(hex: String?): String? = palette.firstOrNull { it.second.equals(hex, true) }?.first
}

/** Comparison used by a question's display (skip) logic. */
enum class RelevanceOperator(
  val symbol: String,
  val needsValue: Boolean = true,
) {
  EQUALS("="),
  NOT_EQUALS("≠"),
  GREATER_THAN(">"),
  LESS_THAN("<"),
  INCLUDES("includes"),
  IS_ANSWERED("answered", needsValue = false);

  companion object {
    /** Operators that make sense when comparing against an answer of [type]. */
    fun availableFor(type: EditorQuestionType): List<RelevanceOperator> =
      when {
        type.isGeometry -> listOf(IS_ANSWERED)
        type == EditorQuestionType.SELECT_MULTIPLE -> listOf(INCLUDES, IS_ANSWERED)
        type.isNumeric -> listOf(EQUALS, NOT_EQUALS, GREATER_THAN, LESS_THAN, IS_ANSWERED)
        type == EditorQuestionType.SELECT_ONE ||
          type == EditorQuestionType.TEXT ||
          type == EditorQuestionType.LONG_TEXT -> listOf(EQUALS, NOT_EQUALS, IS_ANSWERED)
        else -> listOf(IS_ANSWERED)
      }
  }
}

/**
 * Display logic ("show this question only if …") compiled to an XForms `relevant` bind expression.
 * The source is referenced by [EditorQuestion.key] so renaming a question keeps the logic intact.
 */
data class EditorRelevance(
  val sourceQuestionKey: String,
  val operator: RelevanceOperator = RelevanceOperator.EQUALS,
  val value: String = "",
) {
  companion object {
    /**
     * The display logic a designer starts from when a question or section is made to depend on
     * [source]: the first operator for its type, compared against its first choice (from [datasets]
     * for dataset choices), or against nothing when it has no choices or the operator takes no
     * value.
     */
    fun defaultFor(source: EditorQuestion, datasets: List<EditorDataset>): EditorRelevance {
      val operator = RelevanceOperator.availableFor(source.type).first()
      val value =
        if (operator.needsValue) {
          source.resolvedChoices(datasets).firstOrNull()?.value.orEmpty()
        } else {
          ""
        }
      return EditorRelevance(source.key, operator, value)
    }
  }
}

/**
 * A section (group) of questions in the editor, either a singleton group or repeated group.
 *
 * A section is exported as an XForms `<group>` (or `<repeat>` when [repeatable]) whose instance
 * node is named [id]. Group-level [relevance] is exported as the group node's `relevant` bind, so
 * it applies to every question in the section at once: relevance is inherited by descendants (W3C
 * XForms 1.0 section 6.1.4), so the questions inside don't need display logic of their own.
 *
 * @property insertAtIndex question index where an empty section is anchored on the canvas before
 *   its first question is added, or `null` once the section contains questions (or when appended at
 *   the end). Editor-only metadata; never emitted to XForms.
 */
data class EditorSection(
  val id: String,
  val title: String,
  val repeatable: Boolean = false,
  val repeatCountExpression: String = "",
  val relevance: EditorRelevance? = null,
  val insertAtIndex: Int? = null,
) {
  /** Whether the whole section is shown only when its display logic is true. */
  val isConditional: Boolean
    get() = relevance != null
}

/**
 * Where a [EditorQuestionType.SELECT_ONE] or [EditorQuestionType.SELECT_MULTIPLE] question gets its
 * options: a manual list of [EditorChoice]s, a survey Map layer, or a survey Data table.
 */
enum class ChoiceSource {
  MANUAL,
  MAP_LAYER,
  DATA_TABLE;

  val isDataset: Boolean
    get() = this != MANUAL
}

internal fun isDefaultEditorLanguage(language: String, defaultLanguage: String): Boolean =
  language.isBlank() ||
    language.equals("default", ignoreCase = true) ||
    (defaultLanguage.isNotBlank() && language.equals(defaultLanguage, ignoreCase = true))

internal fun lookupEditorTranslation(map: Map<String, String>, language: String): String? {
  if (map.isEmpty() || language.isBlank()) return null
  map[language]?.let {
    return it
  }
  map.entries
    .firstOrNull { it.key.equals(language, ignoreCase = true) }
    ?.value
    ?.let {
      return it
    }
  val base = language.substringBefore('-').substringBefore('_').lowercase()
  return map.entries
    .firstOrNull { it.key.substringBefore('-').substringBefore('_').lowercase() == base }
    ?.value
}

internal fun updateEditorTranslationMap(
  map: Map<String, String>,
  language: String,
  value: String,
): Map<String, String> {
  val key = language.trim()
  if (key.isEmpty()) return map
  val filtered = map.filterKeys { !it.equals(key, ignoreCase = true) }
  return if (value.isEmpty()) filtered else filtered + (key to value)
}

/** How control can move from one screen to another. */
enum class FlowEdgeKind {
  /** Unconditional advance to the adjacent screen. */
  NEXT,
  /** Advance to a screen that is only shown when its display logic is true. */
  CONDITIONAL,
  /** Advance past one or more conditional screens whose logic evaluated false. */
  SKIP,
}

/**
 * A potential transition between flow slots. Slot `0` is the Form start, slots `1..n` are the
 * questions in order, and slot `n + 1` is the final Review & Submit screen.
 */
data class FlowEdge(val from: Int, val to: Int, val kind: FlowEdgeKind) {
  val span: Int
    get() = to - from
}

/** Converts a free-text label into a valid, readable XForms name / choice value. */
fun slugify(text: String, fallback: String = "item"): String {
  val slug =
    text
      .lowercase()
      .map { if (it.isLetterOrDigit() && it.code < 128) it else '_' }
      .joinToString("")
      .replace(Regex("_+"), "_")
      .trim('_')
      .take(40)
  return when {
    slug.isEmpty() -> fallback
    slug.first().isDigit() -> "_$slug"
    else -> slug
  }
}
