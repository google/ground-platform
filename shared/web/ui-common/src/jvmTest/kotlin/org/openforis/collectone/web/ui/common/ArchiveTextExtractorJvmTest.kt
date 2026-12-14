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
package org.openforis.collectone.web.ui.common

import java.io.ByteArrayOutputStream
import java.util.zip.Inflater
import java.util.zip.ZipEntry as JvmZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

class ArchiveTextExtractorJvmTest {

  private val jvmInflateRaw: RawDeflateDecompressor = { compressed ->
    val inflater = Inflater(/* nowrap= */ true)
    try {
      inflater.setInput(compressed)
      val out = ByteArrayOutputStream()
      val buffer = ByteArray(1024)
      while (!inflater.finished()) {
        val count = inflater.inflate(buffer)
        if (count == 0) {
          if (inflater.needsInput() || inflater.needsDictionary()) break
        } else {
          out.write(buffer, 0, count)
        }
      }
      out.toByteArray()
    } finally {
      inflater.end()
    }
  }

  @Test
  fun deflatedKmzArchive_extractsKml() = runBlocking {
    val kml = "<kml><Document><name>Mau Forest</name></Document></kml>"
    val kmzBytes = zipDeflated("doc.kml" to kml.encodeToByteArray())

    val extracted =
      ArchiveTextExtractor.extractText(
        bytes = kmzBytes,
        inflateRaw = jvmInflateRaw,
      )

    assertEquals(kml, extracted)
  }

  private fun zipDeflated(vararg entries: Pair<String, ByteArray>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zos ->
      for ((name, bytes) in entries) {
        zos.putNextEntry(JvmZipEntry(name))
        zos.write(bytes)
        zos.closeEntry()
      }
    }
    return out.toByteArray()
  }
}
