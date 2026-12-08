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
package org.openforis.collectone.app.domain.model

/**
 * How many upload transactions are [uploading] (pending or in progress), [synced] (uploaded), and
 * [failed], as the upload status button and popover summarize them.
 *
 * Mutations that belong to the same submission transaction (sharing a non-blank
 * [MutationLogItem.submissionId], such as mutating a submission and its related entity together)
 * count as ONE upload transaction rather than separate uploads.
 */
data class UploadStatusCounts(val uploading: Int = 0, val synced: Int = 0, val failed: Int = 0) {
  /** Number of transactions not yet uploaded ([uploading] + [failed]). */
  val pending: Int
    get() = uploading + failed

  companion object {
    /** Counts the upload transactions in [mutations] by their live upload state. */
    fun fromMutations(mutations: Iterable<MutationLogItem>): UploadStatusCounts {
      val transactions = LinkedHashMap<String, MutableList<MutationLogItem>>()
      for (item in mutations) {
        val key =
          item.submissionId?.takeIf { it.isNotBlank() }?.let { "sub:$it" } ?: "mut:${item.id}"
        transactions.getOrPut(key) { mutableListOf() }.add(item)
      }
      var uploading = 0
      var synced = 0
      var failed = 0
      for (group in transactions.values) {
        when {
          group.any { it.state == MutationSyncState.FAILED } -> failed++
          group.any { it.isOutbox } -> uploading++
          else -> synced++
        }
      }
      return UploadStatusCounts(uploading = uploading, synced = synced, failed = failed)
    }

    /** Counts the records whose upload states are [syncStatuses]. */
    fun of(syncStatuses: Iterable<SyncStatus>): UploadStatusCounts {
      val counts = syncStatuses.groupingBy { it }.eachCount()
      return UploadStatusCounts(
        uploading = counts[SyncStatus.UPLOADING] ?: 0,
        synced = counts[SyncStatus.SYNCED] ?: 0,
        failed = counts[SyncStatus.FAILED] ?: 0,
      )
    }
  }
}
