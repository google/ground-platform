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
package org.openforis.collectone.v2.balloon

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import openforis.collectone.v1.data.SubmissionFieldEntryDef
import org.openforis.collectone.v2.core.forms.model.FinalizationResult
import org.openforis.collectone.v2.core.forms.ui.CompactFormRunner
import org.openforis.collectone.v2.core.forms.ui.FormVariant
import org.openforis.collectone.v2.core.forms.ui.GoogleEarthTheme
import org.openforis.collectone.v2.core.forms.ui.controls.Surface
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.core.forms.ui.isEntityReferenceStep

/**
 * Convenience overload that binds a [BalloonFormViewModel] for callers passing callback lambdas
 * directly (such as Compose UI tests). Production hosts should construct [BalloonFormViewModel]
 * directly and call the stateless [BalloonFormScreen] overload.
 */
@Composable
fun BalloonFormScreen(
  config: BalloonConfig,
  onSubmitRecord:
    suspend (
      form: BalloonFormEntry,
      result: FinalizationResult.Success,
      entries: List<SubmissionFieldEntryDef>,
      submissionId: String,
      viewerSession: BalloonViewerSession,
    ) -> BalloonSubmissionOutcome,
  authPageUrl: String = "/balloon-auth.html",
  onOpenExternalUrl: (String) -> Unit = {},
  onClaimAuthSession:
    suspend (serviceUrl: String, pkce: BalloonPkceSession) -> BalloonClaimPollResult =
    { _, _ ->
      BalloonClaimPollResult.Pending
    },
  onFetchEntityState:
    suspend (serviceUrl: String, surveyId: String, entityId: String) -> BalloonEntityLiveState? =
    { _, _, _ ->
      null
    },
  onSaveDraft:
    suspend (
      serviceUrl: String,
      surveyId: String,
      entityId: String,
      formId: String,
      recordBase64: String,
    ) -> Unit =
    { _, _, _, _, _ ->
    },
  embeddedInBalloon: Boolean = false,
  onCopyText: (String) -> Boolean = { false },
  darkTheme: Boolean = false,
) {
  @Suppress("UNUSED_VARIABLE") val unusedEmbedded = embeddedInBalloon
  val client = remember {
    CallbackBalloonClient(
      onSubmitRecord = onSubmitRecord,
      onClaimAuthSession = onClaimAuthSession,
      onFetchEntityState = onFetchEntityState,
      onSaveDraft = onSaveDraft,
    )
  }
  client.onSubmitRecord = onSubmitRecord
  client.onClaimAuthSession = onClaimAuthSession
  client.onFetchEntityState = onFetchEntityState
  client.onSaveDraft = onSaveDraft

  val viewModel = remember {
    BalloonFormViewModel(initialConfig = config, client = client, authPageUrl = authPageUrl)
  }
  viewModel.authPageUrl = authPageUrl
  LaunchedEffect(config) { viewModel.updateConfig(config) }
  DisposableEffect(viewModel) { onDispose { viewModel.dispose() } }

  val uiState by viewModel.uiState.collectAsState()
  BalloonFormScreen(
    uiState = uiState,
    actions = viewModel,
    effects = viewModel.effects,
    onOpenExternalUrl = onOpenExternalUrl,
    onCopyText = onCopyText,
    darkTheme = darkTheme,
  )
}

/**
 * Passive, declarative Compose Multiplatform UI rendered inside a KML placemark balloon `<iframe>`.
 *
 * Observes immutable [uiState] from [BalloonFormViewModel] and dispatches user intents through
 * [actions], hosting Collect One's shared [CompactFormRunner] inside [GoogleEarthTheme].
 */
