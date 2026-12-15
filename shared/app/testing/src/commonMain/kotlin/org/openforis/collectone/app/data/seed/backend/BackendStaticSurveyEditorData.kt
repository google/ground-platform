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
package org.openforis.collectone.app.data.seed.backend

import org.openforis.collectone.app.data.sync.InitialSyncLoader
import org.openforis.collectone.app.domain.model.CachedProfile
import org.openforis.collectone.app.domain.model.InvitationStatus
import org.openforis.collectone.app.domain.model.editor.Collaborator
import org.openforis.collectone.app.domain.model.editor.CollaboratorRole
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityProperty
import org.openforis.collectone.app.domain.model.editor.EntityRow
import org.openforis.collectone.app.domain.model.editor.PropertyType
import org.openforis.collectone.app.domain.model.editor.SharingPolicy
import org.openforis.collectone.app.domain.model.editor.SharingSettings
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.map.LatLng

/**
 * Survey editor fixtures that cannot be derived from the runtime survey data (fictional sample
 * data): sharing people, the survey area and languages, and Data tables.
 *
 * Forms and Map layers are derived from the seeded Forms, Map layers, and map features by
 * `SurveyEditorDerivation`; these extras are merged on top of that derived draft by
 * [InitialSyncLoader].
 */
object BackendStaticSurveyEditorData {
  /** ID of the Mekong Delta sample survey, owned by another user who invited the signed-in one. */
  const val MEKONG_DELTA_SURVEY_ID: String = "00000035-caf4-571e-b907-f506f92666ab"

  /** The seeded draft for the Kenya coffee survey: [derived] plus the extras below. */
  fun kenyaCoffeeDraft(derived: SurveyEditorDraft): SurveyEditorDraft =
    derived.copy(
      sharing = kenyaSharing(),
      datasets = derived.datasets + listOf(farmers(), treeSpecies()),
    )

  /**
   * The seeded draft for [MEKONG_DELTA_SURVEY_ID]: [derived], owned by another user and shared with
   * the signed-in user ([mekongDeltaSharing]).
   */
  fun mekongDeltaDraft(derived: SurveyEditorDraft): SurveyEditorDraft =
    derived.copy(sharing = mekongDeltaSharing())

  /** Center of the Arusha land use survey: the city of Arusha, Tanzania. */
  fun arushaCenter(): LatLng = LatLng(-3.3800, 36.6800)

  /** Center of the Pará forest assessment: a block of forest sample plots. */
  fun paraCenter(): LatLng = LatLng(-3.4600, -62.2100)

  /** Center of the Ashanti commodity plot survey: around Kumasi, Ghana. */
  fun ashantiCenter(): LatLng = LatLng(6.6900, -1.6200)

  /** Center of the Kakamega household panel: Kakamega town, Kenya. */
  fun kakamegaCenter(): LatLng = LatLng(0.2800, 34.7500)

  /** Center of the Mekong Delta mangrove restoration: its coastal mangrove belt. */
  fun mekongDeltaCenter(): LatLng = LatLng(9.8200, 106.3400)

  fun kenyaSharing() =
    SharingSettings(
      ownerEmail = "organizer@example.org",
      ownerProfile = CachedProfile("Amina Wanjiru", "avatar:3", "2026-03-02"),
      policy = SharingPolicy.RESTRICTED,
      collaborators =
        listOf(
          Collaborator(
            BackendStaticSurveysData.SIGNED_IN_EMAIL,
            CollaboratorRole.SURVEY_ORGANIZER,
            InvitationStatus.ACCEPTED,
            userId = "uid-maya-lin",
            profile = CachedProfile("Maya Lin", "avatar:2", "2026-02-10"),
          ),
          Collaborator(
            "field.lead@example.org",
            CollaboratorRole.SURVEY_ORGANIZER,
            InvitationStatus.ACCEPTED,
            userId = "uid-field-lead",
            profile = CachedProfile("Daniel Kiprop", "avatar:0", "2026-03-04"),
          ),
          Collaborator(
            "collector.one@example.org",
            CollaboratorRole.DATA_COLLECTOR,
            InvitationStatus.ACCEPTED,
            userId = "uid-collector-one",
            profile = CachedProfile("Grace Njeri", "avatar:5", "2026-03-06"),
          ),
          // The regular user of the web apps' development sign-in with fake accounts.
          Collaborator(
            "ima.user@example.org",
            CollaboratorRole.DATA_COLLECTOR,
            InvitationStatus.ACCEPTED,
            userId = "uid-ima-user",
            profile = CachedProfile("Ima User", "avatar:3", "2026-03-08"),
          ),
          Collaborator(
            "collector.two@example.org",
            CollaboratorRole.DATA_COLLECTOR,
            inviteToken = "k7q2-mx4p",
          ),
          Collaborator("reviewer@example.org", CollaboratorRole.VIEWER, inviteToken = "r9w3-bt6d"),
        ),
    )

