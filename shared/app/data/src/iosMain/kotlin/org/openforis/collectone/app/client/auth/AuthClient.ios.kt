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
 * Firebase Authentication through the Swift host's [IosAuthBridge] when the host registered one and
 * Firebase is configured; otherwise none, and sign-in is simulated with [FakeAuthClient].
 */
actual fun platformAuthClient(): AuthClient? =
  IosAuthRegistry.bridge?.takeIf { it.isAvailable }?.let(::IosBridgedAuthClient)

/** Development sign-in with simulated roles is offered in the web apps only for now. */
actual fun platformDevSignIn(): Boolean = false
