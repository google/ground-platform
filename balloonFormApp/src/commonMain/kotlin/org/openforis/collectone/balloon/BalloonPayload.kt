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

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.TypedValue

internal val balloonJson = Json { ignoreUnknownKeys = true }

internal val ENTITY_REF_PATHS =
  setOf(
    "/data/target_entity",
    "target_entity",
    "/data/sample_plot_entity",
    "sample_plot_entity",
    "/data/past_individual_id",
    "past_individual_id",
    "/data/primary_respondent_id",
    "primary_respondent_id",
  )

/** Parses an HTTP JSON response from `GET /balloon/state/:surveyId/:entityId`. */
fun parseBalloonEntityStateResponse(
  httpStatus: Int,
  responseBody: String,
  networkError: String = "",
): BalloonEntityLiveState? {
  if (networkError.isNotBlank() || httpStatus != 200 || responseBody.isBlank()) return null
  val obj =
    runCatching { balloonJson.parseToJsonElement(responseBody) as? JsonObject }.getOrNull()
      ?: return null
  fun field(name: String): String =
    obj[name]?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }.orEmpty()
  return BalloonEntityLiveState(
    status = field("status"),
    markerSymbol = field("markerSymbol"),
    markerColor = field("markerColor"),
    entityLabel = field("entityLabel"),
    draftFormId = field("draftFormId"),
    draftRecordBase64 = field("draftRecordBase64"),
  )
}

/**
 * Resolves a [BalloonConfig] from key-value [params] (merged from query string, URL hash, and any
 * `postMessage` initialization payload). Falls back to [defaultDemoBalloonForm] when opened
 * standalone without an embedded form payload.
 */
fun decodeBalloonConfig(
  params: Map<String, String>,
  defaultServiceUrl: String = "",
): BalloonConfig {
  val (decodedForms, hadEncodedForms) = decodeBalloonForms(params)
  val surveyId = params["surveyId"].orEmpty()
  val entityId = params["entityId"].orEmpty()
  val latitude = params["lat"] ?: params["latitude"].orEmpty()
  val longitude = params["lng"] ?: params["longitude"].orEmpty()

  val rawForms =
    when {
      decodedForms.isNotEmpty() -> decodedForms
      hadEncodedForms || surveyId.isNotBlank() -> emptyList()
      else -> listOf(defaultDemoBalloonForm())
    }
  val preparedForms = rawForms.map { entry ->
    entry.copy(
      formDef =
        prepareFormDefForEntity(
          formDef = entry.formDef,
          entityId = entityId,
          latitude = latitude,
          longitude = longitude,
        )
    )
  }

  val resolvedServiceUrl =
    (params["serviceUrl"]?.takeIf { it.isNotBlank() } ?: defaultServiceUrl).trimEnd('/')

  return BalloonConfig(
    surveyId = surveyId,
    surveyTitle = params["surveyTitle"].orEmpty(),
    datasetId = params["datasetId"].orEmpty(),
    datasetName = params["datasetName"].orEmpty(),
    entityId = entityId,
    entityName = params["entityLabel"] ?: params["entityName"].orEmpty(),
    geoId = params["geoId"].orEmpty(),
    latitude = latitude,
    longitude = longitude,
    status = params["status"].orEmpty(),
    markerSymbol = params["markerSymbol"].orEmpty(),
    forms = preparedForms,
    serviceUrl = resolvedServiceUrl,
    authToken = params["token"]?.takeIf { it.isNotBlank() },
    devRole = params["devRole"]?.takeIf { it.isNotBlank() },
    collectorName = params["collectorName"].orEmpty(),
    collectorEmail = params["collectorEmail"].orEmpty(),
  )
}

private fun decodeBalloonForms(params: Map<String, String>): Pair<List<BalloonFormEntry>, Boolean> {
  val encodedList = params["forms"]?.takeIf { it.isNotBlank() }?.let(::decodeEncodedFormsList)
  if (encodedList != null) {
    return encodedList to true
  }
  val rawForm =
    params["form"]?.takeIf { it.isNotBlank() } ?: return emptyList<BalloonFormEntry>() to false
  val single = decodeSingleEncodedForm(rawForm, params)
  return listOfNotNull(single) to true
}

