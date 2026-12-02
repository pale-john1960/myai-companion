package com.myai.companion.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.myai.companion.domain.Persona
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loads a bundled artwork file from `assets/artwork/...` without any
 *  image-loading dependency: decode happens off the main thread and the
 *  bitmap is remembered per path. Returns null while loading / on error,
 *  so callers can show a gradient or initial-letter fallback. */
@Composable
fun rememberArtwork(path: String?): ImageBitmap? {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = path) {
        value = if (path.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    context.assets.open("artwork/$path").use { stream ->
                        BitmapFactory.decodeStream(stream)?.asImageBitmap()
                    }
                }.getOrNull()
            }
        }
    }
    return bitmap
}

/** An artwork image that renders nothing (leaving the caller's fallback
 *  visible) until the bitmap is decoded. */
@Composable
fun ArtworkImage(
    path: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alpha: Float = 1f,
) {
    val bitmap = rememberArtwork(path)
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale,
            alpha = alpha,
        )
    }
}

/** Persona avatar: bundled portrait when the persona has one, otherwise
 *  the coloured initial avatar. Used everywhere a persona is shown. */
@Composable
fun PersonaAvatar(persona: Persona?, fallbackName: String, size: Int = 48, modifier: Modifier = Modifier) {
    val asset = persona?.avatarAsset
    if (asset.isNullOrBlank()) {
        InitialAvatar(persona?.name ?: fallbackName, persona?.avatarColor ?: 0, size = size, modifier = modifier)
    } else {
        Box(modifier = modifier) {
            // Fallback sits underneath until (or unless) the portrait loads.
            InitialAvatar(persona?.name ?: fallbackName, persona?.avatarColor ?: 0, size = size)
            ArtworkImage(
                path = "avatars/$asset",
                contentDescription = persona?.name ?: fallbackName,
                modifier = Modifier
                    .matchParentSize()
                    .clip(CircleShape),
            )
        }
    }
}
