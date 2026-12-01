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
package org.openforis.collectone.v2.app.domain.model.editor.plotreview

import kotlin.math.ceil
import org.openforis.collectone.v2.app.domain.model.editor.DatasetKind
import org.openforis.collectone.v2.app.domain.model.editor.EditorChoice
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.v2.app.domain.model.editor.EditorSaveTo
import org.openforis.collectone.v2.app.domain.model.editor.EditorStatusBadge
import org.openforis.collectone.v2.app.domain.model.editor.EditorStatusConfig
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.FormDatasetLinks
import org.openforis.collectone.v2.app.domain.model.editor.FormIds
import org.openforis.collectone.v2.app.domain.model.editor.RelevanceOperator
import org.openforis.collectone.v2.app.domain.model.editor.SamplePlotProperties
import org.openforis.collectone.v2.app.domain.model.editor.SaveToMode
import org.openforis.collectone.v2.app.domain.model.editor.SaveToRules
import org.openforis.collectone.v2.app.domain.model.editor.StatusConditionSubject
import org.openforis.collectone.v2.app.domain.model.editor.StatusMarkerSymbol
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.v2.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.v2.app.domain.model.editor.derivation.SurveyEditorDerivation
import org.openforis.collectone.v2.app.domain.model.editor.form
import org.openforis.collectone.v2.app.domain.model.editor.structure.withoutQuestions

/**
 * How the sample plots of a generated Map layer are reviewed: interpreters first check each plot on
 * imagery in the web dashboard and, optionally, field crews then verify the plots that need it in
 * the mobile app (see `docs/product/ceo-integration.md`, "Base Case User Journey").
 */
data class PlotReviewOptions(
  /** Whether plots that need a visit are verified in the field with a mobile-only Form. */
  val fieldValidation: Boolean = false,
  /**
   * Desk confidence (0–100) below which plots go to the field automatically, or `0` to only send
   * the plots interpreters flag. Only used with [fieldValidation].
   */
  val autoFlagBelowConfidence: Int = DEFAULT_CONFIDENCE_THRESHOLD,
  /**
   * How many randomly chosen plots also go to the field, so the accuracy of desk checks can be
   * measured. Picked by the plots' shuffled `sample_order`. Only used with [fieldValidation].
   */
  val spotCheckCount: Int = 0,
  /**
   * Whether field crews see the desk answers on each plot. Off keeps field checks blind: the desk
   * answers are only kept in the desk check's submissions. Only used with [fieldValidation];
   * desk-only reviews always save them to the plot.
   */
  val showDeskAnswersInField: Boolean = true,
) {
  companion object {
    const val DEFAULT_CONFIDENCE_THRESHOLD = 50
  }
}

/**
 * The review Forms of a generated Map layer in a survey draft, and the [options] they implement.
 */
data class PlotReviewSetup(
  /** Key of the web-only Form interpreters fill in for each plot, or `null` if there's none. */
  val deskFormKey: String? = null,
  /** Key of the mobile-only Form field crews fill in, or `null` if there's none. */
  val fieldFormKey: String? = null,
  val options: PlotReviewOptions = PlotReviewOptions(),
) {
  /** Whether plots are checked on imagery, i.e. the desk Form exists. */
  val isEnabled: Boolean
    get() = deskFormKey != null
}

/**
 * Sets up the Forms that review the sample plots of a generated Map layer. Pure.
 * - **Desk check** (web only) updates each plot with what interpreters see on imagery and their
 *   confidence, and marks it `✓ Desk verified`, or `! Needs field validation` when it should be
 *   verified in the field (flagged by the interpreter, below the confidence threshold, or picked as
 *   a random spot check). It's either a new **Desk visual check** Form or an existing Form that
 *   updates the plots (such as the create-survey wizard's interpretation Form), adopted as is.
 * - **Field verification** (mobile only, optional) updates plots with what crews find on the
 *   ground, and marks them `✓ Field verified` or `✕ Not reachable`.
 *
 * The Forms are the setup's only record: [setup] reads it back from the Forms that update the layer
 * and have the review questions (found by name), so organizers can keep editing the Forms. [apply]
 * adds or removes the review questions and rewrites the parts of the Forms the review relies on:
 * where they're available, what they save to the plots, and their status rules.
 */
