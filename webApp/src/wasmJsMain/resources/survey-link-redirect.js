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

// A survey's share link and QR code name its page in the web console (/surveys/<id>). On a phone or
// tablet, that link opens the survey in the Collect One mobile app instead: this script, the first
// one the console's page runs, sends Android and iOS devices to open-survey.html before the console
// loads. Everything else (desktop browsers, other console pages, and links with ?desktop=1) opens
// the console as usual.
(function () {
  var match =
    /^\/surveys\/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})\/?$/i.exec(
      window.location.pathname
    );
  if (!match) return;
  if (/[?&]desktop=(1|true)(&|$)/i.test(window.location.search)) return;
  var userAgent = navigator.userAgent || '';
  var isAndroid = /Android/i.test(userAgent);
  // iPadOS reports itself as a Mac; a Mac with a touch screen is an iPad.
  var isIos =
    /iPhone|iPad|iPod/i.test(userAgent) ||
    (/Macintosh/i.test(userAgent) && navigator.maxTouchPoints > 1);
  if (!isAndroid && !isIos) return;
  window.location.replace('/open-survey.html?survey=' + encodeURIComponent(match[1]));
})();
