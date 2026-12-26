@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package dev.davide.gallery.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.davide.gallery.model.MediaItem

private const val COLUMNS = 3
private const val CELL_GAP = 2

/**
 * The library, newest arrival first.
 *
 * One grid holds both the day headings and the pictures — a heading is just an entry that
 * spans every column — so the whole thing is a single scroll with a single scroll state,
 * and nothing has to be kept in sync with anything else.
 */
@Composable
fun TimelineScreen(
    entries: List<Entry>,
    total: Int,
    loading: Boolean,
    partialAccess: Boolean,
    typeFilter: TypeFilter,
    onTypeFilter: (TypeFilter) -> Unit,
    sources: List<Pair<String, Int>>,
    sourceFilter: String?,
    onSourceFilter: (String) -> Unit,
    search: String,
    onSearch: (String) -> Unit,
    searching: Boolean,
    onSearching: (Boolean) -> Unit,
    selection: Set<Long>,
    onToggleSelect: (Long) -> Unit,
    onClearSelection: () -> Unit,
    onOpen: (Int) -> Unit,
    onShareSelection: () -> Unit,
    onDeleteSelection: () -> Unit,
    onWidenAccess: () -> Unit,
) {
    val gridState = rememberLazyGridState()
    val selectionMode = selection.isNotEmpty()

    // Narrowing the list while parked 400 rows down leaves you somewhere arbitrary in
    // a much shorter timeline. Every filter change starts again from the newest item.
    LaunchedEffect(typeFilter, sourceFilter, search) {
        gridState.scrollToItem(0)
    }

    Scaffold(
        topBar = {
            when {
                selectionMode -> SelectionBar(
                    count = selection.size,
                    onClear = onClearSelection,
                    onShare = onShareSelection,
                    onDelete = onDeleteSelection,
                )

                searching -> SearchBar(
                    search = search,
                    onSearch = onSearch,
                    onClose = { onSearching(false) },
                )

                else -> TopAppBar(
                    title = {
                        Column {
                            Text("Gallery", fontWeight = FontWeight.SemiBold)
                            Text(
                                if (loading && total == 0) "Reading the library…"
                                else "$total items, newest first",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { onSearching(true) }) {
                            Icon(Icons.Filled.Search, contentDescription = "Search")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (partialAccess) PartialAccessBanner(onWidenAccess)

            FilterBar(
                typeFilter = typeFilter,
                onTypeFilter = onTypeFilter,
                sources = sources,
                sourceFilter = sourceFilter,
                onSourceFilter = onSourceFilter,
            )

            BoxWithConstraints(Modifier.fillMaxSize()) {
                // Decode at the size a cell actually occupies: asking for less shows soft
                // thumbnails, asking for more wastes heap on every row of the library.
                val cellPx = (constraints.maxWidth / COLUMNS).coerceAtLeast(1)

                when {
                    loading && entries.isEmpty() -> CircularProgressIndicator(
                        Modifier.align(Alignment.Center)
                    )

                    entries.isEmpty() -> Text(
                        if (search.isNotEmpty() || sourceFilter != null ||
                            typeFilter != TypeFilter.ALL
                        ) "Nothing matches those filters"
                        else "No photos or videos on this phone",
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    else -> LazyVerticalGrid(
                        columns = GridCells.Fixed(COLUMNS),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(CELL_GAP.dp),
                        horizontalArrangement = Arrangement.spacedBy(CELL_GAP.dp),
                    ) {
                        items(
                            items = entries,
                            key = { it.key },
                            span = {
                                if (it is Entry.Header) GridItemSpan(maxLineSpan)
                                else GridItemSpan(1)
                            },
                            contentType = { if (it is Entry.Header) "header" else "cell" },
                        ) { entry ->
                            when (entry) {
                                is Entry.Header -> DayHeader(entry.label)
                                is Entry.Media -> MediaCell(
                                    item = entry.item,
                                    sizePx = cellPx,
                                    selected = entry.item.id in selection,
                                    selectionMode = selectionMode,
                                    onClick = {
                                        if (selectionMode) onToggleSelect(entry.item.id)
                                        else onOpen(entry.index)
                                    },
                                    onLongClick = { onToggleSelect(entry.item.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayHeader(label: String) {
    Text(
        label,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun MediaCell(
    item: MediaItem,
    sizePx: Int,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    var bitmap by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }

    // Tied to the composition: scroll a cell off screen and the request is cancelled,
    // right down through the CancellationSignal into MediaProvider.
    LaunchedEffect(item.id, sizePx) {
        bitmap = Thumbnails.grid(context, item, sizePx)
    }

    val fade by animateFloatAsState(
        targetValue = if (bitmap != null) 1f else 0f,
        animationSpec = tween(durationMillis = 120),
        label = "fade",
    )

    Box(
        Modifier
            .aspectRatio(1f)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        bitmap?.let { image ->
            Image(
                bitmap = image,
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(fade)
                    // Selected cells shrink back so the grid's ground shows as a frame.
                    .then(
                        if (selected) Modifier.padding(7.dp).clip(RoundedCornerShape(6.dp))
                        else Modifier
                    ),
            )
        }

        if (item.isVideo) {
            Row(
                Modifier.align(Alignment.BottomEnd).padding(horizontal = 4.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    formatDuration(item.durationMs),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        if (selectionMode) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else Color.Black.copy(alpha = 0.35f)
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterBar(
    typeFilter: TypeFilter,
    onTypeFilter: (TypeFilter) -> Unit,
    sources: List<Pair<String, Int>>,
    sourceFilter: String?,
    onSourceFilter: (String) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(TypeFilter.entries.toList()) { filter ->
            FilterChip(
                selected = typeFilter == filter,
                onClick = { onTypeFilter(filter) },
                label = { Text(filter.label) },
            )
        }
        if (sources.isNotEmpty()) {
            item {
                Box(
                    Modifier
                        .width(1.dp)
                        .height(22.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
            }
        }
        items(sources) { (name, count) ->
            FilterChip(
                selected = sourceFilter == name,
                onClick = { onSourceFilter(name) },
                label = {
                    Text("$name  $count", maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
            )
        }
    }
}

@Composable
private fun PartialAccessBanner(onWiden: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Gallery can only see the items you picked",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onWiden) { Text("Change") }
    }
}

@Composable
private fun SelectionBar(count: Int, onClear: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit) {
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onClear) {
                Icon(Icons.Filled.Close, contentDescription = "Clear selection")
            }
        },
        title = { Text("$count selected") },
        actions = {
            IconButton(onClick = onShare) {
                Icon(Icons.Filled.Share, contentDescription = "Share")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete")
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    )
}

@Composable
private fun SearchBar(search: String, onSearch: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    TopAppBar(
        title = {
            TextField(
                value = search,
                onValueChange = onSearch,
                singleLine = true,
                placeholder = { Text("Name or date — try \"september\"") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        actions = {
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = "Close search")
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
        ),
    )
}

fun formatDuration(millis: Long): String {
    if (millis <= 0L) return ""
    val totalSeconds = millis / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%d:%02d".format(minutes, seconds)
}