object PlotReviewWorkflow {
  /** Desk question (and plot property): land cover seen on imagery. */
  const val DESK_LAND_COVER = "desk_land_cover"

  /** Desk question (and plot property): interpreter's confidence, 0–100. */
  const val DESK_CONFIDENCE = "desk_confidence"

  /** Desk question: whether the plot needs a field visit. */
  const val NEEDS_FIELD_CHECK = "needs_field_check"

  /** Desk question (and plot property): what the field crew should check. */
  const val FLAG_REASON = "flag_reason"

  /** Field question (and plot property): whether the crew could reach the plot. */
  const val PLOT_REACHED = "plot_reached"

  /** Field question: the crew's location at the plot center (keeps the plot's geometry). */
  const val FIELD_LOCATION = "field_location"

  /** Field question (and plot property): land cover found on the ground. */
  const val FIELD_LAND_COVER = "field_land_cover"

  /** Field question: photo of the plot. */
  const val FIELD_PHOTO = "field_photo"

  /** Field question (and plot property): the crew's notes. */
  const val FIELD_NOTES = "field_notes"

  const val YES = "yes"

  const val NO = "no"

  const val DESK_FORM_TITLE = "Desk visual check"

  const val FIELD_FORM_TITLE = "Field verification"

  /** Spot checks [suggestedSpotCheckCount] suggests before plots are generated. */
  private const val DEFAULT_SPOT_CHECKS = 10

  /** Most spot checks [suggestedSpotCheckCount] suggests. */
  private const val MAX_SUGGESTED_SPOT_CHECKS = 100

  val NEEDS_FIELD_VALIDATION =
    EditorStatusBadge(StatusMarkerSymbol.ALERT, "#D13135", "Needs field validation")

  val DESK_VERIFIED = EditorStatusBadge(StatusMarkerSymbol.CHECK, "#2278CF", "Desk verified")

  val FIELD_VERIFIED = EditorStatusBadge(StatusMarkerSymbol.CHECK, "#3C8D40", "Field verified")

  val NOT_REACHABLE = EditorStatusBadge(StatusMarkerSymbol.CROSS, "#80868B", "Not reachable")

  /** IPCC land-use categories: the land cover classes both review Forms start with. */
  val LAND_COVER_CHOICES: List<EditorChoice> =
    listOf(
      EditorChoice("forest_land", "Forest land", colorHex = "#3C8D40"),
      EditorChoice("cropland", "Cropland", colorHex = "#F9BF40"),
      EditorChoice("grassland", "Grassland", colorHex = "#F37C22"),
      EditorChoice("wetlands", "Wetlands", colorHex = "#2278CF"),
      EditorChoice("settlements", "Settlements", colorHex = "#D13135"),
      EditorChoice("other_land", "Other land", colorHex = "#8D6E63"),
    )

  internal val YES_NO = listOf(EditorChoice(YES, "Yes"), EditorChoice(NO, "No"))

  /**
   * Questions only a desk check has; a Form updating the layer with one of them is its desk check.
   */
  private val DESK_QUESTIONS = setOf(DESK_LAND_COVER, DESK_CONFIDENCE, NEEDS_FIELD_CHECK)

  /** Questions the review adds to a desk check, removed again when the review is turned off. */
  private val ADDED_DESK_QUESTIONS = setOf(DESK_CONFIDENCE, NEEDS_FIELD_CHECK, FLAG_REASON)

  /** Plot properties the review Forms may write; dropped from the layer once nothing uses them. */
  private val REVIEW_PROPERTIES =
    setOf(
      DESK_LAND_COVER,
      DESK_CONFIDENCE,
      FLAG_REASON,
      PLOT_REACHED,
      FIELD_LAND_COVER,
      FIELD_NOTES,
    )

  /**
   * Random spot checks suggested for a layer of [plotCount] plots: 10% of them (1 to 100), or 10
   * before plots are generated.
   */
  fun suggestedSpotCheckCount(plotCount: Int): Int =
    if (plotCount <= 0) {
      DEFAULT_SPOT_CHECKS
    } else {
      ceil(plotCount / 10.0).toInt().coerceIn(1, MAX_SUGGESTED_SPOT_CHECKS)
    }

