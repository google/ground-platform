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
package org.openforis.collectone.v2.web.ui.common.people

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.openforis.collectone.v2.app.domain.model.InviteLinks
import org.openforis.collectone.v2.app.ui.common.rememberProfileImageBitmap
import org.openforis.collectone.v2.core.forms.ui.controls.Surface

/** Prefix of the placeholder photo URLs drawn as illustrated portraits. */
internal const val AVATAR_SCHEME = "avatar:"

private data class PortraitPalette(
  val background: Color,
  val skin: Color,
  val hair: Color,
  val shirt: Color,
  val hairStyle: Int,
)

private val Portraits =
  listOf(
    PortraitPalette(Color(0xFFB3E5FC), Color(0xFF8D5524), Color(0xFF1B1B1B), Color(0xFF2E7D32), 0),
    PortraitPalette(Color(0xFFFFE0B2), Color(0xFFE0AC69), Color(0xFF4E342E), Color(0xFF1565C0), 1),
    PortraitPalette(Color(0xFFC8E6C9), Color(0xFFC68642), Color(0xFF212121), Color(0xFF6A1B9A), 2),
    PortraitPalette(Color(0xFFF8BBD0), Color(0xFF6B4226), Color(0xFF111111), Color(0xFF00838F), 2),
    PortraitPalette(Color(0xFFD1C4E9), Color(0xFFF1C27D), Color(0xFF8D6E63), Color(0xFFC62828), 0),
    PortraitPalette(Color(0xFFFFF59D), Color(0xFF7B4B2A), Color(0xFF1A1A1A), Color(0xFFEF6C00), 1),
    PortraitPalette(Color(0xFFB2DFDB), Color(0xFFFFDBAC), Color(0xFFD4A017), Color(0xFF37474F), 1),
    PortraitPalette(Color(0xFFCFD8DC), Color(0xFFA0522D), Color(0xFF3E2723), Color(0xFF558B2F), 0),
  )

/** Number of placeholder photos offered on the invite acceptance screen. */
internal val PortraitCount = Portraits.size

private val InitialsColors =
  listOf(
    Color(0xFF2E7D32),
    Color(0xFF1565C0),
    Color(0xFF6A1B9A),
    Color(0xFF00838F),
    Color(0xFFC62828),
    Color(0xFFEF6C00),
    Color(0xFF4E342E),
    Color(0xFF37474F),
  )

/**
 * Normalizes an organization's [logoUrl] for display and editing: trims whitespace, returns `null`
 * for blank strings, and ignores legacy `avatar:<n>` placeholder portrait keys so organizations
 * without an uploaded logo fall back to their letter badge.
 */
fun effectiveOrganizationLogoUrl(logoUrl: String?): String? =
  logoUrl?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith(AVATAR_SCHEME) }

/**
 * An organization's avatar: its uploaded or linked logo when set, otherwise a circular letter badge
 * derived from [name] matching the fallback badge used for users without avatars. Legacy
 * `avatar:<n>` placeholder portraits are ignored.
 */
@Composable
fun OrganizationAvatar(
  name: String,
  logoUrl: String?,
  modifier: Modifier = Modifier,
  size: Dp = 40.dp,
) {
  val bitmap = rememberProfileImageBitmap(effectiveOrganizationLogoUrl(logoUrl))
  Box(modifier = modifier.size(size).clip(CircleShape), contentAlignment = Alignment.Center) {
    if (bitmap != null) {
      Surface(
        color = Color.White,
        shape = CircleShape,
        modifier =
          Modifier.fillMaxSize()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
      ) {
        Image(
          bitmap = bitmap,
          contentDescription = null,
          contentScale = ContentScale.Fit,
          modifier = Modifier.fillMaxSize().clip(CircleShape),
        )
      }
    } else {
      val color = InitialsColors[name.hashCode().mod(InitialsColors.size)]
      Surface(color = color, modifier = Modifier.fillMaxSize()) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            InviteLinks.initials(name),
            color = Color.White,
            fontWeight = FontWeight.Medium,
            fontSize = (size.value * 0.38f).sp,
          )
        }
      }
    }
  }
}

/**
 * A person's profile picture: their cached photo when they've joined, otherwise initials. Pending
 * invitees (no cached profile yet) get a muted, outlined initial.
 */
@Composable
fun ProfileAvatar(
  nameOrEmail: String,
  photoUrl: String?,
  modifier: Modifier = Modifier,
  size: Dp = 40.dp,
  pending: Boolean = false,
) {
  val portrait = photoUrl?.takeIf { it.startsWith(AVATAR_SCHEME) }?.removePrefix(AVATAR_SCHEME)
  val index = portrait?.toIntOrNull()
  val bitmap = rememberProfileImageBitmap(photoUrl)
  Box(modifier = modifier.size(size).clip(CircleShape), contentAlignment = Alignment.Center) {
    when {
      bitmap != null ->
        Image(
          bitmap = bitmap,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize().clip(CircleShape),
        )
      index != null -> IllustratedPortrait(Portraits[index.mod(Portraits.size)])
      pending ->
        Box(
          modifier =
            Modifier.fillMaxSize()
              .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
              .padding(1.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            InviteLinks.initials(nameOrEmail).take(1),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = (size.value * 0.4f).sp,
          )
        }
      else -> {
        val color = InitialsColors[nameOrEmail.hashCode().mod(InitialsColors.size)]
        Surface(color = color, modifier = Modifier.fillMaxSize()) {
          Box(contentAlignment = Alignment.Center) {
            Text(
              InviteLinks.initials(nameOrEmail),
              color = Color.White,
              fontWeight = FontWeight.Medium,
              fontSize = (size.value * 0.38f).sp,
            )
          }
        }
      }
    }
  }
}

/**
 * Placeholder "photo": a simple head-and-shoulders portrait (used until profile photos are loaded
 * from the network).
 */
@Composable
private fun IllustratedPortrait(p: PortraitPalette) {
  Canvas(modifier = Modifier.fillMaxSize()) {
    val w = size.width
    val h = size.height
    drawRect(p.background)
    val headCenter = Offset(w * 0.5f, h * 0.42f)
    val headRadius = w * 0.19f
    // Hair behind the head (long hair / curls).
    when (p.hairStyle) {
      1 ->
        drawRoundRect(
          p.hair,
          topLeft = Offset(w * 0.29f, h * 0.24f),
          size = Size(w * 0.42f, h * 0.46f),
          cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.2f),
        )
      2 -> drawCircle(p.hair, radius = w * 0.26f, center = Offset(w * 0.5f, h * 0.38f))
    }
    // Shoulders and neck.
    drawOval(p.shirt, topLeft = Offset(w * 0.14f, h * 0.7f), size = Size(w * 0.72f, h * 0.6f))
    drawRect(p.skin, topLeft = Offset(w * 0.43f, h * 0.52f), size = Size(w * 0.14f, h * 0.2f))
    drawCircle(p.skin, radius = headRadius, center = headCenter)
    // Hair on top.
    drawArc(
      p.hair,
      startAngle = 180f,
      sweepAngle = 180f,
      useCenter = true,
      topLeft = Offset(headCenter.x - headRadius * 1.08f, headCenter.y - headRadius * 1.12f),
      size = Size(headRadius * 2.16f, headRadius * 1.7f),
    )
  }
}
