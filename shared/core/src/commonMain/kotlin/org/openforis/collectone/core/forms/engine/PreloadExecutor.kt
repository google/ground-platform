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
import com.google.type.TimeOfDay
import com.squareup.wire.Instant
import com.squareup.wire.ofEpochSecond
import kotlin.math.floor
import org.openforis.collectone.core.forms.xpath.model.XPathTemporal
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldValue
import org.openforis.collectone.proto.forms.PreloadType
import org.openforis.collectone.proto.forms.RecordMetadata
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.TypedValue

/**
 * Fills `jr:preload` values and the OpenRosa `<orx:meta>` fields (`instanceID`, start/end times,
 * device properties) from the [FormEnvironment] clock, UUID generator and device properties.
 */
internal class PreloadExecutor(private val pass: EvaluationPass) {

  private val environment = pass.environment

  /**
   * Applies the preloads due when a record is opened ([isFirstLoad] for a new one) or finalized
   * ([isFinalize]) and returns the updated record node and metadata.
   */
  fun execute(
    rawNode: RecordNode,
    metadata: RecordMetadata,
    isFirstLoad: Boolean,
    isFinalize: Boolean,
  ): Pair<RecordNode, RecordMetadata> {
    val compiled = pass.compiled
    val clock = captureClockSnapshot()
    var currentRaw = rawNode
    var currentMeta = applyMetadataPreloads(metadata, clock, isFirstLoad, isFinalize)

    for (compiledBinding in compiled.bindingsByRelativePath.values) {
      val binding = compiledBinding.binding
      if (binding.preload == PreloadType.PRELOAD_UNSPECIFIED) continue
      val canonicalPath = "/${compiled.rootName}/${compiledBinding.relativePath}"
      val existingVal =
        RecordMutator.getFieldValue(currentRaw, currentMeta, compiled.rootAliases, canonicalPath)
      val preloadValue =
        resolveBindingPreloadValue(
          binding = binding,
          metadata = currentMeta,
          clock = clock,
          isFirstLoad = isFirstLoad,
          isFinalize = isFinalize,
          isExistingEmpty = RecordMutator.isFieldValueEmpty(existingVal),
        )
      if (preloadValue != null) {
        val (nextRaw, nextMeta) =
          RecordMutator.setFieldValue(
            rootNode = currentRaw,
            metadata = currentMeta,
            rootAliases = compiled.rootAliases,
            canonicalPath = canonicalPath,
            newValue = FieldValue(scalar_value = preloadValue),
          )
        currentRaw = nextRaw
        if (nextMeta != null) currentMeta = nextMeta
      }
    }

    return currentRaw to currentMeta
  }

  private fun captureClockSnapshot(): ClockSnapshot {
    val epochMillis = environment.clockEpochMillis()
    val epochSeconds = floor(epochMillis / 1000.0).toLong()
    val nanos = ((epochMillis % 1000L + 1000L) % 1000L) * 1_000_000L
    val currentInstant = ofEpochSecond(epochSeconds, nanos)
    // Dates and times of day are the local calendar's; timestamps stay UTC instants.
    val localSeconds =
      floor((epochMillis + environment.utcOffsetMillis(epochMillis)) / 1000.0).toLong()
    val epochDays = floor(localSeconds / 86400.0).toLong()
    val currentDate = XPathTemporal.epochDaysToDate(epochDays)
    val remSec = ((localSeconds % 86400L) + 86400L) % 86400L
    val currentTime =
      TimeOfDay(
        hours = (remSec / 3600L).toInt(),
        minutes = ((remSec % 3600L) / 60L).toInt(),
        seconds = (remSec % 60L).toInt(),
        nanos = nanos.toInt(),
      )
    return ClockSnapshot(currentInstant, currentDate, currentTime)
  }

  private fun applyMetadataPreloads(
    metadata: RecordMetadata,
    clock: ClockSnapshot,
    isFirstLoad: Boolean,
    isFinalize: Boolean,
  ): RecordMetadata {
    var current = metadata
    if (isFirstLoad) {
      if (current.instance_id.isEmpty()) {
        current = current.copy(instance_id = generateFormattedUuid())
      }
      if (current.start_time == null) {
        current = current.copy(start_time = clock.instant)
      }
      if (current.today == null) {
        current = current.copy(today = clock.date)
      }
    }
    if (isFinalize) {
      current = current.copy(end_time = clock.instant)
    }
    return applyDeviceProperties(current)
  }

  private fun applyDeviceProperties(metadata: RecordMetadata): RecordMetadata =
    metadata.copy(
      device_id = fillDeviceProperty(metadata.device_id, "deviceid"),
      subscriber_id = fillDeviceProperty(metadata.subscriber_id, "subscriberid"),
      sim_serial = fillDeviceProperty(metadata.sim_serial, "simserial"),
      phone_number = fillDeviceProperty(metadata.phone_number, "phonenumber"),
    )

  private fun fillDeviceProperty(current: String, propertyName: String): String {
    val value = environment.getDeviceProperty(propertyName)
    return if (current.isEmpty() && value != null) value else current
  }

  private fun resolveBindingPreloadValue(
    binding: FieldBinding,
    metadata: RecordMetadata,
    clock: ClockSnapshot,
    isFirstLoad: Boolean,
    isFinalize: Boolean,
    isExistingEmpty: Boolean,
  ): TypedValue? {
    val param = binding.preload_param.trim().lowercase()
    if (binding.preload == PreloadType.PRELOAD_TIMESTAMP) {
      return resolveTimestampPreload(param, clock.instant, isFirstLoad, isFinalize, isExistingEmpty)
    }
    if (!isFirstLoad || !isExistingEmpty) return null
    return when (binding.preload) {
      PreloadType.PRELOAD_UID ->
        TypedValue(string_value = metadata.instance_id.ifEmpty { generateFormattedUuid() })
      PreloadType.PRELOAD_DATE -> TypedValue(date_value = clock.date)
      PreloadType.PRELOAD_TIME -> TypedValue(time_value = clock.time)
      PreloadType.PRELOAD_PROPERTY ->
        environment.getDeviceProperty(param)?.let { TypedValue(string_value = it) }
      PreloadType.PRELOAD_CONTEXT ->
        environment.contextParams[binding.preload_param]?.let { TypedValue(string_value = it) }
      PreloadType.PRELOAD_TIMESTAMP,
      PreloadType.PRELOAD_UNSPECIFIED -> null
    }
  }

  private fun resolveTimestampPreload(
    param: String,
    currentInstant: Instant,
    isFirstLoad: Boolean,
    isFinalize: Boolean,
    isExistingEmpty: Boolean,
  ): TypedValue? =
    when (param) {
      "start",
      "" ->
        if (isFirstLoad && isExistingEmpty) TypedValue(timestamp_value = currentInstant) else null
      "end" -> if (isFinalize || isFirstLoad) TypedValue(timestamp_value = currentInstant) else null
      else -> null
    }

  private fun generateFormattedUuid(): String {
    val rawUuid = environment.uuidGenerator()
    return if (rawUuid.startsWith(UUID_PREFIX)) rawUuid else "$UUID_PREFIX$rawUuid"
  }

  private data class ClockSnapshot(val instant: Instant, val date: Date, val time: TimeOfDay)

  private companion object {
    const val UUID_PREFIX = "uuid:"
  }
}
