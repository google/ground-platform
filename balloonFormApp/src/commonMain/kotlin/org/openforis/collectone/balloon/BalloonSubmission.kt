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

package org.openforis.collectone.balloon

import com.squareup.wire.ofEpochSecond
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.openforis.collectone.core.forms.model.ComponentState
import org.openforis.collectone.core.forms.model.EntityWorkflowStep
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.forms.model.FormState
import org.openforis.collectone.core.forms.model.fallbackQuestionLabel
import org.openforis.collectone.core.forms.model.formatSaveToValue
import org.openforis.collectone.core.forms.model.isAnsweredQuestion
import org.openforis.collectone.core.geo.GeometryProtos
import org.openforis.collectone.core.ids.RecordIds
import org.openforis.collectone.core.model.EntityPropertyKeys
import org.openforis.collectone.proto.common.Geometry
import org.openforis.collectone.proto.common.Position
import org.openforis.collectone.proto.data.DataMutation
import org.openforis.collectone.proto.data.EntityMutation
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.data.MutateDataRequest
import org.openforis.collectone.proto.data.SubmissionFieldEntryDef
import org.openforis.collectone.proto.data.SubmissionMutation
import org.openforis.collectone.proto.data.SubmissionRecord
import org.openforis.collectone.proto.data.SyncStatus
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.proto.forms.TypedValue
import org.openforis.collectone.ui.FormRunnerViewModel
import org.openforis.collectone.ui.FormWizardStep
import org.openforis.collectone.ui.formatFieldValueForDisplay
import org.openforis.collectone.ui.isEntityReferenceStep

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
      val isEntityRef = fs.canonicalPath in ENTITY_REF_PATHS || fs.relativePath in ENTITY_REF_PATHS
      if (fs.isAnsweredQuestion && !isEntityRef) {
        val questionName = fs.relativePath.ifBlank { fs.canonicalPath.trimStart('/') }
        val questionLabel = labelsByPath[fs.canonicalPath] ?: fs.fallbackQuestionLabel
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
 *
 * The entity update carries only property keys the server accepts ([EntityPropertyKeys.isValid]). A
 * `save_to="geometry"` binding sets the entity's geometry field instead of a property.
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
              sync_status = SyncStatus.SYNC_STATUS_SYNCED,
              field_entries = entries,
              client_updated_at = nowInstant,
            ),
        ),
    )

  val saveTo = saveToValues(result)
  // The geometry binding sets the feature's geometry and isn't a property. Any other name the
  // server would refuse stays in the submission only: one refused key would otherwise make the
  // server refuse the feature and the submission sent with it.
  val saveToProps =
    (saveTo.mapValues { (_, value) -> formatSaveToValue(value) }.filterValues { it.isNotBlank() })
      .ifEmpty { entries.associate { it.question_name to it.answer_value } }
      .filterKeys(EntityPropertyKeys::isValid)

  val fallbackStep = EntityWorkflowStep.after(config.markerSymbol)
  val nextSymbol = saveToProps["marker-symbol"] ?: fallbackStep.markerSymbol
  val nextColor = saveToProps["marker-color"] ?: fallbackStep.markerColor
  val nextStatus = saveToProps["status"] ?: fallbackStep.status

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
                    updatedProps.mapValues { (_, value) -> TypedValue(string_value = value) },
                  geometry = saveTo[EntityPropertyKeys.GEOMETRY]?.let(::savedGeometry),
                ),
            ),
        )
      )
    }
  }

  return MutateDataRequest(survey_id = config.surveyId, mutations = mutations) to nextSymbol
}

/** The values the form's `save_to` bindings write, by entity property name. */
private fun saveToValues(result: FinalizationResult.Success): Map<String, TypedValue> = buildMap {
  result.entityStates.forEach { entityState -> putAll(entityState.properties) }
}

/**
 * The geometry a form saves with `save_to="geometry"`: a point, a line through the points of a
 * trace, or a polygon around those of a shape. `null` for a value that isn't a geometry.
 */
private fun savedGeometry(value: TypedValue): Geometry? {
  val point = value.geopoint_value
  val trace = value.geotrace_value
  val shape = value.geoshape_value
  return when {
    point != null -> GeometryProtos.point(point.latitude, point.longitude)
    trace != null -> GeometryProtos.lineString(trace.points.map(::positionOf))
    shape != null -> GeometryProtos.polygon(listOf(shape.points.map(::positionOf)))
    else -> null
  }
}

private fun positionOf(point: GeoPoint): Position =
  GeometryProtos.position(point.latitude, point.longitude)
