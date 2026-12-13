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

import com.google.type.Date
import com.squareup.wire.Instant
import org.openforis.collectone.core.forms.xpath.model.XPathTemporal
import org.openforis.collectone.core.forms.xpath.model.XPathValue
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.RecordMetadata
import org.openforis.collectone.proto.forms.TypedValue

/** Reads and writes the record metadata fields that forms address as paths. */
internal object RecordMetadataFields {
  internal fun readMetadataFieldValue(metadata: RecordMetadata?, fieldName: String): FieldValue? {
    if (metadata == null) return null
    return when (fieldName) {
      "instanceID",
      "instance_id" ->
        metadata.instance_id
          .takeIf { it.isNotEmpty() }
          ?.let { FieldValue(scalar_value = TypedValue(string_value = it)) }
      "timeStart",
      "start_time" ->
        metadata.start_time?.let { FieldValue(scalar_value = TypedValue(timestamp_value = it)) }
      "timeEnd",
      "end_time" ->
        metadata.end_time?.let { FieldValue(scalar_value = TypedValue(timestamp_value = it)) }
      "today" -> metadata.today?.let { FieldValue(scalar_value = TypedValue(date_value = it)) }
      "deviceID",
      "device_id" ->
        metadata.device_id
          .takeIf { it.isNotEmpty() }
          ?.let { FieldValue(scalar_value = TypedValue(string_value = it)) }
      "subscriberID",
      "subscriber_id" ->
        metadata.subscriber_id
          .takeIf { it.isNotEmpty() }
          ?.let { FieldValue(scalar_value = TypedValue(string_value = it)) }
      "simSerial",
      "sim_serial" ->
        metadata.sim_serial
          .takeIf { it.isNotEmpty() }
          ?.let { FieldValue(scalar_value = TypedValue(string_value = it)) }
      "phoneNumber",
      "phone_number" ->
        metadata.phone_number
          .takeIf { it.isNotEmpty() }
          ?.let { FieldValue(scalar_value = TypedValue(string_value = it)) }
      "audit" ->
        metadata.audit_file_uri
          .takeIf { it.isNotEmpty() }
          ?.let { FieldValue(scalar_value = TypedValue(string_value = it)) }
      else -> null
    }
  }

  internal fun updateMetadataField(
    meta: RecordMetadata,
    fieldName: String,
    fv: FieldValue?,
  ): RecordMetadata? {
    val strVal = fv?.scalar_value?.let { XPathValue.fromTypedValue(it).toXPathString() } ?: ""
    val tsVal: Instant? =
      fv?.scalar_value?.timestamp_value
        ?: fv?.scalar_value?.date_value?.let {
          XPathTemporal.epochDaysToInstant(XPathTemporal.dateToEpochDays(it))
        }
        ?: XPathTemporal.tryParseToEpochDays(strVal)?.let { XPathTemporal.epochDaysToInstant(it) }
    val dateVal: Date? =
      fv?.scalar_value?.date_value
        ?: fv?.scalar_value?.timestamp_value?.let {
          XPathTemporal.epochDaysToDate(XPathTemporal.timestampToEpochDays(it).toLong())
        }
        ?: XPathTemporal.tryParseDate(strVal)

    return when (fieldName) {
      "instanceID",
      "instance_id" -> meta.copy(instance_id = strVal)
      "timeStart",
      "start_time" -> meta.copy(start_time = tsVal)
      "timeEnd",
      "end_time" -> meta.copy(end_time = tsVal)
      "today" -> meta.copy(today = dateVal)
      "deviceID",
      "device_id" -> meta.copy(device_id = strVal)
      "subscriberID",
      "subscriber_id" -> meta.copy(subscriber_id = strVal)
      "simSerial",
      "sim_serial" -> meta.copy(sim_serial = strVal)
      "phoneNumber",
      "phone_number" -> meta.copy(phone_number = strVal)
      "audit" -> meta.copy(audit_file_uri = strVal)
      else -> null
    }
  }
}
