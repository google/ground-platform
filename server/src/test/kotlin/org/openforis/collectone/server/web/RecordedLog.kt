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

import java.util.concurrent.LinkedBlockingQueue
import org.slf4j.Logger
import org.slf4j.event.Level
import org.slf4j.event.SubstituteLoggingEvent
import org.slf4j.helpers.SubstituteLogger

/** A [logger] that keeps what is logged to it, at every level, for tests to read. */
class RecordedLog {
  private val events = LinkedBlockingQueue<SubstituteLoggingEvent>()

  val logger: Logger = SubstituteLogger("recorded", events, false)

  /** The messages logged so far at [level], oldest first. */
  fun messages(level: Level): List<String> = events.filter { it.level == level }.map { it.message }

  /** Every message logged so far, oldest first. */
  fun allMessages(): List<String> = events.map { it.message }
}
