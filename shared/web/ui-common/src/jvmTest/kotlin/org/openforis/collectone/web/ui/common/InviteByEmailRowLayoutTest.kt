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
package org.openforis.collectone.web.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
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
import org.openforis.collectone.web.ui.common.people.InviteByEmailRow

/** Layout and behaviour of the shared "invite by email" row. */
@OptIn(ExperimentalTestApi::class)
class InviteByEmailRowLayoutTest {

  @Test
  fun roleSelector_linesUpWithTheEmailField_andInviteIsCenteredOnThem() =
    runDesktopComposeUiTest(width = 900, height = 300) {
      setContent { InviteRowUnderTest(inviteIcon = null) }
      waitForIdle()

      assertAligned()
    }

  @Test
  fun inviteButtonWithIcon_isStillCenteredOnTheFields() =
    runDesktopComposeUiTest(width = 900, height = 300) {
      setContent { InviteRowUnderTest(inviteIcon = Icons.Outlined.PersonAdd) }
      waitForIdle()

      assertAligned()
    }

  @Test
  fun invite_isEnabledOnceAnEmailIsEntered_andShowsTheError() =
    runDesktopComposeUiTest(width = 900, height = 300) {
      val invited = mutableListOf<String>()
      setContent {
        InviteRowUnderTest(inviteIcon = null, error = "Not an email", invited = invited)
      }
      waitForIdle()

      onNodeWithText("Invite").assertIsNotEnabled()
      onNode(hasSetTextAction() and hasText("Email")).performTextInput("someone")
      waitForIdle()
      onNodeWithText("Invite").assertIsEnabled().performClick()
      waitForIdle()

      assertEquals(listOf("someone"), invited)
      onNodeWithText("Not an email").assertExists()
    }

  private fun ComposeUiTest.assertAligned() {
    val email = onNode(hasSetTextAction() and hasText("Email")).getUnclippedBoundsInRoot()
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
}

@Composable
private fun InviteRowUnderTest(
  inviteIcon: ImageVector?,
  error: String? = null,
  invited: MutableList<String> = mutableListOf(),
) {
  var email by remember { mutableStateOf("") }
  var role by remember { mutableStateOf("Member") }
  var shownError by remember { mutableStateOf<String?>(null) }
  MaterialTheme {
    Box(Modifier.width(800.dp).padding(16.dp)) {
      InviteByEmailRow(
        email = email,
        onEmailChange = { email = it },
        emailLabel = "Email",
        errorText = shownError,
        role = role,
        roles = listOf("Member", "Manager"),
        roleLabel = "Role",
        roleText = { it },
        onRoleChange = { role = it },
        inviteLabel = "Invite",
        onInvite = {
          invited += email
          shownError = error
        },
        inviteIcon = inviteIcon,
      )
    }
  }
}
