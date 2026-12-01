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
@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package org.openforis.collectone.v2.balloon

import com.squareup.wire.ofEpochSecond
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import openforis.collectone.v1.data.DataMutation
import openforis.collectone.v1.data.EntityMutation
import openforis.collectone.v1.data.EntityRecord
import openforis.collectone.v1.data.MutateDataRequest
import openforis.collectone.v1.data.SubmissionFieldEntryDef
import openforis.collectone.v1.data.SubmissionMutation
import openforis.collectone.v1.data.SubmissionRecord
import openforis.collectone.v1.forms.DataType
import openforis.collectone.v1.forms.FormDef
import openforis.collectone.v1.forms.TypedValue
import org.openforis.collectone.v2.core.forms.model.ComponentState
import org.openforis.collectone.v2.core.forms.model.FinalizationResult
import org.openforis.collectone.v2.core.forms.model.FormState
import org.openforis.collectone.v2.core.forms.temporal.formatIsoInstant
import org.openforis.collectone.v2.core.forms.temporal.formatIsoTime
import org.openforis.collectone.v2.core.forms.ui.FormRunnerViewModel
import org.openforis.collectone.v2.core.forms.ui.FormWizardStep
import org.openforis.collectone.v2.core.forms.ui.formatFieldValueForDisplay
import org.openforis.collectone.v2.core.forms.ui.isEntityReferenceStep
import org.openforis.collectone.v2.core.ids.RecordIds

/** Counts the visible questions in [formDef] (excluding map-feature entity reference steps). */
fun visibleQuestionCount(formDef: FormDef): Int =
  FormRunnerViewModel(formDef = formDef).steps.count { step ->
    step is FormWizardStep.QuestionStep && !isEntityReferenceStep(step)
  }

/** Extracts answered question summaries in display order from [formState]. */
fun extractAnsweredEntries(formState: FormState): List<SubmissionFieldEntryDef> {
  val labelsByPath = mutableMapOf<String, String>()
  fun walk(components: List<ComponentState>) {
    for (component in components) {
      when (component) {
        is ComponentState.ControlState -> {
          val text = component.label?.text?.takeIf { it.isNotBlank() }
          if (text != null) labelsByPath[component.canonicalPath] = text
        }
        is ComponentState.GroupState -> walk(component.children)
        is ComponentState.RepeatGroupState ->
          component.instances.forEach { instance -> walk(instance.children) }
      }
    }
  }
  walk(formState.rootComponents)

  val orderedPaths = (labelsByPath.keys + formState.fieldStates.keys).distinct()
  return buildList {
    for (path in orderedPaths) {
      val fs = formState.fieldStates[path] ?: continue
      val isMetaOrEntityRef =
        fs.dataType == DataType.TYPE_MESSAGE ||
          fs.relativePath == "meta/instanceID" ||
          fs.relativePath.startsWith("meta/") ||
          fs.relativePath.startsWith("__") ||
          fs.canonicalPath.endsWith("/meta/instanceID") ||
          fs.canonicalPath in ENTITY_REF_PATHS ||
          fs.relativePath in ENTITY_REF_PATHS
      if (fs.isRelevant && !fs.isEmpty && !isMetaOrEntityRef) {
        val questionName = fs.relativePath.ifBlank { fs.canonicalPath.trimStart('/') }
        val questionLabel =
          labelsByPath[fs.canonicalPath]
            ?: fs.canonicalPath.substringAfterLast('/').replace('_', ' ')
        add(
          SubmissionFieldEntryDef(
            question_name = questionName,
            question_label = questionLabel,
            answer_value = formatFieldValueForDisplay(fs.value, fs.dataType),
          )
        )
      }
    }
  }
}

/** Formats answered entries and plot metadata as a shareable JSON string for offline copy. */
fun buildSubmissionSummaryJson(
  config: BalloonConfig,
  form: BalloonFormEntry,
  entries: List<SubmissionFieldEntryDef>,
  submissionId: String,
): String = buildJsonObject {
  put("submissionId", submissionId)
  if (config.surveyId.isNotBlank()) put("surveyId", config.surveyId)
  if (config.datasetId.isNotBlank()) put("datasetId", config.datasetId)
  if (config.entityId.isNotBlank()) put("entityId", config.entityId)
  if (config.entityName.isNotBlank()) put("entityLabel", config.entityName)
  if (config.geoId.isNotBlank()) put("geoId", config.geoId)
  put("formId", form.id)
  put("formTitle", form.title)
  putJsonObject("answers") {
    entries.forEach { entry -> put(entry.question_name, entry.answer_value) }
  }
}
  .toString()

