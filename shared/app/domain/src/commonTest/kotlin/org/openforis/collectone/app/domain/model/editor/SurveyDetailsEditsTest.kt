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
package org.openforis.collectone.app.domain.model.editor

import kotlin.test.Test
import kotlin.test.assertEquals

class SurveyDetailsEditsTest {
  @Test
  fun collaborators_changeRoleAndAreRemovedByEmail() {
    val sharing =
      SharingSettings(
        ownerEmail = "owner@example.org",
        collaborators =
          listOf(
            Collaborator("a@example.org", CollaboratorRole.DATA_COLLECTOR),
            Collaborator("b@example.org", CollaboratorRole.DATA_COLLECTOR),
          ),
      )

    val promoted = sharing.withCollaboratorRole("b@example.org", CollaboratorRole.SURVEY_ORGANIZER)
    val removed = sharing.withoutCollaborator("a@example.org")

    assertEquals(
      listOf(CollaboratorRole.DATA_COLLECTOR, CollaboratorRole.SURVEY_ORGANIZER),
      promoted.collaborators.map { it.role },
    )
    assertEquals(listOf("b@example.org"), removed.collaborators.map { it.email })
    assertEquals(sharing, sharing.withoutCollaborator("nobody@example.org"))
  }
}