  fun mekongDeltaSharing() =
    SharingSettings(
      ownerEmail = BackendStaticSurveysData.ownerEmailForSurvey(MEKONG_DELTA_SURVEY_ID),
      ownerProfile = CachedProfile("Linh Tran", "avatar:6", "2026-02-11"),
      policy = SharingPolicy.RESTRICTED,
      collaborators =
        listOf(
          Collaborator(
            BackendStaticSurveysData.SIGNED_IN_EMAIL,
            CollaboratorRole.DATA_COLLECTOR,
            InvitationStatus.ACCEPTED,
            userId = "uid-maya-lin",
            profile = CachedProfile("Maya Lin", "avatar:2", "2026-02-10"),
          )
        ),
    )

  fun farmers() =
    EntityDataset(
      key = "d3",
      kind = DatasetKind.DATA_TABLE,
      id = "farmers",
      displayName = "Farmers",
      description = "Cooperative member roster (fictional sample data).",
      keyProperty = "farmer_id",
      labelProperty = "name",
      fieldCreationEnabled = true,
      properties =
        listOf(
          EntityProperty("farmer_id", "Farmer ID", PropertyType.TEXT, required = true),
          EntityProperty("name", "Name", PropertyType.TEXT, required = true),
          EntityProperty("cooperative", "Cooperative", PropertyType.TEXT),
          EntityProperty("member_since", "Member since", PropertyType.DATE),
          EntityProperty("certified", "Certified", PropertyType.BOOLEAN),
        ),
      rows =
        listOf(
          EntityRow(
            "r1",
            mapOf(
              "farmer_id" to "F-001",
              "name" to "Farmer A",
              "cooperative" to "Gatura",
              "member_since" to "2019-06-01",
              "certified" to "yes",
            ),
          ),
          EntityRow(
            "r2",
            mapOf(
              "farmer_id" to "F-002",
              "name" to "Farmer B",
              "cooperative" to "Gatura",
              "member_since" to "2021-02-15",
              "certified" to "no",
            ),
          ),
          EntityRow(
            "r3",
            mapOf(
              "farmer_id" to "F-003",
              "name" to "Farmer C",
              "cooperative" to "Mathira",
              "member_since" to "2018-09-30",
              "certified" to "yes",
            ),
          ),
        ),
    )

  fun treeSpecies() =
    EntityDataset(
      key = "d4",
      kind = DatasetKind.DATA_TABLE,
      id = "tree_species",
      displayName = "Tree species",
      description = "Shade tree species lookup list.",
      keyProperty = "code",
      labelProperty = "common_name",
      properties =
        listOf(
          EntityProperty("code", "Code", PropertyType.TEXT, required = true),
          EntityProperty("scientific_name", "Scientific name", PropertyType.TEXT, required = true),
          EntityProperty("common_name", "Common name", PropertyType.TEXT),
          EntityProperty("native", "Native", PropertyType.BOOLEAN),
        ),
      rows =
        listOf(
          EntityRow(
            "r1",
            mapOf(
              "code" to "GRRO",
              "scientific_name" to "Grevillea robusta",
              "common_name" to "Silky oak",
              "native" to "no",
            ),
          ),
          EntityRow(
            "r2",
            mapOf(
              "code" to "COAF",
              "scientific_name" to "Cordia africana",
              "common_name" to "Large-leaved cordia",
              "native" to "yes",
            ),
          ),
          EntityRow(
            "r3",
            mapOf(
              "code" to "CRME",
              "scientific_name" to "Croton megalocarpus",
              "common_name" to "Croton",
              "native" to "yes",
            ),
          ),
          EntityRow(
            "r4",
            mapOf(
              "code" to "MAIN",
              "scientific_name" to "Macadamia integrifolia",
              "common_name" to "Macadamia",
              "native" to "no",
            ),
          ),
        ),
    )
}