/**
 * Builds an idempotent [MutateDataRequest] recording the completed [SubmissionRecord] and (when
 * collected against a map feature) updating the target [EntityRecord]'s `save_to` properties and
 * workflow status (`○` → `◐` → `✓`).
 */
fun buildBalloonMutateDataRequest(
  config: BalloonConfig,
  form: BalloonFormEntry,
  result: FinalizationResult.Success,
  entries: List<SubmissionFieldEntryDef>,
  submissionId: String = RecordIds.newId(),
  clientId: String,
  baseSeq: Long,
  nowEpochSeconds: Long,
): Pair<MutateDataRequest, String> {
  val nowInstant = ofEpochSecond(nowEpochSeconds, 0L)
  val collectorName = config.collectorName.ifBlank { "Google Earth Collector" }
  val submissionMutation =
    DataMutation(
      mutation_id = "mut-sub-$submissionId",
      client_id = clientId,
      client_seq = baseSeq,
      client_timestamp = nowInstant,
      submission_mutation =
        SubmissionMutation(
          submission_id = submissionId,
          form_id = form.id,
          base_revision = 0L,
          upsert =
            SubmissionRecord(
              submission_id = submissionId,
              survey_id = config.surveyId,
              form_id = form.id,
              form_version = form.version,
              entity_id = config.entityId,
              entity_label = config.entityName,
              form_title = form.title,
              collector_name = collectorName,
              collector_email = config.collectorEmail,
              record = result.recordInstance,
              sync_status_key = "SYNCED",
              field_entries = entries,
              client_updated_at = nowInstant,
            ),
        ),
    )

  val saveToProps = mutableMapOf<String, String>()
  result.entityStates.forEach { entityState ->
    entityState.properties.forEach { (key, value) ->
      val formatted = formatTypedSaveToValue(value)
      if (formatted.isNotBlank()) saveToProps[key] = formatted
    }
  }
  if (saveToProps.isEmpty()) {
    entries.forEach { entry -> saveToProps[entry.question_name] = entry.answer_value }
  }

  val (fallbackSymbol, fallbackColor, fallbackStatus) =
    when (config.markerSymbol) {
      "○" -> Triple("◐", "#F9AB00", "In progress")
      else -> Triple("✓", "#1E8E3E", "Completed")
    }
  val nextSymbol = saveToProps["marker-symbol"] ?: fallbackSymbol
  val nextColor = saveToProps["marker-color"] ?: fallbackColor
  val nextStatus = saveToProps["status"] ?: fallbackStatus

  val mutations = buildList {
    add(submissionMutation)
    if (config.entityId.isNotBlank() && config.datasetId.isNotBlank()) {
      val updatedProps =
        saveToProps +
          mapOf(
            "status" to nextStatus,
            "marker-symbol" to nextSymbol,
            "marker-color" to nextColor,
          )
      add(
        DataMutation(
          mutation_id = "mut-ent-$submissionId",
          client_id = clientId,
          client_seq = baseSeq + 1L,
          client_timestamp = nowInstant,
          entity_mutation =
            EntityMutation(
              dataset_id = config.datasetId,
              entity_id = config.entityId,
              base_revision = 0L,
              upsert =
                EntityRecord(
                  properties =
                    updatedProps.mapValues { (_, value) -> TypedValue(string_value = value) }
                ),
            ),
        )
      )
    }
  }

  return MutateDataRequest(survey_id = config.surveyId, mutations = mutations) to nextSymbol
}

private fun formatTypedSaveToValue(v: TypedValue): String =
  when {
    v.string_value != null -> v.string_value.orEmpty()
    v.double_value != null -> v.double_value.toString()
    v.int64_value != null -> v.int64_value.toString()
    v.int32_value != null -> v.int32_value.toString()
    v.bool_value != null -> v.bool_value.toString()
    v.date_value != null -> {
      val d = v.date_value!!
      if (d.year > 0) {
        "${d.year.toString().padStart(4, '0')}-" +
          "${d.month.toString().padStart(2, '0')}-" +
          d.day.toString().padStart(2, '0')
      } else {
        ""
      }
    }
    v.time_value != null -> formatIsoTime(v.time_value!!)
    v.timestamp_value != null -> formatIsoInstant(v.timestamp_value!!)
    v.geopoint_value != null -> "${v.geopoint_value!!.latitude} ${v.geopoint_value!!.longitude}"
    v.geoshape_value != null ->
      v.geoshape_value!!.points.joinToString("; ") { "${it.latitude} ${it.longitude}" }
    v.geotrace_value != null ->
      v.geotrace_value!!.points.joinToString("; ") { "${it.latitude} ${it.longitude}" }
    else -> ""
  }