private fun decodeEncodedFormsList(rawForms: String): List<BalloonFormEntry>? {
  val jsonText =
    if (rawForms.trimStart().startsWith("[")) {
      rawForms
    } else {
      runCatching { decodeFlexibleBase64(rawForms).decodeToString() }.getOrNull().orEmpty()
    }
  val entries =
    runCatching { balloonJson.decodeFromString<List<EncodedBalloonForm>>(jsonText) }.getOrNull()
      ?: return null
  return entries
    .filter { it.openInGoogleEarth }
    .mapNotNull { entry ->
      decodeFormDef(entry.protoBase64)?.let { proto ->
        toBalloonFormEntry(proto, entry.id, entry.title, entry.version)
      }
    }
}

private fun decodeSingleEncodedForm(
  rawForm: String,
  params: Map<String, String>,
): BalloonFormEntry? {
  if (params["openInGoogleEarth"]?.trim()?.lowercase() == "false") return null
  val proto = decodeFormDef(rawForm) ?: return null
  return toBalloonFormEntry(
    proto = proto,
    id = params["formId"].orEmpty(),
    title = params["formTitle"].orEmpty(),
    version = params["formVersion"].orEmpty(),
  )
}

private fun decodeFormDef(protoBase64: String): FormDef? = runCatching {
  FormDef.ADAPTER.decode(decodeFlexibleBase64(protoBase64))
}
  .getOrNull()

private fun toBalloonFormEntry(
  proto: FormDef,
  id: String,
  title: String,
  version: String,
): BalloonFormEntry =
  BalloonFormEntry(
    id = id.ifBlank { proto.form_id.ifBlank { "form" } },
    title = title.ifBlank { proto.title.ifBlank { "Data Collection Form" } },
    version = version.ifBlank { proto.version.ifBlank { "1" } },
    formDef = proto,
  )

/**
 * Pre-populates the entity-reference defaults in [formDef] with [entityId] (so required
 * `target_entity` bindings pass automatically while hidden in the balloon), and seeds blank
 * top-level `geopoint` defaults from the placemark's [latitude]/[longitude] when present.
 */
fun prepareFormDefForEntity(
  formDef: FormDef,
  entityId: String,
  latitude: String = "",
  longitude: String = "",
): FormDef {
  val model = formDef.model ?: return formDef
  val primary = model.primary_instance ?: return formDef
  val schema = primary.record_schema ?: return formDef
  val defaults = primary.default_values ?: RecordNode()
  val updatedFields = defaults.fields.toMutableMap()

  applyEntityRefDefaults(schema.fields, updatedFields, entityId)
  parseFiniteGeoPoint(latitude, longitude)?.let { point ->
    applyGeopointDefaults(schema.fields, updatedFields, point)
  }

  if (updatedFields == defaults.fields) return formDef
  return formDef.copy(
    model =
      model.copy(
        primary_instance = primary.copy(default_values = defaults.copy(fields = updatedFields))
      )
  )
}

private fun applyEntityRefDefaults(
  fields: List<FieldDefinition>,
  updatedFields: MutableMap<String, FieldValue>,
  entityId: String,
) {
  if (entityId.isBlank()) return
  fields
    .filter { "/data/${it.name}" in ENTITY_REF_PATHS || it.name in ENTITY_REF_PATHS }
    .forEach { field ->
      updatedFields[field.name] = FieldValue(scalar_value = TypedValue(string_value = entityId))
    }
}

private fun applyGeopointDefaults(
  fields: List<FieldDefinition>,
  updatedFields: MutableMap<String, FieldValue>,
  point: GeoPoint,
) {
  fields
    .filter { it.type == DataType.DATA_TYPE_GEOPOINT && it.name !in updatedFields }
    .forEach { field ->
      updatedFields[field.name] = FieldValue(scalar_value = TypedValue(geopoint_value = point))
    }
}

private fun parseFiniteGeoPoint(latitude: String, longitude: String): GeoPoint? {
  val lat = latitude.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
  val lng = longitude.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
  return GeoPoint(latitude = lat, longitude = lng)
}
