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
package org.openforis.collectone.app.client.auth

/**
 * None in this module: Google sign-in needs an activity and the host's Firebase configuration, so
 * the Android app passes its own Firebase client to `platformModule` when sign-in is configured.
 * Everything else (JVM tests of Android code, unconfigured builds) uses [FakeAuthClient].
 */
actual fun platformAuthClient(): AuthClient? = null

/** Development sign-in with simulated roles is offered in the web apps only for now. */
actual fun platformDevSignIn(): Boolean = false
