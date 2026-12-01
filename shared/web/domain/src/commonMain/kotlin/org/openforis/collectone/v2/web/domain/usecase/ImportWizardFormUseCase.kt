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
package org.openforis.collectone.v2.web.domain.usecase

import org.openforis.collectone.v2.app.domain.importer.FormImport
import org.openforis.collectone.v2.app.domain.importer.ImportedForm
import org.openforis.collectone.v2.app.domain.importer.idm.CollectEarthIdmParser
import org.openforis.collectone.v2.app.domain.importer.idm.CollectEarthProjectImport
import org.openforis.collectone.v2.app.domain.model.FormAvailability

/**
 * Reads the file a survey is started from in the Survey Creation Wizard: a Collect Earth project
 * (one file can hold several), or else an XForms definition. Pure: it reads and writes no store.
 */
class ImportWizardFormUseCase {
  /** What a file turned out to hold. */
  sealed interface Result {
    /** One or more Collect Earth projects, each with its Form. */
    data class CollectEarthProjects(val projects: List<CollectEarthProjectImport>) : Result

    /** An XForms definition with at least one question. */
    data class Form(val imported: ImportedForm) : Result

    /** Neither, or a Form without questions. */
    data object Unreadable : Result
  }

  /**
   * Reads [xmlText], the content of file [fileName]. Forms are made available as [availability]; a
   * Form without a title is titled after the file.
   */
  operator fun invoke(fileName: String, xmlText: String, availability: FormAvailability): Result {
    val projects =
      CollectEarthIdmParser.parseProjects(
        xml = xmlText,
        fallbackFileName = fileName,
        availability = availability,
      )
    if (projects.isNotEmpty()) return Result.CollectEarthProjects(projects)
    val fallbackTitle = fileName.substringBeforeLast('.').ifBlank { "Imported form" }
    val imported =
      FormImport.fromXml(xml = xmlText, fallbackTitle = fallbackTitle, availability = availability)
    return if (imported == null || imported.form.questions.isEmpty()) Result.Unreadable
    else Result.Form(imported)
  }
}
