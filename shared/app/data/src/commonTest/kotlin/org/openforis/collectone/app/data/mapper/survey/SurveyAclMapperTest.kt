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
package org.openforis.collectone.app.data.mapper.survey

import kotlin.test.Test
import kotlin.test.assertEquals
import org.openforis.collectone.app.domain.model.editor.CollaboratorRole
import org.openforis.collectone.proto.survey.Role

/** `SurveyAcl.default_role` reads as `VIEWER` unless it names `DATA_COLLECTOR`. */
class SurveyAclMapperTest {
  @Test
  fun sharingRole_unsetOrInvalid_isViewer() {
    assertEquals(CollaboratorRole.VIEWER, SurveyAclMapper.sharingRoleFromProto(null))
    assertEquals(
      CollaboratorRole.VIEWER,
      SurveyAclMapper.sharingRoleFromProto(Role.ROLE_UNSPECIFIED),
    )
    assertEquals(
      CollaboratorRole.VIEWER,
      SurveyAclMapper.sharingRoleFromProto(Role.ROLE_SURVEY_ORGANIZER),
    )
  }

  @Test
  fun sharingRole_viewerOrDataCollector_isKept() {
    assertEquals(CollaboratorRole.VIEWER, SurveyAclMapper.sharingRoleFromProto(Role.ROLE_VIEWER))
    assertEquals(
      CollaboratorRole.DATA_COLLECTOR,
      SurveyAclMapper.sharingRoleFromProto(Role.ROLE_DATA_COLLECTOR),
    )
  }
}
