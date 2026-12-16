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
package org.openforis.collectone.app.data.datasource.local.persistence

import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.openforis.collectone.app.client.storage.JdbcSqlDriverFactory
import org.openforis.collectone.app.domain.model.debug.LocalCell
import org.openforis.collectone.proto.data.EntityRecord
import org.openforis.collectone.proto.userdata.PendingMutationRecord

/**
 * Debug mode's flag and its local database inspector over a real SQLite database (JDBC): the flag
 * survives reopening the database, and the inspector lists the tables SQLite reports, reads their
 * rows by column type, and decodes the stored messages.
 */
class LocalDatabaseInspectorTest {
  private val databaseFile = Files.createTempFile("collect-one-debug", ".db").toFile()
  private val connection = LocalDatabaseConnection(JdbcSqlDriverFactory(databaseFile))
  private val debugMode = SqlDelightDebugModeStore(connection)
  private val inspector = LocalDatabaseInspector(connection)

  @AfterTest
  fun deleteDatabase() {
    connection.closeNow()
    databaseFile.delete()
  }

  @Test
  fun debugMode_isOffInANewDatabase() {
    assertFalse(runBlocking { debugMode.load() })
  }

  @Test
  fun debugMode_survivesReopeningTheDatabase_andCanBeTurnedOff() {
    runBlocking {
      debugMode.save(true)
      connection.close()
    }
    assertTrue(runBlocking { SqlDelightDebugModeStore(connection).load() })

    runBlocking { debugMode.save(false) }

    assertFalse(runBlocking { debugMode.load() })
  }

  @Test
  fun tables_listsEveryTableWithItsRowCount() {
    runBlocking {
      connection.withDatabase { db ->
        db.outboxQueries.upsert("m1", 1, PendingMutationRecord.ADAPTER.encode(mutation("m1")))
        db.outboxQueries.upsert("m2", 2, PendingMutationRecord.ADAPTER.encode(mutation("m2")))
      }
    }

    val tables = runBlocking { inspector.tables() }.associate { it.name to it.rowCount }

    assertEquals(2, tables["outbox_mutation"])
    assertEquals(0, tables["entity_base"])
    assertTrue("debug_mode" in tables)
    assertTrue("sync_state" in tables)
  }

  @Test
  fun table_readsTextNumbersAndStoredMessages() {
    val record = mutation("m1")
    runBlocking {
      connection.withDatabase { db ->
        db.outboxQueries.upsert("m1", 7, PendingMutationRecord.ADAPTER.encode(record))
      }
    }

    val table = assertNotNull(runBlocking { inspector.table("outbox_mutation") })

    assertEquals(listOf("mutation_id", "client_seq", "record"), table.columns)
    assertEquals(1, table.rowCount)
    assertFalse(table.isTruncated)
    val row = table.rows.single()
    assertEquals(LocalCell.Text("m1"), row[0])
    assertEquals(LocalCell.Text("7"), row[1])
    val message = assertIs<LocalCell.Proto>(row[2])
    assertEquals("PendingMutationRecord", message.simpleTypeName)
    assertEquals(PendingMutationRecord.ADAPTER.encode(record).size, message.sizeBytes)
    assertTrue("mutation_id: \"m1\"" in message.text, message.text)
    assertTrue("state: STATE_RETRYING" in message.text, message.text)
  }

  @Test
  fun table_readsTheBasesOfMapFeatures() {
    runBlocking {
      connection.withDatabase { db ->
        db.serverBaseQueries.upsertEntityBase(
          "survey-1",
          "plot-1",
          EntityRecord.ADAPTER.encode(EntityRecord(entity_id = "plot-1", label = "Plot 1")),
        )
      }
    }

    val row = assertNotNull(runBlocking { inspector.table("entity_base") }).rows.single()

    assertTrue("label: \"Plot 1\"" in assertIs<LocalCell.Proto>(row[2]).text)
  }

  @Test
  fun table_ofAnUnknownName_isNull() {
    assertNull(runBlocking { inspector.table("no_such_table") })
    // A name is only ever looked up, never put into a statement as given.
    assertNull(runBlocking { inspector.table("outbox_mutation\"; DROP TABLE outbox_mutation; --") })
    assertNotNull(runBlocking { inspector.table("outbox_mutation") })
  }

  private fun mutation(id: String) =
    PendingMutationRecord(mutation_id = id, state = PendingMutationRecord.State.STATE_RETRYING)
}
