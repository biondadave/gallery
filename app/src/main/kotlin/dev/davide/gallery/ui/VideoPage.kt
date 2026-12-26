package dev.davide.gallery.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import dev.davide.gallery.model.MediaItem

private const val POSTER_PX = 1080

/**
 * A video in the pager.
 *
 * Only the settled page gets the player attached — the neighbours show a poster frame, so
 * swiping past three videos does not spin up three decoders. [PlayerView] brings its own
 * scrubber and play button, which is a control surface not worth rebuilding by hand.
 */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
fun VideoPage(item: MediaItem, player: ExoPlayer, active: Boolean) {
    if (active) {
        AndroidView(
            factory = { context ->
                PlayerView(context).apply {
                    useController = true
                    setShowNextButton(false)
                    setShowPreviousButton(false)
                    setBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { it.player = player },
            // Detaching matters: a PlayerView left holding a released player crashes.
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        VideoPoster(item)
    }
}

@Composable
private fun VideoPoster(item: MediaItem) {
    val context = LocalContext.current
    var bitmap by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(item.id) {
        bitmap = Thumbnails.preview(context, item, POSTER_PX)
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        bitmap?.let {
            Image(
                bitmap = it,
                contentDescription = item.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = "Play",
                tint = Color.White,
                modifier = Modifier.size(38.dp),
            )
        }
    }
}
