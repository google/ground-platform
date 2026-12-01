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
package org.openforis.collectone.v2.app.data.seed.backend

import org.openforis.collectone.v2.app.domain.model.CachedProfile
import org.openforis.collectone.v2.app.domain.model.EarthEnginePresets
import org.openforis.collectone.v2.app.domain.model.ImagerySource
import org.openforis.collectone.v2.app.domain.model.ImagerySourceType
import org.openforis.collectone.v2.app.domain.model.MembershipStatus
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.OrganizationMember
import org.openforis.collectone.v2.app.domain.model.OrganizationRole
import org.openforis.collectone.v2.app.domain.model.OrganizationType

/**
 * Sample organizations. Includes the synthetic [ALL_USERS] organization (whose imagery sources are
 * available across all surveys), plus [KENYA_FOREST_SERVICE], [MEKONG_MANGROVE_ALLIANCE], and the
 * listed [OPEN_FORIS_COMMUNITY].
 */
object BackendStaticOrganizationsData {
  const val ALL_USERS = Organization.ALL_USERS_ID
  const val KENYA_FOREST_SERVICE = "00000013-31cc-5c95-90ea-379f624a5c72"
  const val MEKONG_MANGROVE_ALLIANCE = "00000014-1894-5118-9a64-566bbe3875bf"
  const val OPEN_FORIS_COMMUNITY = "00000015-d5d3-5e48-aea5-de421811bc13"
  const val TEMPLATE_TESTERS = "00000016-5b7e-5c11-9f32-7a8c9d4e2b10"

  /** Email of the sample signed-in user. */
  const val SIGNED_IN_EMAIL = "maya.lin@collect-one.example.org"

  private val signedInProfile = CachedProfile("Maya Lin", "avatar:2", "2026-02-10")

