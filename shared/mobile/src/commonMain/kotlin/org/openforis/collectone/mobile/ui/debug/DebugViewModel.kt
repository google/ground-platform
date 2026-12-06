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
package org.openforis.collectone.mobile.ui.debug

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.openforis.collectone.app.domain.model.debug.LocalCell
import org.openforis.collectone.app.domain.model.debug.LocalTableContents
import org.openforis.collectone.app.domain.model.debug.LocalTableSummary
import org.openforis.collectone.app.domain.repository.DebugRepository
import org.openforis.collectone.app.ui.viewmodel.ViewModelDispatcher
import org.openforis.collectone.app.ui.viewmodel.viewModelScopeOn

/** How many taps on the About screen's version turn debug mode on. */
const val DEBUG_MODE_VERSION_TAPS = 10

/**
 * Screen state of the local database inspector, which shows one of three levels: the [tables], the
 * rows of the open [table], or the open [message] of one of its rows.
 *
 * @property isLoading whether the tables, a table's rows, or a message's text are being read.
 */
data class LocalDatabaseUiState(
  val tables: List<LocalTableSummary> = emptyList(),
  val isLoading: Boolean = true,
  val table: LocalTableContents? = null,
  val message: StoredMessageUiState? = null,
)

/**
 * A stored Protocol Buffer message open in the viewer: the name of its type without the package
 * ([typeName]) and its Protocol Buffer Text Format, line by line.
 */
data class StoredMessageUiState(val typeName: String, val lines: List<String>)

/** User intents of debug mode and its local database inspector. Implemented by [DebugViewModel]. */
interface DebugActions {
  /** A tap on the About screen's version; the [DEBUG_MODE_VERSION_TAPS]th turns debug mode on. */
  fun tapVersion()

  fun setDebugMode(enabled: Boolean)

  /** Reads the tables of the local database again and shows them. */
  fun showTables()

  /** Shows the rows of the table [name]. */
  fun openTable(name: String)

  /** Shows the stored message [cell] in the viewer. */
  fun openMessage(cell: LocalCell.Proto)

  /**
   * Steps back one level: from a message to its table, or from a table to the tables. Returns false
   * when the tables are showing, where Back leaves the inspector.
   */
  fun back(): Boolean
}

/**
 * ViewModel of the mobile app's hidden debug mode: whether it is on ([isDebugMode], kept between
 * launches by [DebugRepository]), and the local database inspector it unlocks ([database]).
 */
class DebugViewModel(
  private val debugRepository: DebugRepository,
  dispatcher: CoroutineDispatcher = ViewModelDispatcher,
  /** Where the text of stored messages, which can be large, is worked out. */
  private val formattingDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel(viewModelScopeOn(dispatcher)), DebugActions {
  val isDebugMode: StateFlow<Boolean> =
    debugRepository.observeDebugMode().stateIn(viewModelScope, SharingStarted.Eagerly, false)

  private val _database = MutableStateFlow(LocalDatabaseUiState())
  val database: StateFlow<LocalDatabaseUiState> = _database.asStateFlow()

  /** Taps on the version so far, while debug mode is off. */
  private var versionTaps = 0

  override fun tapVersion() {
    if (isDebugMode.value) return
    versionTaps++
    if (versionTaps >= DEBUG_MODE_VERSION_TAPS) {
      versionTaps = 0
      setDebugMode(true)
    }
  }

  override fun setDebugMode(enabled: Boolean) {
    viewModelScope.launch { debugRepository.setDebugMode(enabled) }
  }

  override fun showTables() {
    _database.update { it.copy(isLoading = true, table = null, message = null) }
    viewModelScope.launch {
      val tables = debugRepository.localTables()
      _database.update { it.copy(tables = tables, isLoading = false) }
    }
  }

  override fun openTable(name: String) {
    _database.update { it.copy(isLoading = true) }
    viewModelScope.launch {
      val table = debugRepository.localTable(name)
      _database.update { it.copy(table = table, message = null, isLoading = false) }
    }
  }

  override fun openMessage(cell: LocalCell.Proto) {
    _database.update { it.copy(isLoading = true) }
    viewModelScope.launch {
      val lines = withContext(formattingDispatcher) { cell.text.trimEnd().lines() }
      _database.update {
        it.copy(message = StoredMessageUiState(cell.simpleTypeName, lines), isLoading = false)
      }
    }
  }

  override fun back(): Boolean {
    val state = _database.value
    when {
      state.message != null -> _database.update { it.copy(message = null) }
      state.table != null -> showTables()
      else -> return false
    }
    return true
  }
}
