/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.v2.web.destinations

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.web.domain.model.ImpactFormat
import org.openforis.collectone.v2.web.navigation.ImpactRoute
import org.openforis.collectone.v2.web.navigation.SurveysRoute
import org.openforis.collectone.v2.web.navigation.WebPageNavigation
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.wizard_impact_back_to_surveys
import org.openforis.collectone.v2.web.resources.wizard_impact_choose_organizations
import org.openforis.collectone.v2.web.resources.wizard_impact_page_title
import org.openforis.collectone.v2.web.resources.wizard_impact_published_by_followed
import org.openforis.collectone.v2.web.ui.WebAppState
import org.openforis.collectone.v2.web.ui.common.WebHeaderButton
import org.openforis.collectone.v2.web.ui.common.WebHeaderContext
import org.openforis.collectone.v2.web.ui.common.WebHeaderSupportingText
import org.openforis.collectone.v2.web.ui.dashboard.ImpactMessageSnackbar
import org.openforis.collectone.v2.web.ui.impact.ImpactDashboardFocus
import org.openforis.collectone.v2.web.ui.impact.ImpactDashboardPage
import org.openforis.collectone.v2.web.ui.impact.ImpactViewModel
import org.openforis.collectone.v2.web.ui.organization.OrganizationViewModel
import org.openforis.collectone.v2.web.ui.sessionViewModel

// Destinations of the web console's NavHost (see WebConsoleNavHost.kt): each gets its page's
// ViewModels from Koin (the ones several pages share with [sessionViewModel]) and the session's
// state from [WebAppState], renders the stateless page, and asks [WebPageNavigation] for page
// changes, so the rest of the console never sees ViewModels, [WebAppState], or the navigation
// library.

/**
 * Destination of the [ImpactDashboardPage]: reads its state from [web] and sends its intents back.
 * The organization it focuses on is part of its URL.
 */
@Composable
internal fun ImpactDashboardDestination(
  web: WebAppState,
  navigation: WebPageNavigation,
  onSignOut: () -> Unit,
) {
  val impact = sessionViewModel<ImpactViewModel>()
  val organization = sessionViewModel<OrganizationViewModel>()
  val uiState by impact.uiState.collectAsState()
  val dashboardState by web.viewModels.dashboard.uiState.collectAsState()
  Box(modifier = Modifier.fillMaxSize()) {
    ImpactDashboardPage(
      uiState = uiState,
      actions = impact,
      sidePanelWidthDp = dashboardState.layout.sidePanelWidthDp,
      onSidePanelWidthChange = web.viewModels.dashboard::updateSidePanelWidth,
      onFocus = { focus ->
        impact.focusDashboard(focus)
        navigation.update(
          ImpactRoute((focus as? ImpactDashboardFocus.OrganizationFocus)?.organizationId)
        )
      },
      onOpenOrganization = organization::openOrganization,
      header = { onChooseOrganizations ->
        WebConsoleHeader(
          web = web,
          navigation = navigation,
          onSignOut = onSignOut,
          showSaveStatus = false,
          navigationIcon = {
            IconButton(onClick = { navigation.returnTo(SurveysRoute) }) {
              Icon(
                Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(Res.string.wizard_impact_back_to_surveys),
              )
            }
          },
          context = {
            WebHeaderContext(title = stringResource(Res.string.wizard_impact_page_title)) {
              val followed = uiState.dashboard.selected.size
              WebHeaderSupportingText(
                pluralStringResource(
                  Res.plurals.wizard_impact_published_by_followed,
                  followed,
                  ImpactFormat.count(followed.toLong()),
                )
              )
            }
          },
          actions = {
            WebHeaderButton(
              text = stringResource(Res.string.wizard_impact_choose_organizations),
              icon = Icons.Outlined.Tune,
              onClick = onChooseOrganizations,
              tonal = true,
            )
          },
        )
      },
    )
    ImpactMessageSnackbar(
      message = uiState.message,
      onDismiss = impact::dismissMessage,
      modifier = Modifier.align(Alignment.BottomCenter),
    )
  }
}
