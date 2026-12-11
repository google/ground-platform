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

// Opens a shared survey (open-survey.html?survey=<id>, reached from a survey's share link or QR
// code on a phone) in the Collect One app for the device's platform, through the URL scheme both
// apps register: collectone://surveys/<id>. Keep the scheme and the Android package in sync with
// SurveyAccess.APP_LINK_SCHEME, the Android manifest, and the iOS Info.plist.
(function () {
  var APP_SCHEME = 'collectone';
  var ANDROID_PACKAGE = 'org.openforis.collectone.android';
  var SURVEY_ID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

  var params = new URLSearchParams(window.location.search);
  var surveyId = params.get('survey') || '';
  if (!SURVEY_ID.test(surveyId)) {
    window.location.replace('/');
    return;
  }

  var userAgent = navigator.userAgent || '';
  var isAndroid = /Android/i.test(userAgent);
  // iPadOS reports itself as a Mac; a Mac with a touch screen is an iPad.
  var isIos =
    /iPhone|iPad|iPod/i.test(userAgent) ||
    (/Macintosh/i.test(userAgent) && navigator.maxTouchPoints > 1);
  var consoleUrl = '/surveys/' + surveyId + '?desktop=1';
  if (!isAndroid && !isIos) {
    // Not a phone or tablet: the link is the survey's page in the web console.
    window.location.replace(consoleUrl);
    return;
  }

  // Set by user-data-service-config.js in deployments that also serve the mobile web app.
  var mobileWebUrl =
    typeof window.COLLECT_ONE_MOBILE_WEB_URL === 'string'
      ? window.COLLECT_ONE_MOBILE_WEB_URL.trim().replace(/\/+$/, '')
      : '';
  if (/^(none|false|off)$/i.test(mobileWebUrl)) mobileWebUrl = '';

  var openButton = document.getElementById('open-app-btn');
  var installButton = document.getElementById('install-app-btn');
  var browserLink = document.getElementById('open-browser-link');
  var statusText = document.getElementById('status-text');
  var missingNotice = document.getElementById('app-missing-notice');

  // Android reports a missing app by loading this page again with app=missing (the intent's
  // fallback URL below).
  var isAppMissing = params.get('app') === 'missing';
  var appUrl = APP_SCHEME + '://surveys/' + surveyId;
  if (isAndroid) {
    var fallbackUrl =
      window.location.origin +
      window.location.pathname +
      '?survey=' +
      encodeURIComponent(surveyId) +
      '&app=missing';
    appUrl =
      'intent://surveys/' +
      surveyId +
      '#Intent;scheme=' +
      APP_SCHEME +
      ';package=' +
      ANDROID_PACKAGE +
      ';S.browser_fallback_url=' +
      encodeURIComponent(fallbackUrl) +
      ';end';
  }
  openButton.href = appUrl;

  browserLink.href = mobileWebUrl
    ? mobileWebUrl + '/?survey=' + encodeURIComponent(surveyId)
    : consoleUrl;

  // The development builds of the apps are installed from this deployment, when it stages them.
  var installUrl = isAndroid
    ? '/collect-one.apk'
    : mobileWebUrl
      ? mobileWebUrl + '/collect-one-ios.html'
      : '';
  if (installUrl) {
    installButton.href = installUrl;
    if (isAndroid) {
      installButton.setAttribute('download', 'collect-one.apk');
      // Offered only when this deployment has the APK (a server without it may answer with the
      // console's page instead).
      fetch(installUrl, { method: 'HEAD' })
        .then(function (response) {
          var type = response.headers.get('Content-Type') || '';
          installButton.hidden = !response.ok || /text\/html/i.test(type);
        })
        .catch(function () {});
    } else {
      installButton.hidden = false;
    }
  }

  if (isAppMissing) {
    missingNotice.hidden = false;
    statusText.textContent = 'Install Collect One, then scan the QR code or open the link again.';
    return;
  }
  statusText.textContent = 'Open this survey in the Collect One app to start collecting data.';

  // Android opens the app right away, once per visit, so going Back to this page doesn't open it
  // again; when the app isn't installed, the browser loads the intent's fallback URL instead. iOS
  // shows an error for a URL scheme that no installed app handles, so there the app opens only
  // when the user taps the button.
  if (isAndroid) {
    var attemptKey = 'collect-one-open-survey:' + surveyId;
    var hasAttempted = false;
    try {
      hasAttempted = window.sessionStorage.getItem(attemptKey) === '1';
      window.sessionStorage.setItem(attemptKey, '1');
    } catch (e) {
      // Without session storage (private browsing), the button still opens the app.
      hasAttempted = true;
    }
    if (!hasAttempted) window.location.href = appUrl;
  }
})();
