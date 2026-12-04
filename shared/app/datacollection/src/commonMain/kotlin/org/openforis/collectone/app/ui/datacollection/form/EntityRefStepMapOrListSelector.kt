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
package org.openforis.collectone.app.ui.datacollection.form

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.StraightLineVector
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_cancel
import org.openforis.collectone.app.resources.app_entity_ref_no_preselection
import org.openforis.collectone.core.forms.ui.resources.Res as FormsRes
import org.openforis.collectone.core.forms.ui.resources.forms_next
import org.openforis.collectone.app.resources.app_entity_ref_step_badge
import org.openforis.collectone.app.resources.app_ready
import org.openforis.collectone.app.resources.app_select_from_list
import org.openforis.collectone.app.resources.app_select_on_map
import org.openforis.collectone.app.resources.app_select_target_to_continue
import org.openforis.collectone.app.resources.app_select_target_type
import org.openforis.collectone.app.resources.app_selected
import org.openforis.collectone.app.resources.app_selected_entity
import org.openforis.collectone.app.ui.common.GeoIdText
import org.openforis.collectone.app.ui.common.geoIdLabelAffixes
import org.openforis.collectone.app.ui.datacollection.DataCollectionActions
import org.openforis.collectone.app.ui.datacollection.DataCollectionUiState
import org.openforis.collectone.app.ui.navigation.MainSurveyViewMode
import org.openforis.collectone.app.ui.text.targetTypeText
import org.openforis.collectone.app.ui.text.wayfindingBadge
import org.openforis.collectone.core.forms.ui.BadgeTone
import org.openforis.collectone.core.forms.ui.FormRunnerViewModel
import org.openforis.collectone.core.forms.ui.TonalBadge
import org.openforis.collectone.core.forms.ui.controls.Button
import org.openforis.collectone.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.core.forms.ui.controls.SegmentedButton
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.core.forms.ui.controls.TextButton

/**
 * Interactive **Map or List** selector presented at the `entityref` step (`/data/target_entity`) of
 * a data collection form when the form was launched without a pre-selected geospatial entity from
 * the map (e.g., via the bottom-centered FAB).
 *
 * The step uses the full screen under the form's banner: its header sits directly on the screen,
 * the map of Map mode fills the space down to the bottom bar, and List mode scrolls its candidates
 * in that space.
 */
@Composable
internal fun EntityRefStepMapOrListSelector(
  uiState: DataCollectionUiState,
  actions: DataCollectionActions,
  form: FormPreviewItem,
  controller: FormRunnerViewModel,
  distanceAndBearingToEntity: (entityId: String) -> StraightLineVector?,
  entityRefMap: @Composable (form: FormPreviewItem, modifier: Modifier) -> Unit,
  modifier: Modifier = Modifier,
) {
  val selectedEntity = uiState.activeDataCollectionEntity
  val allDatasetCandidates = uiState.allDatasetEntitiesForForm(form)
  val filteredCandidates = uiState.filteredEntityRefCandidates
  val currentStepNum = controller.currentStepIndex + 1
  val totalSteps = controller.steps.size.coerceAtLeast(1)

  Column(modifier = modifier.background(MaterialTheme.colorScheme.surface)) {
    // What to select, the Map or List toggle, and the current selection sit directly on the
    // screen (no container of their own) and stay in place above the map or the list.
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(start = ScreenMargin, end = ScreenMargin, top = 12.dp, bottom = 10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      EntityRefStepHeader(
        uiState = uiState,
        actions = actions,
        form = form,
        currentStepNum = currentStepNum,
        totalSteps = totalSteps,
        allDatasetCandidates = allDatasetCandidates,
      )

      // In list mode, show the selected entity card if chosen; in map mode the selected item is
      // shown directly on the map instead.
      if (
        selectedEntity != null &&
          uiState.openForm.entityRefSelectorViewMode != MainSurveyViewMode.MAP
      ) {
        EntityRefSelectedEntityCard(
          selectedEntity = selectedEntity,
          distanceAndBearingToEntity = distanceAndBearingToEntity,
        )
      }
    }

    if (uiState.openForm.entityRefSelectorViewMode == MainSurveyViewMode.MAP) {
      // MAP MODE: the map takes everything between the header and the bottom bar, edge to edge.
      EntityRefMapPicker(
        form = form,
        entityRefMap = entityRefMap,
        modifier = Modifier.weight(1f).fillMaxWidth(),
      )
    } else {
      // LIST MODE: a search field over the scrolling candidates of the target dataset.
      Column(
        modifier =
          Modifier.weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = ScreenMargin, end = ScreenMargin, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        EntityRefListPicker(
          uiState = uiState,
          actions = actions,
          form = form,
          selectedEntity = selectedEntity,
          filteredCandidates = filteredCandidates,
          distanceAndBearingToEntity = distanceAndBearingToEntity,
        )
      }
    }

    // Bottom Step Action Bar (Cancel vs Continue to Form Questions)
    EntityRefStepActionBar(
      actions = actions,
      controller = controller,
      form = form,
      selectedEntity = selectedEntity,
    )
  }
}

