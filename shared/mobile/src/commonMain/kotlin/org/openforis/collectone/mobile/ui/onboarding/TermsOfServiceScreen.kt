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
package org.openforis.collectone.mobile.ui.onboarding

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.ui.common.VerticalScrollBar
import org.openforis.collectone.app.ui.common.rememberHasScrolledToBottom
import org.openforis.collectone.app.ui.onboarding.OnboardingActions
import org.openforis.collectone.app.ui.onboarding.OnboardingUiState
import org.openforis.collectone.app.ui.onboarding.termsOfServiceParagraphs
import org.openforis.collectone.mobile.resources.Res
import org.openforis.collectone.mobile.resources.mobile_back
import org.openforis.collectone.mobile.resources.mobile_terms_of_service_title
import org.openforis.collectone.mobile.resources.mobile_tos_agree_checkbox
import org.openforis.collectone.mobile.resources.mobile_tos_continue
import org.openforis.collectone.mobile.resources.mobile_tos_decline
import org.openforis.collectone.mobile.resources.mobile_tos_intro
import org.openforis.collectone.mobile.resources.mobile_tos_signed_in_as
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.Checkbox
import org.openforis.collectone.ui.controls.IconButton
import org.openforis.collectone.ui.controls.OutlinedButton
import org.openforis.collectone.ui.controls.OutlinedCard
import org.openforis.collectone.ui.controls.Surface
import org.openforis.collectone.ui.controls.toggleable

private const val DISABLED_CONTENT_ALPHA = 0.38f

