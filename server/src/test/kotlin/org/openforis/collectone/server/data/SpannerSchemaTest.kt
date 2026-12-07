/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.server.data

import com.google.protobuf.DescriptorProtos.DescriptorProto
import com.google.protobuf.DescriptorProtos.FileDescriptorSet
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpannerSchemaTest {
  @Test
  fun protoBundle_includesAllTransitivelyReferencedTypesAndQuotesKeywords() {
    val bundled = SpannerSchema.protoBundleTypes.toSet()
    assertTrue("openforis.collectone.v1.data.AuditRecord.AuditAction" in bundled)
    assertTrue("openforis.collectone.v1.forms.GeoPoint" in bundled)
    assertTrue("openforis.collectone.v1.earthengine.Expression" in bundled)
    assertTrue("google.type.Date" in bundled)
    assertTrue("google.protobuf.Timestamp" in bundled)
    assertTrue("google.protobuf.Any" in bundled)

    val mapEntries = mutableSetOf<String>()
    val fieldRefs = mutableMapOf<String, List<String>>()
    fun index(prefix: String, msg: DescriptorProto) {
      val full = if (prefix.isEmpty()) msg.name else "$prefix.${msg.name}"
      if (msg.options.mapEntry) mapEntries += full
      fieldRefs[full] =
        msg.fieldList.mapNotNull { it.typeName.takeIf(String::isNotEmpty)?.trimStart('.') }
      msg.nestedTypeList.forEach { index(full, it) }
    }
    FileDescriptorSet.parseFrom(SpannerSchema.descriptors).fileList.forEach { file ->
      file.messageTypeList.forEach { index(file.`package`, it) }
    }

    assertTrue(bundled.none { it in mapEntries }, "Synthetic map_entry types must be excluded")
    for (type in bundled) {
      for (ref in fieldRefs[type].orEmpty()) {
        if (ref !in mapEntries) {
          assertTrue(ref in bundled, "Bundled type $type references unbundled type $ref")
        }
      }
    }

    val createStmt = SpannerSchema.statements.first { it.startsWith("CREATE PROTO BUNDLE") }
    assertTrue("`google.protobuf.Any`" in createStmt)
    assertTrue("`google.protobuf.Struct`" in createStmt)
    assertFalse(createStmt.contains("google.protobuf.Any,"), "SQL keywords must be backtick-quoted")
  }
}
