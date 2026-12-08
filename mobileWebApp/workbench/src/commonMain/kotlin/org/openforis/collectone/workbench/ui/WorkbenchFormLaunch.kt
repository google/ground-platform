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
package org.openforis.collectone.workbench.ui

import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.ui.datacollection.DataCollectionUiState
import org.openforis.collectone.app.ui.datacollection.DataCollectionViewModel

/** The form the workbench's `▶ Test / Launch Form Now` opens; see [chooseTestingFormLaunch]. */
internal sealed interface TestingFormLaunch {
  /** Opens [formId] with no target feature, as from the FAB (map picker). */
  data class FromFab(val formId: String) : TestingFormLaunch

  /** Opens [formId] on the map feature [entityId]. */
  data class ForEntity(val entityId: String, val formId: String) : TestingFormLaunch
}

/**
 * The form the workbench's shortcut opens in [ui], or `null` when the survey has no forms. In order
 * of preference: the first enabled form on the selected feature (or [defaultEntityId], or the first
 * feature); the first enabled form on any feature; a standalone form. A survey without features
 * opens its first form that needs no target, or else its first form.
 */
internal fun chooseTestingFormLaunch(
  ui: DataCollectionUiState,
  defaultEntityId: String? = null,
): TestingFormLaunch? {
  val entities = ui.survey.entities
  val forms = ui.survey.forms
  if (entities.isEmpty()) {
    val standaloneForm = forms.firstOrNull { !it.requiresEntity } ?: forms.firstOrNull()
    return standaloneForm?.let { TestingFormLaunch.FromFab(it.id) }
  }
  fun enabledLaunchOn(entity: GeospatialEntityItem?): TestingFormLaunch? = entity?.let { e ->
    ui
      .formsForEntity(e)
      .firstOrNull { ui.isFormButtonEnabled(e, it) }
      ?.let { TestingFormLaunch.ForEntity(e.id, it.id) }
  }
  val currentEntity =
    ui.selectedEntity
      ?: defaultEntityId?.let { id -> entities.firstOrNull { it.id == id } }
      ?: entities.firstOrNull()
  return enabledLaunchOn(currentEntity)
    ?: entities.firstNotNullOfOrNull { enabledLaunchOn(it) }
    ?: forms.firstOrNull()?.let { TestingFormLaunch.FromFab(it.id) }
}

/**
 * Workbench shortcut (`▶ Test / Launch Form Now`): opens the first form enabled on the selected
 * feature (or [defaultEntityId] if present, or a fallback feature), or a standalone form when the
 * survey has no features.
 */
internal fun DataCollectionViewModel.launchActiveOrDefaultFormForTesting(
  defaultEntityId: String? = null
) {
  when (val launch = chooseTestingFormLaunch(uiState.value, defaultEntityId)) {
    is TestingFormLaunch.ForEntity -> launchFormForEntity(launch.entityId, launch.formId)
    is TestingFormLaunch.FromFab -> launchFormFromFab(launch.formId)
    null -> Unit
  }
}
