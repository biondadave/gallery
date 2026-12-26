package dev.davide.gallery.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import dev.davide.gallery.model.MediaItem
import androidx.media3.common.MediaItem as Media3Item

/** Full-size decode target. Two screen-widths is enough to zoom into without banding. */
private const val PREVIEW_PX = 1440

private const val MAX_SCALE = 6f

/** Anything at or below this counts as "not zoomed" — float drift makes == useless. */
private const val ZOOM_EPSILON = 1.01f

/**
 * One picture at a time, swiping through whatever the timeline is currently showing.
 *
 * The top line says when the item *arrived*, which is the app's whole thesis stated in
 * the one place you are looking at a single thing.
 */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
fun ViewerScreen(
    items: List<MediaItem>,
    startIndex: Int,
    onClose: () -> Unit,
    onInfo: (MediaItem) -> Unit,
    onShare: (MediaItem) -> Unit,
    onDelete: (MediaItem) -> Unit,
) {
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    val context = LocalContext.current
    val pagerState = rememberPagerState(
        initialPage = startIndex.coerceIn(0, items.lastIndex),
        pageCount = { items.size },
    )
    var zoomed by remember { mutableStateOf(false) }
    var chrome by remember { mutableStateOf(true) }
    val current = items[pagerState.currentPage.coerceIn(0, items.lastIndex)]

    // One player for the whole viewer, re-pointed as you swipe. A player per page is how
    // a gallery ends up holding a dozen video decoders open at once.
    val player = remember { ExoPlayer.Builder(context).build() }
    DisposableEffect(Unit) {
        onDispose { player.release() }
    }

    LaunchedEffect(current.id) {
        if (current.isVideo) {
            player.setMediaItem(Media3Item.fromUri(current.uri))
            player.prepare()
            player.playWhenReady = true
        } else {
            player.pause()
            player.clearMediaItems()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) player.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Immersive while looking, and put the bars back on the way out.
    val view = LocalView.current
    DisposableEffect(chrome) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (chrome) {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { }
    }
    DisposableEffect(Unit) {
        onDispose {
            val window = (view.context as? Activity)?.window
            window?.let {
                WindowCompat.getInsetsController(it, view).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    BackHandler { onClose() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            // Panning a zoomed picture must not be read as a page flip.
            userScrollEnabled = !zoomed,
            // Decode the neighbours up front, or every swipe lands on a spinner.
            beyondViewportPageCount = 1,
        ) { page ->
            val item = items[page]
            val active = page == pagerState.currentPage
            if (item.isVideo) {
                VideoPage(item = item, player = player, active = active)
            } else {
                ZoomableImage(
                    item = item,
                    active = active,
                    onZoomChange = { zoomed = it },
                    onTap = { chrome = !chrome },
                )
            }
        }

        if (chrome || current.isVideo) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "Added ${DayHeaders.timestamp(current.addedAt)}",
                        color = Color.White,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${pagerState.currentPage + 1} of ${items.size} · ${current.source}",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { onInfo(current) }) {
                    Icon(Icons.Filled.Info, contentDescription = "Info", tint = Color.White)
                }
                IconButton(onClick = { onShare(current) }) {
                    Icon(Icons.Filled.Share, contentDescription = "Share", tint = Color.White)
                }
                IconButton(onClick = { onDelete(current) }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = Color.White)
                }
            }
        }
    }
}

/** What ContentScale.Fit actually draws inside [box] — the bounds panning clamps to. */
private fun fittedSize(image: ImageBitmap?, box: Size): Size {
    if (image == null || box == Size.Zero || image.width <= 0 || image.height <= 0) return Size.Zero
    val fit = minOf(box.width / image.width, box.height / image.height)
    return Size(image.width * fit, image.height * fit)
}

/**
 * How far the image may be dragged before its edge would pull inside the viewport.
 * [content] is the ContentScale.Fit size, so at scale 1 both axes clamp to zero.
 */
private fun clampOffset(raw: Offset, scale: Float, box: Size, content: Size): Offset {
    if (scale <= 1f || box.width <= 0f || content.width <= 0f) return Offset.Zero
    val maxX = ((content.width * scale - box.width) / 2f).coerceAtLeast(0f)
    val maxY = ((content.height * scale - box.height) / 2f).coerceAtLeast(0f)
    return Offset(raw.x.coerceIn(-maxX, maxX), raw.y.coerceIn(-maxY, maxY))
}

@Composable
private fun ZoomableImage(
    item: MediaItem,
    active: Boolean,
    onZoomChange: (Boolean) -> Unit,
    onTap: () -> Unit,
) {
    val context = LocalContext.current
    var bitmap by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(item.id) { mutableStateOf(false) }
    var scale by remember(item.id) { mutableStateOf(1f) }
    var offset by remember(item.id) { mutableStateOf(Offset.Zero) }
    var boxSize by remember(item.id) { mutableStateOf(Size.Zero) }

    LaunchedEffect(item.id) {
        val loaded = Thumbnails.preview(context, item, PREVIEW_PX)
        bitmap = loaded
        failed = loaded == null
    }

    // Leaving the page resets its transform, so coming back is never mid-zoom.
    LaunchedEffect(active) {
        if (!active) {
            scale = 1f
            offset = Offset.Zero
        }
        if (active) onZoomChange(scale > ZOOM_EPSILON)
    }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = Size(it.width.toFloat(), it.height.toFloat()) }
            .pointerInput(item.id, active) {
                // Hand-rolled rather than detectTransformGestures, which consumes every
                // drag past touch slop — one-finger swipes included. Those belong to the
                // pager, and consuming them is what stops it flipping the page.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    while (true) {
                        val event = awaitPointerEvent()
                        val moved = event.changes.filter { it.positionChanged() }
                        val stillDown = event.changes.any { it.pressed }
                        // Only movement tells us whether someone else owns the gesture:
                        // the tap detector consumes the down, and treating that as a loss
                        // would kill zooming outright.
                        val ours = event.changes.count { it.pressed } > 1 || scale > ZOOM_EPSILON
                        if (moved.isEmpty() || moved.any { it.isConsumed } || !ours) {
                            if (!stillDown) break else continue
                        }
                        val next = (scale * event.calculateZoom()).coerceIn(1f, MAX_SCALE)
                        scale = next
                        offset = clampOffset(
                            offset + event.calculatePan(),
                            next,
                            boxSize,
                            fittedSize(bitmap, boxSize),
                        )
                        if (active) onZoomChange(next > ZOOM_EPSILON)
                        moved.forEach { it.consume() }
                        if (!stillDown) break
                    }
                }
            }
            .pointerInput(item.id, active) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        scale = if (scale > ZOOM_EPSILON) 1f else 2.5f
                        offset = Offset.Zero
                        if (active) onZoomChange(scale > ZOOM_EPSILON)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        when {
            image != null -> Image(
                bitmap = image,
                contentDescription = item.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y,
                    ),
            )

            failed -> Text(
                "Cannot preview ${item.displayName}",
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodyMedium,
            )

            else -> CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.size(36.dp),
            )
        }
    }
}
