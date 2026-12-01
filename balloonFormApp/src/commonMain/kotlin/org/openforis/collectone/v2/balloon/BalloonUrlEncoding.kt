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

import kotlin.io.encoding.Base64
import kotlinx.serialization.json.put
import openforis.collectone.v1.forms.RecordInstance

/** Encodes [bytes] as unpadded URL-safe Base64. */
fun encodeBase64Url(bytes: ByteArray): String =
  Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(bytes)

/** Encodes an in-progress [RecordInstance] as URL-safe Base64 for draft persistence. */
fun encodeDraftRecordBase64(record: RecordInstance): String =
  encodeBase64Url(RecordInstance.ADAPTER.encode(record))

/** Decodes an in-progress [RecordInstance] from URL-safe Base64 draft storage. */
fun decodeDraftRecordBase64(encoded: String): RecordInstance? {
  val trimmed = encoded.trim()
  if (trimmed.isEmpty()) return null
  return runCatching {
    val bytes = decodeFlexibleBase64(trimmed)
    if (bytes.isEmpty()) null else RecordInstance.ADAPTER.decode(bytes)
  }
    .getOrNull()
}

/** Decodes either standard or URL-safe Base64 (padded or unpadded). */
fun decodeFlexibleBase64(encoded: String): ByteArray {
  val normalized = encoded.trim().replace('+', '-').replace('/', '_').trimEnd('=')
  if (normalized.isEmpty()) return ByteArray(0)
  return Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(normalized)
}

/** Parses URL query/fragment text (`a=1&b=2` or `#a=1&b=2`) without URL-decoding assumptions. */
fun parseUrlParams(raw: String): Map<String, String> {
  val clean = raw.trim().trimStart('#', '?')
  if (clean.isEmpty()) return emptyMap()
  return buildMap {
    for (pair in clean.split('&')) {
      if (pair.isEmpty()) continue
      val eq = pair.indexOf('=')
      val rawKey = if (eq >= 0) pair.substring(0, eq) else pair
      val rawVal = if (eq >= 0) pair.substring(eq + 1) else ""
      val key = percentDecodeUrlComponent(rawKey)
      if (key.isNotEmpty()) {
        put(key, percentDecodeUrlComponent(rawVal))
      }
    }
  }
}

internal fun percentDecodeUrlComponent(value: String): String {
  val withSpaces = value.replace('+', ' ')
  if ('%' !in withSpaces) return withSpaces
  val bytes = ArrayList<Byte>(withSpaces.length)
  var i = 0
  while (i < withSpaces.length) {
    val hex =
      if (withSpaces[i] == '%' && i + 2 < withSpaces.length) {
        withSpaces.substring(i + 1, i + 3).toIntOrNull(16)
      } else {
        null
      }
    if (hex != null) {
      bytes += hex.toByte()
      i += 3
    } else {
      bytes += withSpaces[i].toString().encodeToByteArray().toList()
      i++
    }
  }
  return bytes.toByteArray().decodeToString()
}
