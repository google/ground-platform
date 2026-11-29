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
package org.openforis.collectone.v2.app.data.repository

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.openforis.collectone.v2.app.domain.repository.NoticeRepository

/** The [NoticeRepository] of one client session, kept in memory. Messages resolve on [scope]. */
class InMemoryNoticeRepository(
  private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
) : NoticeRepository {
  private val mutableNotice = MutableStateFlow<String?>(null)
  private var resolving: Job? = null

  override val notice: StateFlow<String?> = mutableNotice.asStateFlow()

  override fun show(message: String?) {
    resolving?.cancel()
    mutableNotice.value = message
  }

  override fun showResolved(resolve: suspend () -> String) {
    resolving?.cancel()
    resolving = scope.launch { mutableNotice.value = resolve() }
  }

  override fun clear() {
    resolving?.cancel()
    mutableNotice.value = null
  }
}
