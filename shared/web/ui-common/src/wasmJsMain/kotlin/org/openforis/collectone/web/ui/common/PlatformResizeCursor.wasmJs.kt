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
package org.openforis.collectone.web.ui.common

import androidx.compose.ui.input.pointer.PointerIcon

/**
 * Uses Compose for Web's native CSS-keyword [PointerIcon]s so `col-resize`, `grab`, and `grabbing`
 * cursors are scoped by Compose's own hit-testing rather than a global CSS override on `<canvas>`
 * (which leaked `cursor: grab` onto non-clickable areas whenever `app-grab` was active).
 *
 * [showPlatformHorizontalResizeCursor] and [showPlatformGrabbingCursor] remain for active drags so
 * the cursor does not flicker if the pointer briefly outruns the dragged target.
 */
actual val HorizontalResizePointerIcon: PointerIcon = PointerIcon("col-resize")

actual val GrabPointerIcon: PointerIcon = PointerIcon("grab")

actual val GrabbingPointerIcon: PointerIcon = PointerIcon("grabbing")

/**
 * Toggles an active-drag cursor utility class (`app-col-resize` or `app-grabbing`) across the page
 * and every open shadow root (`ComposeViewport`).
 *
 * `.app-col-resize` and `.app-grabbing` force `col-resize` / `grabbing` everywhere while an active
 * drag is in progress, so the cursor doesn't flicker when the pointer moves across child elements
 * or runs ahead of the dragged target.
 */
@JsFun(
  """(className, show) => {
    const id = 'app-cursor-style';
    const css = [
      '.app-grabbing, .app-grabbing * { cursor: grabbing !important; }',
      '.app-col-resize, .app-col-resize * { cursor: col-resize !important; }'
    ].join('\n');
    const roots = [document];
    document.querySelectorAll('*').forEach((el) => { if (el.shadowRoot) roots.push(el.shadowRoot); });
    for (const root of roots) {
      const existing = root.getElementById(id);
      if (!existing) {
        const style = document.createElement('style');
        style.id = id;
        style.textContent = css;
        (root === document ? document.head : root).appendChild(style);
      } else if (existing.textContent !== css) {
        existing.textContent = css;
      }
      root.querySelectorAll('canvas').forEach((c) => c.classList.toggle(className, show));
    }
    document.documentElement.classList.toggle(className, show);
  }"""
)
private external fun jsToggleCursorClass(className: String, show: Boolean)

/**
 * Installs window-level release listeners once so an active-drag cursor class can never stay stuck
 * if the pointer is released outside the Compose canvas or the window loses focus.
 */
@JsFun(
  """(onRelease) => {
    if (window.__appCursorReleaseInstalled) return;
    window.__appCursorReleaseInstalled = true;
    const clear = () => onRelease();
    window.addEventListener('pointerup', clear, true);
    window.addEventListener('pointercancel', clear, true);
    window.addEventListener('blur', clear);
  }"""
)
private external fun jsInstallDragCursorReleaseListeners(onRelease: () -> Unit)

private var colResizeHolders = 0
private var grabbingHolders = 0

private fun ensureDragCursorReleaseListeners() {
  jsInstallDragCursorReleaseListeners {
    if (colResizeHolders > 0) {
      colResizeHolders = 0
      jsToggleCursorClass("app-col-resize", false)
    }
    if (grabbingHolders > 0) {
      grabbingHolders = 0
      jsToggleCursorClass("app-grabbing", false)
    }
  }
}

actual fun showPlatformHorizontalResizeCursor(show: Boolean) {
  if (show) ensureDragCursorReleaseListeners()
  colResizeHolders = (colResizeHolders + if (show) 1 else -1).coerceAtLeast(0)
  jsToggleCursorClass("app-col-resize", colResizeHolders > 0)
}

actual fun showPlatformGrabCursor(show: Boolean) = Unit

actual fun showPlatformGrabbingCursor(show: Boolean) {
  if (show) ensureDragCursorReleaseListeners()
  grabbingHolders = (grabbingHolders + if (show) 1 else -1).coerceAtLeast(0)
  jsToggleCursorClass("app-grabbing", grabbingHolders > 0)
}
