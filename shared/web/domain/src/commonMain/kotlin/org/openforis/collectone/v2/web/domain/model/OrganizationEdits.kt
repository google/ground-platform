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
package org.openforis.collectone.v2.web.domain.model

import org.openforis.collectone.v2.app.domain.model.AuthProfile
import org.openforis.collectone.v2.app.domain.model.CachedProfile
import org.openforis.collectone.v2.app.domain.model.Countries
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.OrganizationType

/** The picture recorded for a member whose account has none. */
const val DEFAULT_MEMBER_PHOTO_URL = "avatar:2"

/**
 * This account's name and picture as recorded on the memberships its owner creates or requests. An
 * account without a picture gets [DEFAULT_MEMBER_PHOTO_URL]; the date it was recorded on is left
 * empty.
 */
fun AuthProfile.toMemberProfile(): CachedProfile =
  CachedProfile(displayName, photoUrl ?: DEFAULT_MEMBER_PHOTO_URL, "")

/**
 * This organization with the profile fields a Manager edits on its Details tab. Text is trimmed and
 * [countryCode] is normalized (blank clears the country). A null or blank [logoUrl] clears the
 * logo; the synthetic `"All users"` organization never gets one.
 */
fun Organization.withDetails(
  name: String,
  description: String,
  websiteUrl: String,
  isListed: Boolean,
  organizationType: OrganizationType?,
  countryCode: String?,
  logoUrl: String?,
): Organization =
  copy(
    name = name.trim(),
    description = description.trim(),
    websiteUrl = websiteUrl.trim(),
    isListed = isListed,
    organizationType = organizationType,
    countryCode = Countries.normalizeCode(countryCode),
    logoUrl = if (isSynthetic) null else logoUrl?.trim()?.takeIf { url -> url.isNotEmpty() },
  )
