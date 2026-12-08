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
package org.openforis.collectone.balloon

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.openforis.collectone.ui.choice.ChoiceColorPillsRow
import org.openforis.collectone.ui.choice.ChoiceImageRegistry
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.OutlinedButton
import org.openforis.collectone.ui.controls.OutlinedCard
import org.openforis.collectone.ui.controls.Surface

@Composable
internal fun BalloonSubmissionReceipt(
  config: BalloonConfig,
  submission: CompletedBalloonSubmission,
  onCopyJson: (String) -> Boolean,
  onStartAnother: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var copied by remember(submission) { mutableStateOf(false) }
  val outcome = submission.outcome

  Column(
    modifier =
      modifier.verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    ReceiptConfirmationBanner(config = config, submission = submission, outcome = outcome)
    ReceiptResponsesCard(submission = submission)
    ReceiptActionsRow(
      copied = copied,
      onCopyClick = {
        onCopyJson(submission.summaryJson)
        copied = true
      },
      onStartAnother = onStartAnother,
    )
    Spacer(Modifier.height(4.dp))
  }
}

@Composable
private fun ReceiptConfirmationBanner(
  config: BalloonConfig,
  submission: CompletedBalloonSubmission,
  outcome: BalloonSubmissionOutcome.SyncedToServer,
) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.primaryContainer,
    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(10.dp),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.CloudDone,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "Submitted to Collect One",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        )
        Text(
          text =
            buildString {
              val target =
                if (config.entityName.isNotBlank()) " for ${config.entityName}"
                else " to Collect One Cloud"
              val actor =
                if (outcome.collectorEmail.isNotBlank()) " as ${outcome.collectorEmail}" else ""
              append("Saved ${submission.formTitle}$target$actor.")
            },
          style = MaterialTheme.typography.bodySmall,
        )
      }
    }
  }
}

@Composable
private fun ReceiptResponsesCard(submission: CompletedBalloonSubmission) {
  OutlinedCard(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = "Captured responses (${submission.entries.size})",
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary,
      )
      if (submission.entries.isEmpty()) {
        Text(
          text = "No optional answers entered.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        submission.entries.forEach { entry ->
          val coloredAnswers =
            remember(entry.question_name, entry.answer_value, submission.formDef) {
              ChoiceImageRegistry.resolveChoiceAnswerColors(
                questionName = entry.question_name,
                answerValue = entry.answer_value,
                formDefs = listOf(submission.formDef),
              )
            }
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = entry.question_label,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (coloredAnswers.isNotEmpty()) {
              ChoiceColorPillsRow(items = coloredAnswers, compact = true)
            } else {
              Text(
                text = entry.answer_value,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ReceiptActionsRow(
  copied: Boolean,
  onCopyClick: () -> Unit,
  onStartAnother: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    OutlinedButton(
      onClick = onCopyClick,
      modifier = Modifier.weight(1f).heightIn(min = 32.dp),
      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.ContentCopy,
        contentDescription = null,
        modifier = Modifier.size(14.dp),
      )
      Spacer(Modifier.width(5.dp))
      Text(if (copied) "Copied JSON" else "Copy JSON")
    }
    Button(
      onClick = onStartAnother,
      modifier = Modifier.weight(1f).heightIn(min = 32.dp),
      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.Refresh,
        contentDescription = null,
        modifier = Modifier.size(14.dp),
      )
      Spacer(Modifier.width(5.dp))
      Text("New entry")
    }
  }
}
