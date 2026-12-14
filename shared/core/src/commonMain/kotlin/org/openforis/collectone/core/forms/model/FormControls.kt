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

import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.FormDef

/** Returns the [ControlDef]s of this [FormDef]'s view in document order. */
public fun FormDef.allControls(): List<ControlDef> =
  view?.components.orEmpty().mapNotNull { it.control }
