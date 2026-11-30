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
package org.openforis.collectone.v2.mobile.ui

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.openforis.collectone.v2.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.v2.app.ui.viewmodel.viewModelScopeOn

/** Transient overlay state of the mobile shell (navigation drawer and user profile panel). */
data class MobileShellUiState(
  val isDrawerOpen: Boolean = false,
  val isUserProfileOpen: Boolean = false,
)

/**
 * Owns the mobile shell's mutually exclusive overlay flags (`isDrawerOpen`, `isUserProfileOpen`).
 */
class MobileShellViewModel(dispatcher: CoroutineDispatcher = ViewModelDispatcher) :
  ViewModel(viewModelScopeOn(dispatcher)) {
  private val mutableUiState = MutableStateFlow(MobileShellUiState())
  val uiState: StateFlow<MobileShellUiState> = mutableUiState.asStateFlow()

  fun updateDrawerOpen(open: Boolean) {
    mutableUiState.update {
      it.copy(
        isDrawerOpen = open,
        isUserProfileOpen = if (open) false else it.isUserProfileOpen,
      )
    }
  }

  fun updateUserProfileOpen(open: Boolean) {
    mutableUiState.update {
      it.copy(
        isUserProfileOpen = open,
        isDrawerOpen = if (open) false else it.isDrawerOpen,
      )
    }
  }

  fun closeOverlays() {
    mutableUiState.value = MobileShellUiState()
  }
}
