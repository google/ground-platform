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
package org.openforis.collectone.core.forms.model

import openforis.collectone.v1.forms.DataType

private const val META_PATH_PREFIX = "meta/"
private const val INSTANCE_ID_PATH_SUFFIX = "/meta/instanceID"
private const val INTERNAL_FIELD_PREFIX = "__"

/**
 * True when this field is an answer a submission lists: relevant, not empty, and neither a
 * container node (`TYPE_MESSAGE`), form metadata (`meta/...`), nor an internal (`__...`) field.
 * Callers also leave out the fields that reference the map feature the form is collected against.
 */
public val FieldState.isAnsweredQuestion: Boolean
  get() =
    isRelevant &&
      !isEmpty &&
      dataType != DataType.TYPE_MESSAGE &&
      !relativePath.startsWith(META_PATH_PREFIX) &&
      !relativePath.startsWith(INTERNAL_FIELD_PREFIX) &&
      !canonicalPath.endsWith(INSTANCE_ID_PATH_SUFFIX)

/**
 * The label a submission shows for this field when its question has none: the last segment of its
 * path with underscores as spaces (`"/data/tree_height"` → `"tree height"`).
 */
public val FieldState.fallbackQuestionLabel: String
  get() = canonicalPath.substringAfterLast('/').replace('_', ' ')