  /**
   * The review setup of layer [datasetKey] in [draft]. Without field validation, the options hold
   * the defaults field validation would start with.
   */
  fun setup(draft: SurveyEditorDraft, datasetKey: String): PlotReviewSetup {
    val layer = draft.datasets.firstOrNull { it.key == datasetKey } ?: return PlotReviewSetup()
    val desk = deskForm(draft.forms, layer)
    val field = fieldForm(draft.forms, layer, excludeKey = desk?.key)
    val defaults =
      PlotReviewOptions(
        fieldValidation = field != null,
        spotCheckCount = suggestedSpotCheckCount(layer.rows.size),
      )
    if (desk == null || field == null) return PlotReviewSetup(desk?.key, field?.key, defaults)
    val form = desk.form
    val rules = form.saveTo.status.rules
    val thresholdRule = rules.firstOrNull {
      it.subject == StatusConditionSubject.QUESTION &&
        it.operator == RelevanceOperator.LESS_THAN &&
        form.find(it.questionKey)?.name == DESK_CONFIDENCE
    }
    val spotCheckRule = rules.firstOrNull {
      it.subject == StatusConditionSubject.ENTITY_PROPERTY &&
        it.operator == RelevanceOperator.LESS_THAN &&
        it.property == SamplePlotProperties.SAMPLE_ORDER
    }
    return PlotReviewSetup(
      deskFormKey = desk.key,
      fieldFormKey = field.key,
      options =
        PlotReviewOptions(
          fieldValidation = true,
          autoFlagBelowConfidence = thresholdRule?.value?.toDoubleOrNull()?.toInt() ?: 0,
          // `sample_order` counts from 1, so "less than N + 1" picks N plots.
          spotCheckCount =
            spotCheckRule?.value?.toDoubleOrNull()?.toInt()?.minus(1)?.coerceAtLeast(0) ?: 0,
          showDeskAnswersInField =
            deskAnswers(form).any { form.saveTo.propertyFor(it.key) != null },
        ),
    )
  }

  /**
   * [draft] with the review Forms of layer [datasetKey] set up for [options]. The desk check is
   * Form [deskFormKey] when given (adopting it), else the layer's current desk check, else a new
   * **Desk visual check** Form; the field Form is added or removed per
   * [PlotReviewOptions.fieldValidation]. Properties the Forms write are added to the layer.
   */
  fun apply(
    draft: SurveyEditorDraft,
    datasetKey: String,
    options: PlotReviewOptions,
    deskFormKey: String? = null,
    newFormId: () -> String = FormIds::newFormId,
  ): SurveyEditorDraft {
    val layer =
      draft.datasets.firstOrNull { it.key == datasetKey && it.kind == DatasetKind.MAP_LAYER }
        ?: return draft
    var nextKeyId = draft.nextKeyId
    var forms = draft.forms
    val titles = forms.map { it.form.title }.toMutableList()
    fun uniqueTitle(base: String) = FormDatasetLinks.uniqueTitle(base, titles).also { titles += it }

    val existingDesk =
      forms.firstOrNull { it.key == deskFormKey && it.form.updates(layer) }
        ?: deskForm(forms, layer)
    val deskKey = existingDesk?.key ?: "f${nextKeyId++}"
    val desk =
      PlotReviewFormConfiguration.configureDesk(
        existingDesk?.form
          ?: PlotReviewFormTemplates.newDeskForm(newFormId(), uniqueTitle(DESK_FORM_TITLE), layer),
        layer,
        options,
      )
    forms = forms.upsert(deskKey, desk)

    val existingField = fieldForm(forms, layer, excludeKey = deskKey)
    if (options.fieldValidation) {
      val fieldKey = existingField?.key ?: "f${nextKeyId++}"
      val field =
        PlotReviewFormConfiguration.configureField(
          existingField?.form
            ?: PlotReviewFormTemplates.newFieldForm(
              newFormId(),
              uniqueTitle(FIELD_FORM_TITLE),
              layer,
            )
        )
      forms = forms.upsert(fieldKey, field)
    } else if (existingField != null) {
      forms = forms.filterNot { it.key == existingField.key }
    }

    val updatedLayer =
      withoutUnusedReviewProperties(
        forms
          .filter { it.form.updates(layer) }
          .fold(layer) { d, entry -> SurveyEditorDerivation.withMappedProperties(d, entry.form) },
        forms,
      )
    return draft.copy(
      forms = forms,
      datasets = draft.datasets.map { if (it.key == layer.key) updatedLayer else it },
      nextKeyId = nextKeyId,
    )
  }

