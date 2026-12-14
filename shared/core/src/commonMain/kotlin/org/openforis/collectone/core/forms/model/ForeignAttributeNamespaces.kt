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
package org.openforis.collectone.core.forms.model

/**
 * Collect One XForms extension namespace (conventional prefix [COLLECT_ONE_XFORMS_PREFIX]), e.g.
 * `collectone:concept="eudr.commodity@1"` on a binding.
 *
 * ProtoForms doesn't model this namespace: its attributes are carried as
 * `FieldBinding.foreign_attributes` like any other tool's extension (see
 * `docs/technical/model/library/01-concepts.md`).
 */
public const val COLLECT_ONE_XFORMS_NAMESPACE: String = "http://openforis.org/collect-one/xforms"

/** Conventional prefix for [COLLECT_ONE_XFORMS_NAMESPACE]. */
public const val COLLECT_ONE_XFORMS_PREFIX: String = "collectone"

/**
 * XForms extension namespace of Ground, the platform Collect One replaces. Forms written before the
 * rename carry their extensions (e.g. `ground:concept`) in it: readers accept it like
 * [COLLECT_ONE_XFORMS_NAMESPACE], writers never use it.
 */
public const val LEGACY_GROUND_XFORMS_NAMESPACE: String = "http://groundplatform.org/xforms"
