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
package org.openforis.collectone.app.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.openforis.collectone.app.data.datasource.local.store.sampleDataHolder
import org.openforis.collectone.app.ui.session.TestAppSession

/** The session's notice: which outcomes show one, and which clear it. */
class SessionNoticesTest {
  private val session = TestAppSession(sampleDataHolder())

  @Test
  fun confirmingSignOut_clearsTheNotice() {
    showANotice()

    session.viewModels.onboarding.confirmSignOut()

    assertNull(session.notices.notice.value)
  }

  @Test
  fun reset_clearsTheNoticeAndTheListSearch() {
    showANotice()
    session.searchableListActions.updateListSearchQuery("Karima")

    session.reset()

    assertNull(session.notices.notice.value)
    assertEquals("", session.viewModels.listSearch.uiState.value.query)
  }

  /** Visits a website, which shows a notice. */
  private fun showANotice() {
    session.viewModels.settings.visitWebsite("https://example.org")
    assertNotNull(session.notices.notice.value)
  }
}
