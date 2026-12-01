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

import org.openforis.collectone.v2.app.domain.model.library.FormTemplate
import org.openforis.collectone.v2.app.domain.model.library.OrganizationLibrary
import org.openforis.collectone.v2.app.domain.model.library.PurposePack

/** This library with [template] added, or replacing the template with the same ID. */
internal fun OrganizationLibrary.withTemplate(template: FormTemplate): OrganizationLibrary =
  if (formTemplate(template.id) == null) {
    copy(formTemplates = formTemplates + template)
  } else {
    copy(formTemplates = formTemplates.map { if (it.id == template.id) template else it })
  }

/** These packs with [templateId] listed in exactly those of [packIds]. */
internal fun List<PurposePack>.withTemplateIn(
  templateId: String,
  packIds: Set<String>,
): List<PurposePack> = map { pack ->
  val hasTemplate = templateId in pack.formTemplateIds
  when {
    pack.id in packIds && !hasTemplate ->
      pack.copy(formTemplateIds = pack.formTemplateIds + templateId)
    pack.id !in packIds && hasTemplate ->
      pack.copy(formTemplateIds = pack.formTemplateIds - templateId)
    else -> pack
  }
}
