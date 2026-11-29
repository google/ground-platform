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
package org.openforis.collectone.v2.app.ui.datacollection

import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.v2.app.client.pdf.GeneratedPdf
import org.openforis.collectone.v2.app.domain.exporter.RecordReport

class RecordReportTextTest {
  @Test
  fun sizeLabelMatchesThePdfLayoutsAtEveryUnitBoundary() {
    val kb = 1024
    val mb = kb * kb
    listOf(0, 1, kb - 1, kb, kb + kb / 2, mb - 1, mb, 5 * mb + 123).forEach { size ->
      val bytes = ByteArray(size)
      assertEquals(
        GeneratedPdf("report.pdf", bytes, pageCount = 1).sizeLabel,
        RecordReport("report.pdf", bytes, pageCount = 1).sizeLabel,
        "size label of $size bytes",
      )
    }
  }

  @Test
  fun sizeLabelNamesBytesKilobytesAndMegabytes() {
    assertEquals("512 B", RecordReport("r.pdf", ByteArray(512), 1).sizeLabel)
    assertEquals("14 KB", RecordReport("r.pdf", ByteArray(14 * 1024), 1).sizeLabel)
    assertEquals("2.5 MB", RecordReport("r.pdf", ByteArray(5 * 1024 * 1024 / 2), 1).sizeLabel)
  }
}