/**
 * Terms of Service.
 *
 * During onboarding ([readOnly] false), the agreement checkbox starts unchecked and disabled until
 * the user scrolls to the bottom of the terms, and Continue stays disabled until the checkbox is
 * ticked; declining (or closing) signs the user out and returns to Sign in.
 *
 * When already accepted or opened from the navigation drawer ([readOnly] true), the terms are
 * displayed in read-only mode without the agreement checkbox or Accept/Decline buttons, and
 * navigating back calls [onBack] to return to the previous screen without signing out.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TermsOfServiceScreen(
  uiState: OnboardingUiState,
  actions: OnboardingActions,
  readOnly: Boolean = uiState.hasAcceptedTerms,
  onBack: () -> Unit = actions::declineTermsOfService,
) {
  val onSurfaceColor = MaterialTheme.colorScheme.onSurface
  val declineLabel = stringResource(Res.string.mobile_tos_decline)
  val continueLabel = stringResource(Res.string.mobile_tos_continue)
  val agreeCheckboxLabel = stringResource(Res.string.mobile_tos_agree_checkbox)
  val termsScrollState =
    rememberSaveable(uiState.profile.email, saver = ScrollState.Saver) { ScrollState(0) }
  val hasScrolledToBottom =
    rememberHasScrolledToBottom(termsScrollState, resetKey = uiState.profile.email)

  Scaffold(
    topBar = { TermsOfServiceTopBar(userEmail = uiState.profile.email, onBack = onBack) },
    bottomBar = {
      if (!readOnly) {
        TermsOfServiceBottomBar(
          declineLabel = declineLabel,
          continueLabel = continueLabel,
          continueEnabled = hasScrolledToBottom && uiState.termsCheckboxChecked,
          onDecline = actions::declineTermsOfService,
          onContinue = actions::acceptTermsOfService,
        )
      }
    },
    containerColor = MaterialTheme.colorScheme.surface,
  ) { innerPadding ->
    Column(
      modifier =
        Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 18.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      if (!readOnly) {
        Text(
          text = stringResource(Res.string.mobile_tos_intro),
          style = MaterialTheme.typography.bodyMedium,
          color = onSurfaceColor,
          fontWeight = FontWeight.SemiBold,
        )
      }

      TermsOfServiceCard(
        scrollState = termsScrollState,
        modifier = Modifier.fillMaxWidth().weight(1f),
      )

      if (!readOnly) {
        TermsOfServiceAgreeCheckbox(
          checked = uiState.termsCheckboxChecked,
          enabled = hasScrolledToBottom,
          label = agreeCheckboxLabel,
          onCheckedChange = actions::setTermsChecked,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TermsOfServiceTopBar(userEmail: String, onBack: () -> Unit) {
  TopAppBar(
    title = {
      Column {
        Text(
          text = stringResource(Res.string.mobile_terms_of_service_title),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        if (userEmail.isNotBlank()) {
          Text(
            text = stringResource(Res.string.mobile_tos_signed_in_as, userEmail),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    },
    navigationIcon = {
      IconButton(onClick = onBack) {
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
          contentDescription = stringResource(Res.string.mobile_back),
        )
      }
    },
    colors =
      TopAppBarDefaults.topAppBarColors(
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
      ),
  )
}

@Composable
private fun TermsOfServiceBottomBar(
  declineLabel: String,
  continueLabel: String,
  continueEnabled: Boolean,
  onDecline: () -> Unit,
  onContinue: () -> Unit,
) {
  // Same surface as the rest of the screen, with no elevation, so the buttons sit on the screen
  // rather than on a bar of another color.
  Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
    Row(
      modifier =
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).semantics {
          isTraversalGroup = true
          traversalIndex = 2f
        },
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      OutlinedButton(
        onClick = onDecline,
        modifier =
          Modifier.weight(0.42f).semantics(mergeDescendants = true) {
            role = Role.Button
            contentDescription = declineLabel
            traversalIndex = 0f
          },
        shape = MaterialTheme.shapes.medium,
      ) {
        Text(declineLabel)
      }
      Button(
        onClick = onContinue,
        enabled = continueEnabled,
        modifier =
          Modifier.weight(0.58f).semantics(mergeDescendants = true) {
            role = Role.Button
            contentDescription = continueLabel
            traversalIndex = 1f
          },
        shape = MaterialTheme.shapes.medium,
      ) {
        Text(
          text = continueLabel,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}

@Composable
private fun TermsOfServiceCard(scrollState: ScrollState, modifier: Modifier = Modifier) {
  OutlinedCard(
    modifier = modifier,
    shape = MaterialTheme.shapes.medium,
    colors =
      CardDefaults.outlinedCardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
      ),
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      val paragraphs = termsOfServiceParagraphs()
      // Defer attaching verticalScroll until the async string resource has loaded so ScrollState
      // does not measure an empty column (maxValue == 0) and prematurely unlock agreement.
      if (paragraphs.isNotEmpty()) {
        Column(
          modifier =
            Modifier.fillMaxSize()
              .verticalScroll(scrollState)
              .padding(start = 16.dp, top = 16.dp, end = 22.dp, bottom = 16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          paragraphs.forEach { paragraph ->
            Text(
              text = paragraph,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
      VerticalScrollBar(
        scrollState = scrollState,
        modifier =
          Modifier.align(Alignment.CenterEnd)
            .fillMaxHeight()
            .padding(vertical = 8.dp, horizontal = 2.dp),
      )
    }
  }
}

@Composable
private fun TermsOfServiceAgreeCheckbox(
  checked: Boolean,
  enabled: Boolean,
  label: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  val onSurfaceColor = MaterialTheme.colorScheme.onSurface
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .toggleable(
          value = checked,
          enabled = enabled,
          role = Role.Checkbox,
          onValueChange = onCheckedChange,
        )
        .semantics(mergeDescendants = true) {
          contentDescription = label
          traversalIndex = 1f
        }
        .padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Checkbox(
      checked = checked,
      onCheckedChange = null,
      enabled = enabled,
    )
    Spacer(modifier = Modifier.width(6.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = if (enabled) onSurfaceColor else onSurfaceColor.copy(alpha = DISABLED_CONTENT_ALPHA),
    )
  }
}