  fun defaultOrganizations(): List<Organization> =
    listOf(
      Organization(
        id = ALL_USERS,
        name = "All users",
        description =
          "Synthetic platform-wide organization providing shared imagery sources and the global " +
            "library to every Collect One user across all surveys.",
        isListed = false,
        isSynthetic = true,
        createdOn = "2025-01-01",
        // Its Managers are the platform admins. The sample signed-in user is one, so they
        // can edit the global imagery sources and library; everyone else is a read-only member.
        members =
          listOf(
            OrganizationMember(
              email = SIGNED_IN_EMAIL,
              role = OrganizationRole.MANAGER,
              profile = signedInProfile,
              userId = "uid-maya-lin",
            )
          ),
        imagerySources =
          listOf(
            ImagerySource(
              id = "imagery-all-users-opentopomap",
              name = "OpenTopoMap Contours",
              urlTemplate = "https://tile.opentopomap.org/{z}/{x}/{y}.png",
              type = ImagerySourceType.XYZ_TILES,
              allowOfflineDownload = true,
            )
          ) + EarthEnginePresets.defaultImagerySources(),
      ),
      Organization(
        id = KENYA_FOREST_SERVICE,
        name = "Kenya Forest Service",
        description =
          "National forest monitoring, agroforestry extension, and EUDR traceability programs " +
            "across Kenya's highland counties.",
        websiteUrl = "https://www.kenyaforestservice.org",
        isListed = true,
        createdOn = "2026-01-12",
        organizationType = OrganizationType.GOVERNMENT_AGENCY,
        countryCode = "KE",
        imagerySources =
          listOf(
            ImagerySource(
              id = "imagery-kfs-hillshade",
              name = "Kenya Forest Hillshade",
              urlTemplate =
                "https://server.arcgisonline.com/ArcGIS/rest/services/Elevation/World_Hillshade/MapServer/tile/{z}/{y}/{x}",
              type = ImagerySourceType.XYZ_TILES,
              allowOfflineDownload = true,
            )
          ),
        members =
          listOf(
            OrganizationMember(
              email = SIGNED_IN_EMAIL,
              role = OrganizationRole.MANAGER,
              profile = signedInProfile,
              userId = "uid-maya-lin",
            ),
            OrganizationMember(
              email = "organizer@example.org",
              role = OrganizationRole.MANAGER,
              profile = CachedProfile("Amina Wanjiru", "avatar:3", "2026-01-12"),
              userId = "uid-organizer",
            ),
            OrganizationMember(
              email = "field.lead@example.org",
              role = OrganizationRole.MEMBER,
              profile = CachedProfile("Daniel Kiprop", "avatar:0", "2026-01-20"),
              userId = "uid-field-lead",
            ),
            OrganizationMember(
              email = "collector.one@example.org",
              role = OrganizationRole.MEMBER,
              profile = CachedProfile("Grace Njeri", "avatar:5", "2026-02-02"),
              userId = "uid-collector-one",
            ),
            // The regular user of the web apps' development sign-in with fake accounts.
            OrganizationMember(
              email = "ima.user@example.org",
              role = OrganizationRole.MEMBER,
              profile = CachedProfile("Ima User", "avatar:3", "2026-02-10"),
              userId = "uid-ima-user",
            ),
            OrganizationMember(
              email = "james.otieno@example.org",
              role = OrganizationRole.MEMBER,
              status = MembershipStatus.REQUESTED,
              profile = CachedProfile("James Otieno", "avatar:7"),
            ),
            OrganizationMember(
              email = "wanjiku.m@example.org",
              role = OrganizationRole.MEMBER,
              status = MembershipStatus.INVITED,
              inviteToken = "kfs-7f3a9c",
            ),
          ),
      ),
      Organization(
        id = MEKONG_MANGROVE_ALLIANCE,
        name = "Mekong Delta Mangrove Alliance",
        description =
          "Coalition of provincial agencies and NGOs restoring intertidal mangrove belts in the " +
            "Mekong Delta.",
        websiteUrl = "https://example.org/mekong-mangroves",
        isListed = true,
        createdOn = "2025-11-03",
        organizationType = OrganizationType.NGO,
        countryCode = "VN",
        imagerySources =
          listOf(
            ImagerySource(
              id = "imagery-mma-osm",
              name = "Mekong Delta OpenStreetMap",
              urlTemplate = "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
              type = ImagerySourceType.XYZ_TILES,
              allowOfflineDownload = false,
            )
          ),
        members =
          listOf(
            OrganizationMember(
              email = "linh.tran@example.org",
              role = OrganizationRole.MANAGER,
              profile = CachedProfile("Linh Trần", "avatar:1", "2025-11-03"),
              userId = "uid-linh-tran",
            ),
            OrganizationMember(
              email = SIGNED_IN_EMAIL,
              role = OrganizationRole.MEMBER,
              profile = signedInProfile,
              userId = "uid-maya-lin",
            ),
            OrganizationMember(
              email = "minh.nguyen@example.org",
              role = OrganizationRole.MEMBER,
              profile = CachedProfile("Minh Nguyễn", "avatar:6", "2025-12-15"),
              userId = "uid-minh-nguyen",
            ),
          ),
      ),
      Organization(
        id = OPEN_FORIS_COMMUNITY,
        name = "Open Foris Community",
        description =
          "Open community of practice sharing survey templates and methods for forest and land " +
            "monitoring.",
        websiteUrl = "https://openforis.org",
        isListed = true,
        createdOn = "2025-09-01",
        // A global community of practice: no single country.
        organizationType = OrganizationType.OTHER,
        // Keeps its data out of platform-wide impact numbers (its own dashboards are unaffected).
        excludeFromPlatformAggregates = true,
        members =
          listOf(
            OrganizationMember(
              email = "community@example.org",
              role = OrganizationRole.MANAGER,
              profile = CachedProfile("Sofia Rossi", "avatar:1", "2025-09-01"),
              userId = "uid-community",
            )
          ),
      ),
      Organization(
        id = TEMPLATE_TESTERS,
        name = "Template testers",
        description =
          "Sandbox organization preseeded with one survey for each global form template.",
        isListed = true,
        createdOn = "2026-03-01",
        organizationType = OrganizationType.OTHER,
        excludeFromPlatformAggregates = true,
        members =
          listOf(
            OrganizationMember(
              email = SIGNED_IN_EMAIL,
              role = OrganizationRole.MANAGER,
              profile = signedInProfile,
              userId = "uid-maya-lin",
            ),
            OrganizationMember(
              email = "ima.user@example.org",
              role = OrganizationRole.MEMBER,
              profile = CachedProfile("Ima User", "avatar:3", "2026-03-01"),
              userId = "uid-ima-user",
            ),
          ),
      ),
    )

  /**
   * Organization each sample survey belongs to, or `null` for personal surveys. Keyed by survey ID.
   */
  fun organizationIdForSurvey(surveyId: String): String? =
    when {
      BackendStaticTemplateSurveysData.isTemplateSurvey(surveyId) -> TEMPLATE_TESTERS
      surveyId == "00000033-6b50-51cd-ac94-baea2ea06d65" ||
        surveyId == "00000036-1a1c-5c51-997f-28b67d813aa3" ||
        surveyId == "00000032-8d62-5717-8074-f4917e0cd76d" -> KENYA_FOREST_SERVICE
      surveyId == "00000035-caf4-571e-b907-f506f92666ab" -> MEKONG_MANGROVE_ALLIANCE
      else -> null
    }

  /** Owner of each sample survey. */
  fun ownerEmailForSurvey(surveyId: String): String =
    when (surveyId) {
      "00000033-6b50-51cd-ac94-baea2ea06d65" -> "organizer@example.org"
      "00000035-caf4-571e-b907-f506f92666ab" -> "linh.tran@example.org"
      else -> SIGNED_IN_EMAIL
    }
}
