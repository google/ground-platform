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
package org.openforis.collectone.server.web

/** Ephemeral in-progress form draft for a map entity inside a Google Earth KML balloon. */
data class StoredBalloonDraft(
  val formId: String,
  val recordBase64: String,
  val updatedAtMillis: Long,
  val expiresAtMillis: Long,
)

/**
 * In-memory draft store for sandboxed Google Earth KML balloon iframes (`Origin: null`,
 * `credentialless`), where browser `localStorage` and `sessionStorage` are blocked or wiped across
 * `<NetworkLink>` refreshes.
 *
 * Drafts belong to the signed-in user who saved them: each is keyed by that user's ID as well as
 * the survey and entity, so no user reads, replaces, or clears another's.
 *
 * It holds at most [MAX_DRAFTS] drafts, each up to [MAX_DRAFT_BASE64_LENGTH] characters (about 64
 * MB in all), and at most [MAX_DRAFTS_PER_USER] per user. A user at that limit replaces its own
 * oldest draft. When the store is full, a new draft replaces the oldest draft of the user holding
 * the most (the saving user itself, if it is among them), so one user displaces at most
 * [MAX_DRAFTS_PER_USER] drafts of other users, and only ever from users holding more than it.
 */
class BalloonDraftStore(private val clockMillis: () -> Long = System::currentTimeMillis) {
  private data class DraftKey(val userId: String, val surveyId: String, val entityId: String)

  private val lock = Any()
  private val drafts = HashMap<DraftKey, StoredBalloonDraft>()

  /**
   * Saves [userId]'s draft for the entity, or clears it when [recordBase64] is blank. Returns false
   * for an ID or draft that is missing or too long.
   */
  fun saveDraft(
    userId: String,
    surveyId: String,
    entityId: String,
    formId: String,
    recordBase64: String,
  ): Boolean {
    val key = keyOf(userId, surveyId, entityId) ?: return false
    val cleanFormId = formId.trim()
    val cleanRecord = recordBase64.trim()
    return when {
      cleanRecord.isEmpty() -> {
        synchronized(lock) { drafts.remove(key) }
        true
      }
      !isValidId(cleanFormId) || cleanRecord.length > MAX_DRAFT_BASE64_LENGTH -> false
      else -> {
        synchronized(lock) { storeDraft(key, cleanFormId, cleanRecord) }
        true
      }
    }
  }

  /** [userId]'s unexpired draft for the entity, if any. */
  fun getDraft(userId: String, surveyId: String, entityId: String): StoredBalloonDraft? {
    val key = keyOf(userId, surveyId, entityId) ?: return null
    return synchronized(lock) {
      evictExpired(clockMillis())
      drafts[key]
    }
  }

  /** Clears [userId]'s draft for the entity. */
  fun clearDraft(userId: String, surveyId: String, entityId: String) {
    val key = keyOf(userId, surveyId, entityId) ?: return
    synchronized(lock) { drafts.remove(key) }
  }

  private fun keyOf(userId: String, surveyId: String, entityId: String): DraftKey? {
    val key = DraftKey(userId.trim(), surveyId.trim(), entityId.trim())
    return key.takeIf { isValidId(it.userId) && isValidId(it.surveyId) && isValidId(it.entityId) }
  }

  private fun isValidId(value: String): Boolean =
    value.isNotEmpty() && value.length <= MAX_ID_LENGTH

  private fun storeDraft(key: DraftKey, formId: String, recordBase64: String) {
    val now = clockMillis()
    evictExpired(now)
    if (key !in drafts) makeRoomFor(key.userId)
    drafts[key] =
      StoredBalloonDraft(
        formId = formId,
        recordBase64 = recordBase64,
        updatedAtMillis = now,
        expiresAtMillis = now + DRAFT_TTL_MILLIS,
      )
  }

  /** Removes a draft, if needed, so [userId] can add one within the limits. */
  private fun makeRoomFor(userId: String) {
    val countsByUser = drafts.keys.groupingBy { it.userId }.eachCount()
    val ownCount = countsByUser[userId] ?: 0
    val mostHeld = countsByUser.values.maxOrNull() ?: 0
    val evictFrom =
      when {
        ownCount >= MAX_DRAFTS_PER_USER -> userId
        drafts.size < MAX_DRAFTS -> return
        ownCount == mostHeld -> userId
        else -> countsByUser.filterValues { it == mostHeld }.keys.minByOrNull(::oldestDraftOf)
      }
    drafts.entries
      .filter { it.key.userId == evictFrom }
      .minByOrNull { it.value.updatedAtMillis }
      ?.let { drafts.remove(it.key) }
  }

  private fun oldestDraftOf(userId: String): Long =
    drafts.entries.filter { it.key.userId == userId }.minOfOrNull { it.value.updatedAtMillis }
      ?: Long.MAX_VALUE

  private fun evictExpired(now: Long) {
    drafts.entries.removeIf { (_, v) -> v.expiresAtMillis <= now }
  }

  companion object {
    const val DRAFT_TTL_MILLIS: Long = 2 * 60 * 60 * 1000L

    /** The most drafts the store holds, across all users. */
    const val MAX_DRAFTS = 256

    /** The most drafts one user holds. */
    const val MAX_DRAFTS_PER_USER = 8
    private const val MAX_ID_LENGTH = 128
    private const val MAX_DRAFT_BASE64_LENGTH = 262_144
  }
}
