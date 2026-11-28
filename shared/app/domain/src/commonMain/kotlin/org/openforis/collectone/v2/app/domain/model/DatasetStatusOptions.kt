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
package org.openforis.collectone.v2.app.domain.model

import org.openforis.collectone.v2.app.domain.model.editor.StatusRulesImport

/**
 * Configured workflow status options declared on [forms] targeting [datasetId] in [config], or an
 * empty list when no form targeting [datasetId] defines status marker rules.
 */
fun configuredDatasetStatusOptions(
  datasetId: String,
  forms: List<FormPreviewItem>,
  config: SurveyConfig?,
): List<EntityStatusFilterOption> {
  if (datasetId.isBlank() || config == null) return emptyList()
  return forms
    .asSequence()
    .filter { it.targetDatasetId == datasetId }
    .mapNotNull { config.formsById[it.id] }
    .flatMap { StatusRulesImport.statusOptionsOf(it).asSequence() }
    .distinctBy { it.status.lowercase() }
    .toList()
}
