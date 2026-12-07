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
package org.openforis.collectone.web.ui.common.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.openforis.collectone.core.forms.ui.controls.Button
import org.openforis.collectone.web.ui.common.DropdownSelector

/**
 * Top inset of an outlined text field with a label: the space the label takes when it floats on the
 * outline (half of its `bodySmall` line).
 */
private val OutlinedFieldLabelInset = 8.dp

/**
 * Row for inviting a person by email: the email field, the role to give, and the invite button, on
 * one line. The role selector lines up with the email field, and the button is centered on the
 * fields' outlines. Shared by the survey editor's Sharing pane and the organization's Members pane.
 *
 * @param errorText error shown under the email field, or `null` for none.
 * @param onInvite called when the invite button is clicked; it is enabled once [email] isn't blank.
 * @param inviteIcon icon shown before [inviteLabel], or `null` for none.
 */
@Composable
fun <R> InviteByEmailRow(
  email: String,
  onEmailChange: (String) -> Unit,
  emailLabel: String,
  errorText: String?,
  role: R,
  roles: List<R>,
  roleLabel: String,
  roleText: @Composable (R) -> String,
  onRoleChange: (R) -> Unit,
  inviteLabel: String,
  onInvite: () -> Unit,
  modifier: Modifier = Modifier,
  roleWidth: Dp = 190.dp,
  inviteIcon: ImageVector? = null,
) {
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.Top,
  ) {
    OutlinedTextField(
      value = email,
      onValueChange = onEmailChange,
      label = { Text(emailLabel) },
      singleLine = true,
      isError = errorText != null,
      supportingText = errorText?.let { { Text(it) } },
      modifier = Modifier.weight(1f),
    )
    // The role selector is an outlined text field like the email field, so it needs no offset to
    // line up with it.
    Box(modifier = Modifier.width(roleWidth)) {
      DropdownSelector(
        label = roleLabel,
        selectedText = roleText(role),
        options = roles,
        optionText = roleText,
        onSelect = onRoleChange,
      )
    }
    Button(
      onClick = onInvite,
      enabled = email.isNotBlank(),
      // Centers the button on the fields' outlines, which start below the label inset.
      modifier =
        Modifier.padding(top = OutlinedFieldLabelInset)
          .height(OutlinedTextFieldDefaults.MinHeight)
          .wrapContentHeight(),
    ) {
      if (inviteIcon != null) {
        Icon(inviteIcon, contentDescription = null)
        Spacer(Modifier.width(6.dp))
      }
      Text(inviteLabel)
    }
  }
}
