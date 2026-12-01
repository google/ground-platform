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
package org.openforis.collectone.v2.web.ui.surveyeditor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Error
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.geo.io.GeoIssueSeverity
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.surveyeditor_area_issue_error
import org.openforis.collectone.v2.web.resources.surveyeditor_area_issue_warning
import org.openforis.collectone.v2.web.resources.surveyeditor_area_more_issues
import org.openforis.collectone.v2.web.ui.surveyeditor.area.text
import org.openforis.collectone.v2.web.ui.text.resolve

/** Errors first, then warnings, capped so huge files don't flood the dialog. */
@Composable
fun IssueList(issues: List<IssueLine>, max: Int = 12) {
  if (issues.isEmpty()) return
  Column(
    modifier = Modifier.heightIn(max = 400.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    issues.take(max).forEach { issue ->
      val isError = issue.severity == GeoIssueSeverity.ERROR
      Row(verticalAlignment = Alignment.Top) {
        Icon(
          if (isError) Icons.Outlined.Error else Icons.Outlined.Warning,
          contentDescription =
            stringResource(
              if (isError) Res.string.surveyeditor_area_issue_error
              else Res.string.surveyeditor_area_issue_warning
            ),
          tint =
            if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
          modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(issue.text.resolve(), style = MaterialTheme.typography.bodySmall)
      }
    }
    if (issues.size > max) {
      Text(
        pluralStringResource(
          Res.plurals.surveyeditor_area_more_issues,
          issues.size - max,
          issues.size - max,
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
