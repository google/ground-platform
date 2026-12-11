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

// Keep the Compose root container sized to the visible area above the mobile virtual
// keyboard on browsers that do not shrink the layout viewport automatically (e.g., iOS
// Safari or WebViews where interactive-widget=resizes-content is ignored).
(function () {
  if (!window.visualViewport) return;
  const target = document.getElementById('ComposeTarget');
  if (!target) return;
  function syncVisualViewport() {
    const vv = window.visualViewport;
    const keyboardVisible = vv.height < window.innerHeight - 1 || vv.offsetTop > 0;
    if (keyboardVisible) {
      target.style.top = vv.offsetTop + 'px';
      target.style.bottom = 'auto';
      target.style.height = vv.height + 'px';
    } else {
      target.style.top = '';
      target.style.bottom = '';
      target.style.height = '';
    }
  }
  window.visualViewport.addEventListener('resize', syncVisualViewport);
  window.visualViewport.addEventListener('scroll', syncVisualViewport);
})();
