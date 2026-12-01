/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.v2.app.data.sync.recording

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import org.openforis.collectone.v2.app.data.datasource.local.store.LocalStore
import org.openforis.collectone.v2.app.data.datasource.local.store.LocalStoreTransaction
import org.openforis.collectone.v2.app.data.sync.OutboxRecorder

/**
 * [LocalStore] for local edits: every transaction records what it changed as fine-grained mutations
 * in the outbox, in the same transaction (`docs/technical/sync-engine.md`, "The Offline Flow").
 * Repositories keep writing domain models; at the end of each transaction, the records it touched
 * (surveys, map features, submissions, organizations, libraries) are mapped to protos and diffed
 * against their values when first touched ([MutationDiffs]), and the differences are recorded with
 * [OutboxRecorder].
 *
 * Only user edits go through this store. The sync engine writes server data to the underlying
 * [delegate] directly, so downloads aren't recorded as edits.
 */
class RecordingLocalStore(
  private val delegate: LocalStore,
  private val recorder: OutboxRecorder = OutboxRecorder(),
) : LocalStore by delegate {
  override suspend fun <R> transaction(block: suspend LocalStoreTransaction.() -> R): R {
    val open = currentCoroutineContext()[OpenRecording]
    if (open != null && open.store === this) return open.tx.block()
    return delegate.transaction {
      val tx = RecordingTransaction(this)
      val result = withContext(OpenRecording(this@RecordingLocalStore, tx)) { tx.block() }
      tx.recordChanges(recorder)
      result
    }
  }

  /** Marks the coroutine as running inside a recording transaction, so nested ones join it. */
  private class OpenRecording(val store: RecordingLocalStore, val tx: RecordingTransaction) :
    AbstractCoroutineContextElement(OpenRecording) {
    companion object Key : CoroutineContext.Key<OpenRecording>
  }
}
