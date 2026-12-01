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
package org.openforis.collectone.v2.app.domain.importer.idm

import org.openforis.collectone.v2.app.domain.importer.ImportedForm
import org.openforis.collectone.v2.app.domain.model.FormAvailability
import org.openforis.collectone.v2.app.domain.model.editor.EditorForm
import org.openforis.collectone.v2.app.domain.model.editor.EntityDataset
import org.openforis.collectone.v2.app.domain.model.editor.FormIds
import org.openforis.collectone.v2.app.domain.model.editor.SurveyArea
import org.openforis.collectone.v2.app.domain.model.editor.slugify

/**
 * A Collect Earth project imported from a `.cep` archive or `.idm.xml` schema, including its
 * [importedForm], survey metadata ([projectTitle], [description], [languages]), and optional
 * [plotDataset] and [surveyArea] extracted from the `.cep` archive's sample plot CSV grid.
 */
data class CollectEarthProjectImport(
  val fileName: String,
  val projectTitle: String,
  val description: String = "",
  val languages: List<String> = listOf("en"),
  val importedForm: ImportedForm,
  val plotDataset: EntityDataset? = null,
  val surveyArea: SurveyArea? = null,
)

/**
 * Parses Open Foris Collect / Collect Earth (`.cep` / `.idm.xml` / `idml.xml`) survey schema
 * definitions (`<survey>` or `<idm>` root elements with `<codeLists>` and `<schema>`) and bundled
 * `.cep` archives into [CollectEarthProjectImport] and [ImportedForm] models.
 */
object CollectEarthIdmParser {
  const val PROJECT_SEPARATOR = "<!--COLLECT_EARTH_PROJECT_SEPARATOR-->"

  private val fileNameCommentRegex = Regex("""<!--COLLECT_EARTH_FILE_NAME:(.*?)-->""")

  private val propertiesCommentRegex = Regex("""<!--COLLECT_EARTH_PROPERTIES\n([\s\S]*?)\n-->""")

  private val plotCsvCommentRegex = Regex("""<!--COLLECT_EARTH_PLOT_CSV\n([\s\S]*?)\n-->""")

  private val projectRegex = Regex("""<project[^>]*>([^<]+)</project>""")

  private val topDescriptionRegex = Regex("""<description[^>]*>([\s\S]*?)</description>""")

  private val languageRegex = Regex("""<language[^>]*>([a-zA-Z]{2,3})</language>""")

  private val schemaRegex = Regex("""<schema[^>]*>([\s\S]*?)</schema>""")

  /**
   * Parses [xml] as a Collect Earth / Open Foris IDM definition (or the first project in a `.cep` /
   * `.zip` bundle), returning `null` when [xml] is not an IDM schema or contains no recognizable
   * questions.
   */
  fun fromXml(
    xml: String,
    formId: String = "",
    fallbackTitle: String = "",
    availability: FormAvailability = FormAvailability.BOTH,
  ): ImportedForm? =
    parseProjects(
        xml = xml,
        fallbackFileName = fallbackTitle,
        formId = formId,
        availability = availability,
      )
      .firstOrNull()
      ?.importedForm

  /**
   * Parses all Collect Earth projects present in [xml] (either a single `.idm.xml` / `.cep` project
   * or a multi-`.cep` archive separated by [PROJECT_SEPARATOR]).
   */
  fun parseProjects(
    xml: String,
    fallbackFileName: String = "",
    formId: String = "",
    availability: FormAvailability = FormAvailability.BOTH,
  ): List<CollectEarthProjectImport> {
    val segments =
      if (xml.contains(PROJECT_SEPARATOR)) {
        xml.split(PROJECT_SEPARATOR)
      } else {
        listOf(xml)
      }
    return segments.mapNotNull { segment ->
      parseSingleProject(
        segment = segment,
        fallbackFileName = fallbackFileName,
        formId = formId,
        availability = availability,
      )
    }
  }

  private fun parseSingleProject(
    segment: String,
    fallbackFileName: String,
    formId: String,
    availability: FormAvailability,
  ): CollectEarthProjectImport? {
    val trimmed = segment.trim()
    if (!trimmed.contains("<survey") && !trimmed.contains("<idm")) return null

    val embeddedFileName = fileNameCommentRegex.find(trimmed)?.groupValues?.get(1)?.trim().orEmpty()
    val effectiveFileName = embeddedFileName.ifBlank { fallbackFileName }
    val fallbackTitle =
      effectiveFileName
        .removeSuffix(".zip")
        .removeSuffix(".cep")
        .removeSuffix(".idm.xml")
        .removeSuffix(".xml")
        .ifBlank { "Imported form" }

    val propertiesText = propertiesCommentRegex.find(trimmed)?.groupValues?.get(1).orEmpty()
    val plotCsvText = plotCsvCommentRegex.find(trimmed)?.groupValues?.get(1).orEmpty()

    val projectTitle =
      projectRegex.find(trimmed)?.groupValues?.get(1)?.trim().orEmpty().ifBlank { fallbackTitle }

    val headerBoundary =
      listOf("<codeLists", "<spatialReferenceSystems", "<referenceDataSchema", "<schema")
        .mapNotNull { marker -> trimmed.indexOf(marker).takeIf { it >= 0 } }
        .minOrNull() ?: trimmed.length
    val surveyHeader = trimmed.substring(0, headerBoundary)
    val surveyDescription =
      topDescriptionRegex.find(surveyHeader)?.groupValues?.get(1)?.trim().orEmpty()
    val languages =
      languageRegex
        .findAll(surveyHeader)
        .map { it.groupValues[1].trim().lowercase() }
        .filter { it.isNotBlank() }
        .distinct()
        .toList()
        .ifEmpty { listOf("en") }

    val codeLists = IdmCodeLists.parseCodeLists(trimmed)
    val schemaBody = schemaRegex.find(trimmed)?.groupValues?.get(1) ?: trimmed
    val questions = IdmQuestions.parseQuestions(schemaBody, codeLists)
    if (questions.isEmpty()) return null

    val resolvedFormId = formId.ifBlank { slugify(projectTitle) }.ifBlank { FormIds.newFormId() }
    val resolvedTitle = projectTitle.ifBlank { resolvedFormId }

    val (plotDataset, surveyArea) =
      IdmPlotGridCsv.parsePlotGridCsv(
        csvText = plotCsvText,
        propertiesText = propertiesText,
        projectTitle = resolvedTitle,
      )

    val notes = buildList {
      add("Imported from Collect Earth (.cep / Open Foris IDM) schema.")
      if (plotDataset != null) {
        add("Loaded ${plotDataset.rows.size} predefined sample plots from Collect Earth grid.")
      }
    }

    val importedForm =
      ImportedForm(
        form =
          EditorForm(
            formId = resolvedFormId,
            title = resolvedTitle,
            questions = questions,
            availability = availability,
          ),
        notes = notes,
      )

    return CollectEarthProjectImport(
      fileName = effectiveFileName.ifBlank { "$resolvedFormId.cep" },
      projectTitle = resolvedTitle,
      description = surveyDescription,
      languages = languages,
      importedForm = importedForm,
      plotDataset = plotDataset,
      surveyArea = surveyArea,
    )
  }
}