  /**
   * [draft] without the review of layer [datasetKey]: the field Form is removed, and so is the desk
   * check if it's a **Desk visual check** Form. An adopted desk check stays, without the questions
   * and status rules the review added.
   */
  fun remove(draft: SurveyEditorDraft, datasetKey: String): SurveyEditorDraft {
    val layer = draft.datasets.firstOrNull { it.key == datasetKey } ?: return draft
    val desk = deskForm(draft.forms, layer)
    val field = fieldForm(draft.forms, layer, excludeKey = desk?.key)
    if (desk == null && field == null) return draft
    val forms =
      draft.forms.mapNotNull { entry ->
        when {
          entry.key == field?.key -> null
          entry.key != desk?.key -> entry
          entry.form.has(DESK_LAND_COVER) -> null
          else -> entry.copy(form = withoutReview(entry.form))
        }
      }
    return draft.copy(
      forms = forms,
      datasets =
        draft.datasets.map {
          if (it.key == layer.key) withoutUnusedReviewProperties(it, forms) else it
        },
    )
  }

  private fun deskForm(forms: List<SurveyEditorForm>, layer: EntityDataset): SurveyEditorForm? =
    forms.firstOrNull { entry ->
      entry.form.updates(layer) && entry.form.questions.any { it.name in DESK_QUESTIONS }
    }

  private fun fieldForm(
    forms: List<SurveyEditorForm>,
    layer: EntityDataset,
    excludeKey: String?,
  ): SurveyEditorForm? = forms.firstOrNull {
    it.key != excludeKey && it.form.updates(layer) && it.form.has(FIELD_LAND_COVER)
  }

  private fun EditorForm.updates(layer: EntityDataset): Boolean =
    saveTo.mode == SaveToMode.UPDATE && saveTo.targetDatasetId == layer.id

  private fun EditorForm.has(name: String): Boolean = questions.any { it.name == name }

  /** Desk questions whose answers describe the plot: all but the flagging questions. */
  internal fun deskAnswers(form: EditorForm): List<EditorQuestion> =
    SaveToRules.savableQuestions(form).filter {
      !it.type.isGeometry && it.name != NEEDS_FIELD_CHECK && it.name != FLAG_REASON
    }

  private fun List<SurveyEditorForm>.upsert(key: String, form: EditorForm): List<SurveyEditorForm> =
    if (any { it.key == key }) map { if (it.key == key) it.copy(form = form) else it }
    else this + SurveyEditorForm(key, form)

  /** [questions] without those named in [names], and without display logic that pointed at them. */
  internal fun withoutQuestions(
    questions: List<EditorQuestion>,
    names: Set<String>,
  ): Pair<List<EditorQuestion>, Set<String>> {
    val removed = questions.filter { it.name in names }.map { it.key }.toSet()
    val kept =
      questions
        .filterNot { it.key in removed }
        .map { q -> if (q.relevance?.sourceQuestionKey in removed) q.copy(relevance = null) else q }
    return kept to removed
  }

  /** [form] without the questions and status rules a review added to it. */
  private fun withoutReview(form: EditorForm): EditorForm {
    val (questions, removedKeys) = withoutQuestions(form.questions, ADDED_DESK_QUESTIONS)
    val saveTo = removedKeys.fold(form.saveTo, EditorSaveTo::withoutQuestion)
    return form.copy(questions = questions, saveTo = saveTo.copy(status = EditorStatusConfig()))
  }

  /**
   * [layer] without the review properties that no Form updating it writes and no plot has a value
   * for, e.g. the field properties after field validation is turned off.
   */
  private fun withoutUnusedReviewProperties(
    layer: EntityDataset,
    forms: List<SurveyEditorForm>,
  ): EntityDataset {
    val written =
      forms
        .filter { it.form.updates(layer) }
        .flatMap { it.form.saveTo.mappings.mapNotNull { m -> m.property } }
        .toSet()
    val unused =
      layer.properties
        .map { it.name }
        .filter { name ->
          name in REVIEW_PROPERTIES &&
            name !in written &&
            layer.rows.none { !it.values[name].isNullOrBlank() }
        }
        .toSet()
    return if (unused.isEmpty()) layer
    else layer.copy(properties = layer.properties.filterNot { it.name in unused })
  }
}
