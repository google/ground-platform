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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.server.web.BalloonDraftStore.Companion.DRAFT_TTL_MILLIS
import org.openforis.collectone.server.web.BalloonDraftStore.Companion.MAX_DRAFTS
import org.openforis.collectone.server.web.BalloonDraftStore.Companion.MAX_DRAFTS_PER_USER

/** [BalloonDraftStore]: drafts are kept per user, within its size, expiry, and count limits. */
class BalloonDraftStoreTest {
  private var now = 1_000L
  private val store = BalloonDraftStore { now }

  private fun save(userId: String, entityId: String, record: String = "ZHJhZnQ"): Boolean {
    now += 1
    return store.saveDraft(userId, SURVEY, entityId, "form-1", record)
  }

  private fun draft(userId: String, entityId: String) = store.getDraft(userId, SURVEY, entityId)

  /** How many of [userId]'s drafts for entities `e0` to `e<count - 1>` the store still holds. */
  private fun held(userId: String, count: Int = MAX_DRAFTS_PER_USER): Int =
    (0 until count).count { draft(userId, "e$it") != null }

  /** Fills the store with other users' drafts, [perUser] each. */
  private fun fill(perUser: Int): List<String> {
    val users = (0 until MAX_DRAFTS / perUser).map { "user-$it" }
    for (user in users) repeat(perUser) { check(save(user, "e$it")) }
    return users
  }

  @Test
  fun draftsOfDifferentUsersForTheSameEntity_areSeparate() {
    assertTrue(save("alice", "e1", "YWxpY2U"))
    assertNull(draft("bob", "e1"))
    assertTrue(save("bob", "e1", "Ym9i"))

    assertEquals("YWxpY2U", draft("alice", "e1")?.recordBase64)
    assertEquals("Ym9i", draft("bob", "e1")?.recordBase64)
  }

  @Test
  fun clearingOrSavingABlankDraft_removesOnlyTheUsersOwn() {
    save("alice", "e1")
    save("bob", "e1")

    store.clearDraft("bob", SURVEY, "e1")
    assertNotNull(draft("alice", "e1"))
    assertNull(draft("bob", "e1"))

    save("bob", "e2")
    assertTrue(save("alice", "e2", record = ""))
    assertNotNull(draft("bob", "e2"))
  }

  @Test
  fun aDraftNeedsAUserAndFitsTheSizeLimits() {
    assertFalse(save("", "e1"))
    assertFalse(save("u".repeat(129), "e1"))
    assertFalse(save("alice", "e".repeat(129)))
    assertFalse(save("alice", "e1", record = "A".repeat(262_145)))
    assertTrue(save("alice", "e1", record = "A".repeat(262_144)))
    assertNull(draft("", "e1"))
  }

  @Test
  fun aDraftExpires() {
    save("alice", "e1")
    now += DRAFT_TTL_MILLIS - 1
    assertNotNull(draft("alice", "e1"))
    now += 1
    assertNull(draft("alice", "e1"))
  }

  @Test
  fun aUserAtItsLimit_replacesItsOwnOldestDraft() {
    save("bob", "kept")
    repeat(MAX_DRAFTS_PER_USER) { save("alice", "e$it") }

    assertTrue(save("alice", "one-more"))

    assertNull(draft("alice", "e0"))
    assertNotNull(draft("alice", "e1"))
    assertNotNull(draft("alice", "one-more"))
    assertNotNull(draft("bob", "kept"))
  }

  @Test
  fun whenTheStoreIsFull_oneUserDisplacesAtMostItsOwnLimitOfOtherUsersDrafts() {
    val others = fill(perUser = MAX_DRAFTS_PER_USER)

    repeat(10 * MAX_DRAFTS) { assertTrue(save("mallory", "m$it")) }

    val remaining = others.sumOf { held(it) }
    assertTrue(remaining >= MAX_DRAFTS - MAX_DRAFTS_PER_USER, "others keep $remaining drafts")
    assertTrue(others.all { held(it) >= MAX_DRAFTS_PER_USER - 1 }, "no user loses more than one")
  }

  @Test
  fun whenTheStoreIsFull_aUserHoldingAsManyDraftsAsAnyOther_replacesOnlyItsOwn() {
    val others = fill(perUser = 1)
    // One user leaves, then a new one arrives and keeps saving.
    store.clearDraft(others.first(), SURVEY, "e0")
    val stayed = others.drop(1)

    repeat(10 * MAX_DRAFTS) { assertTrue(save("mallory", "m$it")) }

    assertEquals(stayed.size, stayed.sumOf { held(it, count = 1) })
  }

  @Test
  fun whenTheStoreIsFull_aNewUsersDraftReplacesTheOldestOfTheUserHoldingTheMost() {
    repeat(MAX_DRAFTS_PER_USER) { save("heavy", "e$it") }
    val light = (0 until MAX_DRAFTS - MAX_DRAFTS_PER_USER).map { "light-$it" }
    for (user in light) save(user, "e0")

    assertTrue(save("newcomer", "e0"))

    assertNull(draft("heavy", "e0"))
    assertEquals(MAX_DRAFTS_PER_USER - 1, held("heavy"))
    assertTrue(light.all { draft(it, "e0") != null })
    assertNotNull(draft("newcomer", "e0"))
  }

  private companion object {
    const val SURVEY = "survey-1"
  }
}
