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
package org.openforis.collectone.core.model

import org.openforis.collectone.proto.data.EntityMutation

/**
 * The rule for the keys of an entity's custom `properties`, shared by the clients that write them
 * and the server that checks them.
 *
 * A key is an XForms-safe name: it starts with a letter or `_` and contains only letters, digits,
 * `_`, `.`, and `-`. [GEOMETRY] is not a custom property: it is the reserved name under which forms
 * read and save an entity's geometry, which is stored in the entity's geometry field.
 */
public object EntityPropertyKeys {
  /** Reserved name of an entity's geometry in `save_to` bindings and form expressions. */
  public const val GEOMETRY: String = "geometry"

  private val PATTERN = Regex("^[A-Za-z_][A-Za-z0-9_.-]*$")

  /** Whether [key] may be written as a custom property of an entity. */
  public fun isValid(key: String): Boolean = PATTERN.matches(key) && key != GEOMETRY

  /**
   * [mutation] without the reserved [GEOMETRY] key among the properties it writes. Earlier clients
   * stored the geometry a form saved under that key as well as in the geometry field, so dropping
   * the key loses nothing.
   */
  public fun withoutReservedKeys(mutation: EntityMutation): EntityMutation {
    val upsert = mutation.upsert ?: return mutation
    if (GEOMETRY !in upsert.properties) return mutation
    return mutation.copy(upsert = upsert.copy(properties = upsert.properties - GEOMETRY))
  }
}
