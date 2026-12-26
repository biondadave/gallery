package dev.davide.gallery.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.davide.gallery.data.DeleteOutcome
import dev.davide.gallery.data.MediaActions
import dev.davide.gallery.data.MediaQuery
import dev.davide.gallery.data.mediaChanges
import dev.davide.gallery.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** What the system is currently letting us see. */
enum class Access {
    FULL,

    /** Android 14+ "Select photos": queries still work, they just answer with less. */
    PARTIAL,
    DENIED;

    companion object {
        fun of(context: Context): Access {
            fun granted(permission: String) =
                ContextCompat.checkSelfPermission(context, permission) ==
                    PackageManager.PERMISSION_GRANTED

            return when {
                Build.VERSION.SDK_INT >= 34 -> when {
                    granted(Manifest.permission.READ_MEDIA_IMAGES) &&
                        granted(Manifest.permission.READ_MEDIA_VIDEO) -> FULL

                    granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) -> PARTIAL
                    else -> DENIED
                }

                Build.VERSION.SDK_INT >= 33 ->
                    if (granted(Manifest.permission.READ_MEDIA_IMAGES) &&
                        granted(Manifest.permission.READ_MEDIA_VIDEO)
                    ) FULL else DENIED

                else ->
                    if (granted(Manifest.permission.READ_EXTERNAL_STORAGE)) FULL else DENIED
            }
        }

        fun requested(): Array<String> = when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            )

            Build.VERSION.SDK_INT >= 33 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
            )

            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }
}

enum class TypeFilter(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    VIDEOS("Videos");

    fun matches(item: MediaItem) = when (this) {
        ALL -> true
        PHOTOS -> !item.isVideo
        VIDEOS -> item.isVideo
    }
}

/**
 * Owns everything: the library, the filters over it, what is selected, and which of the
 * two screens is on top. Small enough to stay in one place, and keeping it here means
 * the timeline and the viewer are both plain functions of the same list.
 */
@Composable
fun GalleryApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    var access by remember { mutableStateOf(Access.of(context)) }
    var items by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var reloads by remember { mutableIntStateOf(0) }

    var typeFilter by remember { mutableStateOf(TypeFilter.ALL) }
    var sourceFilter by remember { mutableStateOf<String?>(null) }
    var search by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }

    var selection by remember { mutableStateOf(emptySet<Long>()) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var infoItem by remember { mutableStateOf<MediaItem?>(null) }

    var filtered by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var entries by remember { mutableStateOf<List<Entry>>(emptyList()) }

    val today = remember { LocalDate.now() }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        access = Access.of(context)
        reloads++
    }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) {
        selection = emptySet()
        reloads++
    }

    var asked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (access == Access.DENIED && !asked) {
            asked = true
            permissionLauncher.launch(Access.requested())
        }
    }

    // Settings is a second way in and out of every permission, so re-read on resume.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) access = Access.of(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(access, reloads) {
        if (access == Access.DENIED) {
            items = emptyList()
            loading = false
            return@LaunchedEffect
        }
        loading = true
        items = MediaQuery.load(context)
        loading = false
    }

    // Anything landing on the phone shows up on its own — no pull-to-refresh anywhere.
    LaunchedEffect(access) {
        if (access == Access.DENIED) return@LaunchedEffect
        mediaChanges(context).collectLatest {
            // Copying a folder across fires one notification per file; collectLatest plus
            // a short wait collapses the burst into a single re-query.
            delay(400)
            items = MediaQuery.load(context)
        }
    }

    LaunchedEffect(items, typeFilter, sourceFilter, search) {
        // Restarting this effect cancels the last one, so typing debounces for free.
        if (search.isNotEmpty()) delay(200)
        val result = withContext(Dispatchers.Default) {
            val query = search.trim().lowercase()
            // Only the days actually present, and only when someone is searching.
            val dayTexts = if (query.isEmpty()) emptyMap() else
                items.asSequence().map { it.epochDay }.distinct()
                    .associateWith { DayHeaders.searchText(it) }

            val list = items.filter { item ->
                typeFilter.matches(item) &&
                    (sourceFilter == null || item.source == sourceFilter) &&
                    (
                        query.isEmpty() ||
                            item.displayName.lowercase().contains(query) ||
                            dayTexts[item.epochDay]?.contains(query) == true
                        )
            }
            list to DayHeaders.flatten(list, today)
        }
        filtered = result.first
        entries = result.second
    }

    val sources = remember(items) {
        items.groupingBy { it.source }.eachCount()
            .entries.sortedByDescending { it.value }
            .map { it.key to it.value }
    }

    fun share(targets: List<MediaItem>) {
        if (targets.isEmpty()) return
        runCatching { context.startActivity(MediaActions.shareIntent(targets)) }
    }

    fun delete(targets: List<MediaItem>) {
        if (targets.isEmpty()) return
        scope.launch {
            when (val outcome = MediaActions.delete(context, targets.map { it.uri })) {
                is DeleteOutcome.NeedsConfirmation ->
                    deleteLauncher.launch(IntentSenderRequest.Builder(outcome.sender).build())

                DeleteOutcome.Done -> {
                    selection = emptySet()
                    reloads++
                }

                DeleteOutcome.Failed ->
                    Toast.makeText(context, "Could not delete", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (access == Access.DENIED) {
            PermissionGate(
                asked = asked,
                onGrant = {
                    asked = true
                    permissionLauncher.launch(Access.requested())
                },
                onSettings = {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            )
                        )
                    }
                },
            )
            return@Surface
        }

        Box(Modifier.fillMaxSize()) {
            TimelineScreen(
                entries = entries,
                total = filtered.size,
                loading = loading,
                partialAccess = access == Access.PARTIAL,
                typeFilter = typeFilter,
                onTypeFilter = { typeFilter = it },
                sources = sources,
                sourceFilter = sourceFilter,
                onSourceFilter = { sourceFilter = if (sourceFilter == it) null else it },
                search = search,
                onSearch = { search = it },
                searching = searching,
                onSearching = {
                    searching = it
                    if (!it) search = ""
                },
                selection = selection,
                onToggleSelect = { id ->
                    selection = if (id in selection) selection - id else selection + id
                },
                onClearSelection = { selection = emptySet() },
                onOpen = { index ->
                    // Opening from a search result would otherwise leave the keyboard up,
                    // squeezing the picture into what is left of the screen.
                    focusManager.clearFocus()
                    viewerIndex = index
                },
                onShareSelection = { share(filtered.filter { it.id in selection }) },
                onDeleteSelection = { delete(filtered.filter { it.id in selection }) },
                onWidenAccess = { permissionLauncher.launch(Access.requested()) },
            )

            val index = viewerIndex
            if (index != null && filtered.isNotEmpty()) {
                ViewerScreen(
                    items = filtered,
                    startIndex = index.coerceIn(0, filtered.lastIndex),
                    onClose = { viewerIndex = null },
                    onInfo = { infoItem = it },
                    onShare = { share(listOf(it)) },
                    onDelete = { delete(listOf(it)) },
                )
            }
        }

        infoItem?.let { item ->
            InfoSheet(item = item, onDismiss = { infoItem = null })
        }
    }
}

@Composable
private fun PermissionGate(asked: Boolean, onGrant: () -> Unit, onSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Gallery needs access to your photos and videos",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            "Nothing leaves the phone — it only reads what is already on it, " +
                "so it can show you things in the order they arrived.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        // Once the system has stopped showing its dialog, the only way back is Settings.
        if (asked) {
            Button(onClick = onSettings) { Text("Open settings") }
        } else {
            Button(onClick = onGrant) { Text("Allow access") }
        }
    }
}