@Composable
fun BalloonFormScreen(
  uiState: BalloonFormUiState,
  actions: BalloonFormActions,
  effects: Flow<BalloonFormEffect> = emptyFlow(),
  onOpenExternalUrl: (String) -> Unit = {},
  onCopyText: (String) -> Boolean = { false },
  darkTheme: Boolean = false,
) {
  val latestOpenExternalUrl by rememberUpdatedState(onOpenExternalUrl)
  LaunchedEffect(effects) {
    effects.collect { effect ->
      when (effect) {
        is BalloonFormEffect.OpenExternalUrl -> latestOpenExternalUrl(effect.url)
      }
    }
  }

  GoogleEarthTheme(darkTheme = darkTheme) {
    Surface(
      modifier = Modifier.fillMaxSize(),
      color = MaterialTheme.colorScheme.surface,
      contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        val activeForm = uiState.activeForm
        if (uiState.showFormHeader && activeForm != null) {
          BalloonSelectedFormHeader(
            activeForm = activeForm,
            onBackToChooser = { actions.backToFormChooser() },
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        if (uiState.isBusy) {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
          if (uiState.isSubmitting) {
            Text(
              text = "Syncing submission to Collect One…",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
          }
        }

        val completedSnapshot = uiState.completedSubmission
        val pendingAuthSnapshot = uiState.pendingAuth
        val failedSnapshot = uiState.failedSubmission
        when {
          uiState.forms.isEmpty() -> {
            BalloonNoFormsAvailableCard(
              config = uiState.config,
              modifier = Modifier.weight(1f).fillMaxWidth(),
            )
          }
          activeForm == null -> {
            BalloonFormChooser(
              config = uiState.config,
              forms = uiState.forms,
              onSelectForm = { index -> actions.selectForm(index) },
              modifier = Modifier.weight(1f).fillMaxWidth(),
            )
          }
          completedSnapshot != null -> {
            BalloonSubmissionReceipt(
              config = uiState.config,
              submission = completedSnapshot,
              onCopyJson = onCopyText,
              onStartAnother = { actions.startAnotherEntry() },
              modifier = Modifier.weight(1f).fillMaxWidth(),
            )
          }
          pendingAuthSnapshot != null -> {
            BalloonAuthHandoffCard(
              config = uiState.config,
              pending = pendingAuthSnapshot,
              onOpenSignIn = { actions.openSignIn() },
              onCancel = { actions.cancelPendingAuth() },
              modifier = Modifier.weight(1f).fillMaxWidth(),
            )
          }
          failedSnapshot != null -> {
            BalloonUploadErrorCard(
              config = uiState.config,
              failed = failedSnapshot,
              isSubmitting = uiState.isSubmitting,
              onRetry = { actions.retrySubmission() },
              onSwitchAccount = { actions.switchAccount() },
              onBackToForm = { actions.backToFormFromError() },
              modifier = Modifier.weight(1f).fillMaxWidth(),
            )
          }
          else -> {
            val activeController = uiState.formController ?: return@Column
            Column(
              modifier =
                Modifier.weight(1f)
                  .fillMaxWidth()
                  .verticalScroll(rememberScrollState())
                  .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
              if (uiState.showDraftRestoredBanner && uiState.restoredDraftFormId == activeForm.id) {
                BalloonDraftRestoredBanner(onDiscardDraft = { actions.discardRestoredDraft() })
                Spacer(Modifier.height(8.dp))
              }
              key(
                uiState.config.surveyId,
                uiState.config.entityId,
                activeForm.id,
                uiState.sessionGeneration,
              ) {
                CompactFormRunner(
                  controller = activeController,
                  showHeader = false,
                  variant = FormVariant.GOOGLE_EARTH,
                  questionFilter = { step -> !isEntityReferenceStep(step) },
                  onSubmitted = { result -> actions.submitForm(result) },
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun BalloonDraftRestoredBanner(
  onDiscardDraft: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    modifier = modifier.fillMaxWidth().testTag("balloon_draft_restored_banner"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "In-progress draft restored",
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        modifier = Modifier.weight(1f),
      )
      TextButton(
        onClick = onDiscardDraft,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        modifier = Modifier.testTag("balloon_discard_draft_button"),
      ) {
        Text(
          text = "Discard",
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        )
      }
    }
  }
}
