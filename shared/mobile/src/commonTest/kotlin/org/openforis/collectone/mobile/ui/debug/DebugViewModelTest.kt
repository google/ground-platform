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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.openforis.collectone.app.domain.model.debug.LocalCell
import org.openforis.collectone.app.domain.model.debug.LocalTableContents
import org.openforis.collectone.app.domain.model.debug.LocalTableSummary
import org.openforis.collectone.app.domain.repository.DebugRepository

class DebugViewModelTest {
  private val message =
    LocalCell.Proto("openforis.collectone.v1.data.EntityRecord", sizeBytes = 12) {
      "entity_id: \"plot-1\"\nrevision: 3\n"
    }

  /** A repository with one table, `entity_base`, of one row holding [message]. */
  private class FakeDebugRepository(private val message: LocalCell.Proto) : DebugRepository {
    val debugMode = MutableStateFlow(false)

    override fun observeDebugMode(): Flow<Boolean> = debugMode

    override suspend fun setDebugMode(enabled: Boolean) {
      debugMode.value = enabled
    }

    override suspend fun localTables() = listOf(LocalTableSummary("entity_base", rowCount = 1))

    override suspend fun localTable(name: String) =
      if (name == "entity_base") {
        LocalTableContents(
          name = name,
          columns = listOf("entity_id", "record"),
          rows = listOf(listOf(LocalCell.Text("plot-1"), message)),
          rowCount = 1,
        )
      } else {
        null
      }
  }

  private val repository = FakeDebugRepository(message)

  // Unconfined everywhere, so every intent has taken effect when it returns.
  private val viewModel =
    DebugViewModel(
      repository,
      dispatcher = Dispatchers.Unconfined,
      formattingDispatcher = Dispatchers.Unconfined,
    )

  @Test
  fun debugMode_isOffUntilTheVersionIsTappedTenTimes() {
    repeat(DEBUG_MODE_VERSION_TAPS - 1) { viewModel.tapVersion() }
    assertFalse(viewModel.isDebugMode.value)

    viewModel.tapVersion()

    assertTrue(viewModel.isDebugMode.value)
    assertTrue(repository.debugMode.value)
  }

  @Test
  fun turningDebugModeOff_takesTenMoreTapsToTurnItOnAgain() {
    repeat(DEBUG_MODE_VERSION_TAPS) { viewModel.tapVersion() }

    viewModel.setDebugMode(false)
    repeat(DEBUG_MODE_VERSION_TAPS - 1) { viewModel.tapVersion() }

    assertFalse(viewModel.isDebugMode.value)
  }

  @Test
  fun debugModeLeftOn_isOnWithoutTapping() {
    repository.debugMode.value = true

    assertTrue(viewModel.isDebugMode.value)
  }

  @Test
  fun theInspector_showsTheTables_thenATablesRows_thenAMessage() {
    viewModel.showTables()
    assertEquals(listOf("entity_base"), viewModel.database.value.tables.map { it.name })
    assertFalse(viewModel.database.value.isLoading)

    viewModel.openTable("entity_base")
    assertEquals(listOf("entity_id", "record"), viewModel.database.value.table?.columns)

    viewModel.openMessage(message)
    assertEquals(
      StoredMessageUiState("EntityRecord", listOf("entity_id: \"plot-1\"", "revision: 3")),
      viewModel.database.value.message,
    )
  }

  @Test
  fun back_stepsFromTheMessageToItsTable_thenToTheTables_thenLeaves() {
    viewModel.showTables()
    viewModel.openTable("entity_base")
    viewModel.openMessage(message)

    assertTrue(viewModel.back())
    assertNull(viewModel.database.value.message)
    assertEquals("entity_base", viewModel.database.value.table?.name)

    assertTrue(viewModel.back())
    assertNull(viewModel.database.value.table)

    assertFalse(viewModel.back())
  }
}
