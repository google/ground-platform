/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

// The presentation code every feature of the web console shares (see
// docs/technical/client/modules.md): shared composables and browser bridges (ui.common), the
// text mappers of the web domain (ui.text), and the survey outcome card (ui.surveyoutcome).
plugins {
  id("collectone.kmp.library")
  id("collectone.kmp.compose")
  id("collectone.detekt")
  id("collectone.kover")
}

@CacheableTask
abstract class GenerateIsoLanguagesTask : DefaultTask() {
  @get:InputFile
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val tsvFile: RegularFileProperty

  @get:OutputDirectory abstract val outputDir: DirectoryProperty

  @TaskAction
  fun generate() {
    val root = outputDir.get().asFile
    root.deleteRecursively()

    val rows = mutableListOf<String>()
    tsvFile.get().asFile.readLines(Charsets.UTF_8).forEachIndexed { index, rawLine ->
      val line = rawLine.trimEnd('\r')
      if (line.isBlank() || line.startsWith("#")) return@forEachIndexed
      val cols = line.split('\t')
      if (rows.isEmpty() && cols.firstOrNull() == "id") return@forEachIndexed
      require(cols.size == 3) {
        "iso_languages.tsv:${index + 1}: expected 3 columns, got ${cols.size}"
      }
      rows.add("${cols[0]}\t${cols[1]}\t${cols[2]}")
    }

    // Split into chunks well below the JVM 65,535-byte CONSTANT_Utf8 string literal limit.
    val maxChunkBytes = 32_000
    val chunks = mutableListOf<String>()
    val current = StringBuilder()
    var currentBytes = 0
    for (row in rows) {
      val rowBytes = row.toByteArray(Charsets.UTF_8).size + 1
      if (current.isNotEmpty() && currentBytes + rowBytes > maxChunkBytes) {
        chunks.add(current.toString())
        current.setLength(0)
        currentBytes = 0
      }
      if (current.isNotEmpty()) current.append('\n')
      current.append(row)
      currentBytes += rowBytes
    }
    if (current.isNotEmpty()) chunks.add(current.toString())

    fun String.escapeKt(): String =
      replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("$", "\\$")
        .replace("\t", "\\t")
        .replace("\n", "\\n")

    val outFile = root.resolve("org/openforis/collectone/web/ui/common/IsoLanguagesData.kt")
    outFile.parentFile.mkdirs()
    outFile.writeText(
      buildString {
        appendLine("// Generated from iso_languages.tsv by Gradle; do not edit.")
        appendLine("package org.openforis.collectone.web.ui.common")
        appendLine()
        chunks.forEachIndexed { i, chunk ->
          appendLine("private const val ISO_LANGUAGES_CHUNK_$i = \"${chunk.escapeKt()}\"")
        }
        appendLine()
        appendLine("internal val ISO_LANGUAGE_CHUNKS: List<String> =")
        appendLine("  listOf(")
        chunks.indices.forEach { i -> appendLine("    ISO_LANGUAGES_CHUNK_$i,") }
        appendLine("  )")
      },
      Charsets.UTF_8,
    )
  }
}

val generateIsoLanguages by
  tasks.registering(GenerateIsoLanguagesTask::class) {
    tsvFile.set(layout.projectDirectory.file("src/commonMain/data/iso_languages.tsv"))
    outputDir.set(layout.buildDirectory.dir("generated/source/isoLanguages/commonMain/kotlin"))
  }

kotlin {
  sourceSets {
    val commonMain by getting {
      kotlin.srcDir(generateIsoLanguages.flatMap { it.outputDir })
      dependencies {
        api(projects.shared.app.uiCommon)
        api(projects.shared.web.domain)
        api(projects.shared.web.resources)
        implementation(libs.compose.runtime)
        implementation(libs.compose.foundation)
        implementation(libs.compose.material3)
        implementation(libs.compose.ui)
        implementation(libs.compose.components.resources)
        implementation(libs.compose.material.icons.core)
        implementation(libs.compose.material.icons.extended)
        // Logging for the platform bridges (file downloads).
        implementation(libs.kermit)
      }
    }
    val commonTest by getting {
      dependencies {
        implementation(kotlin("test"))
        implementation(projects.shared.app.testing)
      }
    }
    val jvmTest by getting {
      dependencies {
        // Headless Compose UI tests (runComposeUiTest).
        implementation(libs.compose.ui.test)
      }
    }
  }
}
