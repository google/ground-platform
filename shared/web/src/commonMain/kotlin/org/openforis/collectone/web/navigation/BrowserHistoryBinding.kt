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
package org.openforis.collectone.web.navigation

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * Keeps the browser's [history] and the [navigator]'s back stack in step:
 * - Every page change writes the new page's URL ([WebUrls.pathOf]), adding a history entry, or
 *   replacing the current one when the page was replaced or updated in place.
 * - Each history entry stores the whole back stack, so the browser's Back and Forward buttons, and
 *   reloading the page, restore it.
 *
 * Moves through the history are applied one page change at a time: the next one waits until the
 * page being left is gone ([WebNavigator.awaitSettled]) and then restores the entry the browser is
 * on by then, skipping any it passed through meanwhile. Starting a page change while the previous
 * one is still replacing its page (Back and Forward in quick succession) could leave two copies of
 * a page on screen and in the accessibility tree.
 */
class BrowserHistoryBinding(
  private val history: BrowserHistory,
  private val navigator: WebNavigator,
) {
  /**
   * Binds until cancelled. With [keepInitialUrl], the URL stays as it is until the first page
   * change (an invitation link stays in the address bar until it's redeemed). [onLinkOpened]
   * receives the links the user opens by editing the URL's hash (invitations and earlier console
   * URLs).
   */
  suspend fun bind(keepInitialUrl: Boolean = false, onLinkOpened: (WebLink) -> Unit) =
    coroutineScope {
      launch {
        history.pops
          .onEach { receivedPops++ }
          // Only the entry the browser ends up on matters.
          .conflate()
          .collect {
            val pop = receivedPops
            navigator.awaitSettled()
            // The browser's current entry, which may be a later one than this event's.
            val routes = decodeBackStack(history.state)
            if (routes != null) {
              navigator.restore(routes)
            } else {
              onLinkOpened(WebUrls.parse(history.path, history.hash))
            }
            restoredPops = pop
          }
      }
      var skipNextWrite = keepInitialUrl
      navigator.backStackChanges.collect { routes ->
        if (skipNextWrite || restoredPops != receivedPops) {
          // The initial URL stays, or the browser has moved to another entry that is about to be
          // restored: writing this back stack now would overwrite that entry's own.
          skipNextWrite = false
          navigator.takeReplacesHistoryEntry()
        } else {
          write(routes)
        }
      }
    }

  /** How many moves through the history the browser reported, and how many were restored. */
  private var receivedPops = 0
  private var restoredPops = 0

  /**
   * Synchronizes [routes] to [history], replacing the current history entry on initial load,
   * in-place route updates, or duplicate states, and pushing a new entry on page transitions.
   */
  private fun write(routes: List<WebRoute>) {
    val state = encodeBackStack(routes)
    val path = WebUrls.pathOf(routes.last())
    val replace =
      navigator.takeReplacesHistoryEntry() || history.state == null || history.state == state
    if (replace) history.replace(path, state) else history.push(path, state)
  }

  companion object {
    /**
     * The back stack to open first: the one stored with the current history entry when the page is
     * reloaded, or else the page [link] names alone (the surveys list for any other link).
     */
    fun initialBackStack(history: BrowserHistory, link: WebLink): List<WebRoute> {
      val route = (link as? WebLink.Page)?.route ?: SurveysRoute
      val stored = decodeBackStack(history.state)
      return if (stored != null && stored.last() == route) stored else listOf(route)
    }

    /** The history state of [routes]: one URL path per line. */
    internal fun encodeBackStack(routes: List<WebRoute>): String =
      routes.joinToString("\n", transform = WebUrls::pathOf)

    /** The back stack in a history [state], or `null` when it holds none. */
    internal fun decodeBackStack(state: String?): List<WebRoute>? =
      state
        ?.lines()
        ?.map { (WebUrls.parse(it) as? WebLink.Page)?.route ?: return null }
        ?.takeIf { it.isNotEmpty() }
  }
}
