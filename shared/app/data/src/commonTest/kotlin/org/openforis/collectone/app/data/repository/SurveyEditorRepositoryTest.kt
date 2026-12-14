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
package org.openforis.collectone.app.data.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import org.openforis.collectone.app.data.datasource.local.store.runNow
import org.openforis.collectone.app.data.datasource.local.store.seededStore
import org.openforis.collectone.app.domain.model.InvitationStatus
import org.openforis.collectone.app.domain.model.SurveyConfig
import org.openforis.collectone.app.domain.model.computeAgStackGeoId
import org.openforis.collectone.app.domain.model.editor.Collaborator
import org.openforis.collectone.app.domain.model.editor.CollaboratorRole
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityRow
import org.openforis.collectone.app.domain.model.editor.SurveyAccess
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.map.LatLng

class SurveyEditorRepositoryTest {
  private val store = seededStore()
  private val repository = SurveyEditorRepositoryImpl(store)

  private fun draft(surveyId: String): SurveyEditorDraft = runNow { repository.getDraft(surveyId) }

  @Test
  fun workingCopy_keepsUnsavedTitleDescriptionAndOrganization() {
    val surveyId = "00000032-8d62-5717-8074-f4917e0cd76d"
    val saved = draft(surveyId)
    val edited =
      saved.copy(
        details =
          saved.details.copy(
            title = "Renamed, not saved yet",
            description = "Unsaved description",
            organizationId = "unsaved-organization",
          )
      )
    runNow { repository.autosaveDraft(surveyId, edited) }

    // Edits to only the title, description, and organization are still a working copy, and it
    // shows them rather than the survey list's (saved) ones.
    val workingCopy = assertNotNull(runNow { repository.getWorkingCopyDraft(surveyId) })
    assertEquals("Renamed, not saved yet", workingCopy.details.title)
    assertEquals("Unsaved description", workingCopy.details.description)
    assertEquals("unsaved-organization", workingCopy.details.organizationId)
    assertEquals(workingCopy, runNow { repository.observeWorkingCopyDraft(surveyId).first() })
    assertEquals(saved.details.title, draft(surveyId).details.title)
  }

  @Test
  fun getDraft_derivesFormsForSurveysWithoutAStoredDraft() {
    val surveyId = "00000032-8d62-5717-8074-f4917e0cd76d"
    assertNull(runNow { store.transaction { surveyEditorDraft(surveyId) } })
    val draft = draft(surveyId)
    val forms = runNow { store.transaction { forms(surveyId) } }
    assertEquals(forms.map { it.id }, draft.forms.map { it.form.formId })
    assertTrue(draft.forms.all { it.form.questions.isNotEmpty() })
    assertEquals(draft, runNow { repository.observeDraft(surveyId).first() })
  }

  @Test
  fun getDraft_preservesAclCollaboratorsForPersonalSurveysWithoutWorkingCopy() {
    val personalSurveyId = "00000034-c088-5ab9-8b98-e6bccb3dca71"
    val fresh = seededStore()
    runNow {
      fresh.transaction {
        val config = surveyConfig(personalSurveyId) ?: SurveyConfig()
        putSurveyConfig(
          personalSurveyId,
          config.copy(
            collaborators =
              listOf(
                Collaborator(
                  email = "field.lead@example.org",
                  role = CollaboratorRole.SURVEY_ORGANIZER,
                  status = InvitationStatus.ACCEPTED,
                )
              )
          ),
        )
      }
    }
    assertNull(runNow { fresh.transaction { surveyEditorDraft(personalSurveyId) } })
    val derived = runNow { SurveyEditorRepositoryImpl(fresh).getDraft(personalSurveyId) }
    assertTrue(
      derived.sharing.collaborators.any {
        it.email.equals("field.lead@example.org", ignoreCase = true) &&
          it.role == CollaboratorRole.SURVEY_ORGANIZER &&
          it.status == InvitationStatus.ACCEPTED
      }
    )
    assertTrue(
      SurveyAccess.canManage(
        email = "field.lead@example.org",
        sharing = derived.sharing,
        organization = null,
      )
    )
    assertTrue(
      SurveyAccess.canManage(
        email = "admin@example.org",
        sharing = derived.sharing,
        organization = null,
        isPlatformAdmin = true,
      )
    )
  }

