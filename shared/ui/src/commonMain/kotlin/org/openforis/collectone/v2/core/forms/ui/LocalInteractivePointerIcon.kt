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
package org.openforis.collectone.v2.core.forms.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.input.pointer.PointerIcon

/**
 * CompositionLocal providing the hover [PointerIcon] applied to enabled interactive controls
 * (buttons, clickable cards and surfaces, chips, toggles, menu items, tabs, sliders, and clickable
 * modifiers) within [AppTheme]. Defaults to [PointerIcon.Hand] so mouse users see a pointing hand
 * across click targets without repeating `.pointerHoverIcon(...)` at every call site.
 */
val LocalInteractivePointerIcon = staticCompositionLocalOf { PointerIcon.Hand }