private val ScreenMargin = 16.dp

/**
 * The `entityref` step's header, as plain text on the screen: the step and the dataset (tertiary),
 * what to select, and the Map or List toggle.
 */
@Composable
private fun EntityRefStepHeader(
  uiState: DataCollectionUiState,
  actions: DataCollectionActions,
  form: FormPreviewItem,
  currentStepNum: Int,
  totalSteps: Int,
  allDatasetCandidates: List<GeospatialEntityItem>,
) {
  Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(
      text =
        listOf(
            stringResource(Res.string.app_entity_ref_step_badge, currentStepNum, totalSteps),
            form.targetDatasetName,
          )
          .filter { it.isNotBlank() }
          .joinToString(" • "),
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = stringResource(Res.string.app_select_target_type, form.targetTypeText.resolve()),
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.semantics { heading() },
    )
    Text(
      text =
        stringResource(
          Res.string.app_entity_ref_no_preselection,
          form.targetTypeText.resolve().lowercase(),
        ),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }

  // Segmented Toggle: Map vs List selector
  EntityRefViewModeToggle(
    uiState = uiState,
    actions = actions,
    allDatasetCandidates = allDatasetCandidates,
  )
}

/** The segmented toggle between picking the target on the map and from the list. */
@Composable
private fun EntityRefViewModeToggle(
  uiState: DataCollectionUiState,
  actions: DataCollectionActions,
  allDatasetCandidates: List<GeospatialEntityItem>,
) {
  SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
    MainSurveyViewMode.entries.forEachIndexed { idx, mode ->
      val isSelected = uiState.openForm.entityRefSelectorViewMode == mode
      SegmentedButton(
        selected = isSelected,
        onClick = { actions.updateEntityRefSelectorViewMode(mode) },
        shape =
          SegmentedButtonDefaults.itemShape(
            index = idx,
            count = MainSurveyViewMode.entries.size,
          ),
        icon = {
          Icon(
            imageVector =
              if (mode == MainSurveyViewMode.MAP) {
                Icons.Outlined.Map
              } else {
                Icons.AutoMirrored.Outlined.List
              },
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
        },
        label = {
          Text(
            text =
              if (mode == MainSurveyViewMode.MAP) {
                stringResource(Res.string.app_select_on_map)
              } else {
                stringResource(Res.string.app_select_from_list, allDatasetCandidates.size)
              },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
          )
        },
      )
    }
  }
}

/** The map feature picked as the form's target, with its GeoID and how far away it is. */
@Composable
private fun EntityRefSelectedEntityCard(
  selectedEntity: GeospatialEntityItem,
  distanceAndBearingToEntity: (entityId: String) -> StraightLineVector?,
) {
  OutlinedCard(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(width = 1.5.dp, color = MaterialTheme.colorScheme.primary),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.CheckCircle, // Filled: indicates the selected state.
          contentDescription = stringResource(Res.string.app_selected),
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Column {
          Text(
            text = stringResource(Res.string.app_selected_entity, selectedEntity.label),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          val (geoIdPrefix, geoIdSuffix) = geoIdLabelAffixes()
          val selectedWayfinding = wayfindingBadge(distanceAndBearingToEntity(selectedEntity.id))
          GeoIdText(
            entity = selectedEntity,
            prefix = geoIdPrefix,
            suffix =
              if (selectedWayfinding.isNotEmpty()) "$geoIdSuffix • $selectedWayfinding"
              else geoIdSuffix,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      TonalBadge(
        text = stringResource(Res.string.app_ready),
        tone = BadgeTone.PRIMARY,
      )
    }
  }
}

/** The `entityref` step's bottom bar: cancel the form, or continue with the selected target. */
@Composable
private fun EntityRefStepActionBar(
  actions: DataCollectionActions,
  controller: FormRunnerViewModel,
  form: FormPreviewItem,
  selectedEntity: GeospatialEntityItem?,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    tonalElevation = 2.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TextButton(
        onClick = {
          if (controller.hasUnsavedChanges()) {
            actions.setConfirmingDiscard(true)
          } else {
            actions.closeActiveFormRunner()
          }
        }
      ) {
        Text(
          stringResource(Res.string.app_cancel),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          softWrap = false,
        )
      }

      Button(
        onClick = { controller.nextStep() },
        enabled = selectedEntity != null,
        modifier = Modifier.weight(1f, fill = false),
      ) {
        Text(
          text =
            if (selectedEntity != null) {
              stringResource(FormsRes.string.forms_next)
            } else {
              stringResource(
                Res.string.app_select_target_to_continue,
                form.targetTypeText.resolve().lowercase(),
              )
            },
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          softWrap = false,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
      }
    }
  }
}