  @Test
  fun saveDraft_projectsLayerStyleAndRowEditsOntoTheSurvey() {
    val surveyId = "00000033-6b50-51cd-ac94-baea2ea06d65"
    val initial = draft(surveyId)
    val entitiesBefore = runNow { store.transaction { entities(surveyId) } }
    val dataset = initial.datasets.first { it.kind == DatasetKind.MAP_LAYER }
    val renamed = dataset.rows.first()
    val removed = dataset.rows.last()
    val renamedEntity = entitiesBefore.first { it.id == renamed.key }
    assertTrue(renamedEntity.submissions.isNotEmpty(), "fixture entity has Submissions")

    val edited = applyStyleRowAndFormEdits(initial, dataset, renamed.key, removed.key)
    runNow { repository.saveDraft(surveyId, edited) }

    val layer = runNow {
      store.transaction { mapLayers(surveyId) }
    }
      .first { it.datasetId == dataset.id }
    assertEquals(0xFFAD1457, layer.colorHex)
    assertEquals("flag", layer.iconName)
    val entitiesAfter = runNow { store.transaction { entities(surveyId) } }
    val renamedAfter = entitiesAfter.first { it.id == renamed.key }
    assertEquals("Renamed parcel", renamedAfter.label)
    assertEquals(renamedEntity.submissions, renamedAfter.submissions)
    assertNull(
      entitiesAfter.firstOrNull { it.id == removed.key },
      "removed row's map feature is gone",
    )
    val added = assertNotNull(entitiesAfter.firstOrNull { it.label == "Added in the editor" })
    assertEquals(layer.id, added.layerId)
    assertEquals(entitiesBefore.size, entitiesAfter.size)
    // Map features of other layers are untouched (apart from normalizing legacy seed GeoIDs).
    assertEquals(
      entitiesBefore
        .filter { it.layerId != layer.id }
        .map { it.copy(geoId = it.geometry.computeAgStackGeoId()) },
      entitiesAfter.filter { it.layerId != layer.id },
    )
    val forms = runNow { store.transaction { forms(surveyId) } }
    assertEquals("Updated form", forms.first().title)

    // Reopening shows the saved edits, with the new row keyed by its map feature.
    val reopened = draft(surveyId)
    val reopenedRows = reopened.datasets.first { it.key == dataset.key }.rows
    assertEquals(
      "Renamed parcel",
      reopenedRows.first { it.key == renamed.key }.values[dataset.labelProperty],
    )
    assertNotNull(reopenedRows.firstOrNull { it.key == added.id })
    assertTrue(reopenedRows.none { it.key == removed.key })
  }

  private fun applyStyleRowAndFormEdits(
    initial: SurveyEditorDraft,
    dataset: EntityDataset,
    renamedKey: String,
    removedKey: String,
  ): SurveyEditorDraft =
    initial.copy(
      datasets =
        initial.datasets.map { d ->
          if (d.key != dataset.key) {
            d
          } else {
            d.copy(
              style = d.style.copy(colorHex = "#AD1457", iconName = "flag"),
              rows =
                d.rows
                  .filter { it.key != removedKey }
                  .map { row ->
                    if (row.key == renamedKey) {
                      row.copy(values = row.values + (d.labelProperty to "Renamed parcel"))
                    } else {
                      row
                    }
                  } +
                  EntityRow(
                    key = "new-row",
                    values = mapOf(d.labelProperty to "Added in the editor"),
                    geometry = listOf(LatLng(-0.4150, 36.9500)),
                  ),
            )
          }
        },
      forms =
        initial.forms.mapIndexed { index, entry ->
          if (index == 0) {
            entry.copy(form = entry.form.copy(title = "Updated form"))
          } else {
            entry
          }
        },
    )

  @Test
  fun saveDraft_keepsMapFeaturesAddedSinceTheDraftWasOpened() {
    val surveyId = "00000033-6b50-51cd-ac94-baea2ea06d65"
    val opened = draft(surveyId)
    val template = runNow { store.transaction { entities(surveyId) } }.first()
    val added = template.copy(id = "entity-added-in-field", label = "Collected in the field")
    runNow { store.transaction { upsertEntity(surveyId, added) } }

    runNow { repository.saveDraft(surveyId, opened) }

    val after = runNow { store.transaction { entities(surveyId) } }
    assertEquals("Collected in the field", after.first { it.id == added.id }.label)
  }

  @Test
  fun saveDraft_removesFormsDroppedFromTheDraft() {
    val surveyId = "00000033-6b50-51cd-ac94-baea2ea06d65"
    val opened = draft(surveyId)
    val dropped = opened.forms.last()
    runNow { repository.saveDraft(surveyId, opened.copy(forms = opened.forms.dropLast(1))) }
    val forms = runNow { store.transaction { forms(surveyId) } }
    assertTrue(forms.none { it.id == dropped.form.formId })
    val config = runNow { store.transaction { surveyConfig(surveyId) } }
    assertNull(config?.formsById?.get(dropped.form.formId))
  }

  @Test
  fun saveDraft_projectsCustomAndDefaultFormCtaLabels() {
    val surveyId = "00000033-6b50-51cd-ac94-baea2ea06d65"
    val opened = draft(surveyId)
    val firstForm = opened.forms[0].form
    val secondForm = opened.forms[1].form
    // Seeded forms start with their custom button labels derived from FormPreviewItem.
    assertEquals("Register baseline parcel", firstForm.ctaLabel)
    assertEquals("Interview household", secondForm.ctaLabel)

    val edited =
      opened.copy(
        forms =
          opened.forms.mapIndexed { index, entry ->
            when (index) {
              // Update custom button label on the first form.
              0 -> entry.copy(form = entry.form.copy(ctaLabel = "Start parcel registration"))
              // Clear custom button label on the second form so it falls back to its title.
              1 -> entry.copy(form = entry.form.copy(ctaLabel = ""))
              else -> entry
            }
          }
      )
    runNow { repository.saveDraft(surveyId, edited) }

    val projectedForms = runNow { store.transaction { forms(surveyId) } }
    assertEquals(
      "Start parcel registration",
      projectedForms.first { it.id == firstForm.formId }.ctaLabel,
    )
    assertEquals(
      secondForm.title,
      projectedForms.first { it.id == secondForm.formId }.ctaLabel,
    )
  }
}
