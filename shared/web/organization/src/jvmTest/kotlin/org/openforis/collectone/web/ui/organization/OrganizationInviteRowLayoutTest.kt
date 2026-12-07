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
package org.openforis.collectone.web.ui.organization

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.openforis.collectone.app.domain.model.Organization
import org.openforis.collectone.app.domain.model.OrganizationRole

/** Layout of the Members pane's "Invite people by email" row. */
@OptIn(ExperimentalTestApi::class)
class OrganizationInviteRowLayoutTest {
  private val organization = Organization(id = "org-1", name = "Kenya Forest Service")

  @Test
  fun roleSelector_linesUpWithTheEmailField_andInviteIsCenteredOnThem() =
    runDesktopComposeUiTest(width = 900, height = 300) {
      setContent {
        MaterialTheme {
          Box(Modifier.width(800.dp).padding(16.dp)) {
            InviteMemberRow(organization = organization, onInvite = { _, _ -> null })
          }
        }
      }
      waitForIdle()

      val email =
        onNode(hasSetTextAction() and hasText("Invite people by email")).getUnclippedBoundsInRoot()
      // The role selector is a read-only text field showing the selected role.
      val role = onNode(hasText("Role") and hasText("Member")).getUnclippedBoundsInRoot()
      val invite = onNodeWithText("Invite").getUnclippedBoundsInRoot()

      assertEquals(email.top, role.top, "role selector top")
      // An empty field measures its resting label, which can round its height by a pixel.
      assertTrue(
        (email.bottom - role.bottom).value in -1f..1f,
        "role selector bottom (${role.bottom}) should match the email field's (${email.bottom})",
      )

      // Both fields start below the label inset, so their outlines are centered that much lower.
      val labelInset = 8.dp
      val outlineCenter = (email.top + labelInset + email.bottom) / 2
      val inviteCenter = (invite.top + invite.bottom) / 2
      assertTrue(
        (inviteCenter - outlineCenter).value in -1f..1f,
        "Invite center ($inviteCenter) should match the fields' outline center ($outlineCenter)",
      )
    }

  @Test
  fun invite_sendsTheEmailAndRole_andClearsTheField() =
    runDesktopComposeUiTest(width = 900, height = 300) {
      val invited = mutableListOf<Pair<String, OrganizationRole>>()
      setContent {
        MaterialTheme {
          Box(Modifier.width(800.dp).padding(16.dp)) {
            InviteMemberRow(
              organization = organization,
              onInvite = { email, role ->
                invited += email to role
                null
              },
            )
          }
        }
      }
      waitForIdle()

      onNode(hasSetTextAction() and hasText("Invite people by email"))
        .performTextInput("ada@example.org")
      waitForIdle()
      onNodeWithText("Invite").performClick()
      waitForIdle()

      assertEquals(listOf("ada@example.org" to OrganizationRole.MEMBER), invited)
      assertEquals(0, onAllNodes(hasText("ada@example.org")).fetchSemanticsNodes().size)
    }
}
