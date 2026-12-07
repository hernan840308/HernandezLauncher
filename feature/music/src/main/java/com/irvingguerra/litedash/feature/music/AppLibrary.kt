package com.irvingguerra.litedash.feature.music

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irvingguerra.litedash.core.ui.Button
import com.irvingguerra.litedash.core.ui.Icon
import com.irvingguerra.litedash.core.ui.IconButton
import com.irvingguerra.litedash.core.ui.Icons
import com.irvingguerra.litedash.core.ui.Label
import com.irvingguerra.litedash.core.ui.LocalColors
import com.irvingguerra.litedash.core.ui.Segmented
import com.irvingguerra.litedash.core.ui.Typography

/** Una canción, álbum o carpeta que una app comparte por su MediaBrowserService. */
@Immutable
internal data class LibraryRow(
    val id: String,
    val title: String,
    val detail: String,
    val artwork: Bitmap?,
    val browsable: Boolean,
    val playable: Boolean,
)

/** Qué lista enseñar cuando la app comparte las dos cosas. */
internal enum class LibraryTab { QUEUE, LIBRARY }

/** Al abrir: la cola si la app la comparte; si no, su biblioteca. */
internal fun defaultLibraryTab(hasQueue: Boolean): LibraryTab = if (hasQueue) LibraryTab.QUEUE else LibraryTab.LIBRARY

/**
 * La lista de canciones o álbumes de la app que suena, dentro de la música en grande. Primero la cola que la app
 * publica en su sesión (Spotify y YouTube suelen hacerlo); si comparte su biblioteca (MediaBrowserService, como
 * YouTube Music, Poweramp o VLC), también se puede entrar a canciones, álbumes y listas. Si no comparte nada, se
 * ofrece abrirla. [onPicked] vuelve a "lo que suena" después de elegir.
 */
@Composable
internal fun AppLibraryBrowser(
    repo: MusicRepository,
    pkg: String,
    modifier: Modifier = Modifier,
    onPicked: () -> Unit = {},
) {
    val c = LocalColors.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val service = remember(pkg) { repo.libraryService(pkg) }
    val library = remember(pkg, service) { service?.let { AppLibrary(context, it) } }
    DisposableEffect(library) {
        library?.start()
        onDispose { library?.close() }
    }
    val song = repo.song
    // La cola cambia cuando la app cambia de canción; se vuelve a leer con cada cambio de la sesión.
    val queue = remember(song?.pkg, song?.title, song?.playing) { repo.queue() }
    var chosen by remember(pkg) { mutableStateOf<LibraryTab?>(null) }
    val hasLibrary = service != null
    val hasQueue = queue.isNotEmpty()
    if (!hasLibrary && !hasQueue) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Label(stringResource(R.string.app_list_none), Typography.body, c.textMuted, maxLines = 3)
            Label(stringResource(R.string.app_list_open_help, repo.appName(pkg)), Typography.small, c.textMuted, maxLines = 2)
            Button(stringResource(R.string.app_list_open, repo.appName(pkg)), { repo.openApp() }, primary = true)
        }
        return
    }
    val tab = chosen ?: defaultLibraryTab(hasQueue)
    Column(modifier) {
        if (hasQueue && hasLibrary) {
            Segmented(
                listOf(
                    LibraryTab.QUEUE to stringResource(R.string.app_queue),
                    LibraryTab.LIBRARY to stringResource(R.string.app_library),
                ),
                tab, { chosen = it },
            )
            Spacer(Modifier.height(8.dp))
        } else {
            Label(stringResource(if (hasQueue) R.string.app_queue else R.string.app_library), Typography.subtitle, maxLines = 1)
            Spacer(Modifier.height(8.dp))
        }
        when (tab) {
            LibraryTab.QUEUE -> QueueList(repo, queue, onPicked)
            LibraryTab.LIBRARY -> if (library != null) LibraryList(library, onPicked) else NoLibrary(repo, pkg)
        }
    }
}

/** La cola de la app: tocar una canción la pone. */
@Composable
private fun QueueList(repo: MusicRepository, queue: List<QueueSong>, onPicked: () -> Unit) {
    if (queue.isEmpty()) {
        Label(stringResource(R.string.app_queue_empty), Typography.body, LocalColors.current.textMuted)
        return
    }
    val playing = repo.song
    LazyColumn(Modifier.fillMaxSize()) {
        items(queue, key = { it.id }) { q ->
            AppRow(
                title = q.title,
                detail = q.artist,
                artwork = q.artwork,
                browsable = false,
                selected = playing?.title == q.title && playing.artist == q.artist,
            ) {
                repo.playQueueItem(q.id)
                onPicked()
            }
        }
    }
}

/** La biblioteca que comparte la app (canciones, álbumes, listas); se entra a las carpetas. */
@Composable
private fun LibraryList(library: AppLibrary, onPicked: () -> Unit) {
    val c = LocalColors.current
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (library.canGoBack) IconButton(Icons.back, { library.back() }, size = 40.dp, background = c.surfaceHigh)
            Label(library.folder ?: stringResource(R.string.app_library), Typography.subtitle, maxLines = 1, modifier = Modifier.weight(1f))
        }
        when {
            library.loading -> Label(stringResource(R.string.app_list_loading), Typography.body, c.textMuted)
            library.failed -> Label(stringResource(R.string.app_list_failed), Typography.body, c.textMuted, maxLines = 3)
            library.rows.isEmpty() -> Label(stringResource(R.string.app_list_empty), Typography.body, c.textMuted, maxLines = 3)
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(library.rows, key = { it.id }) { r ->
                    AppRow(r.title, r.detail, r.artwork, r.browsable) {
                        if (r.browsable) library.enter(r) else {
                            library.play(r.id)
                            onPicked()
                        }
                    }
                }
            }
        }
    }
}

/** Una app sin lista propia: se abre para elegir ahí. */
@Composable
private fun NoLibrary(repo: MusicRepository, pkg: String) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Label(stringResource(R.string.app_list_none), Typography.body, LocalColors.current.textMuted, maxLines = 3)
        Button(stringResource(R.string.app_list_open, repo.appName(pkg)), { repo.openApp() }, primary = true)
    }
}

/** Un renglón de la lista: carátula (o ícono), título y detalle; las carpetas llevan su flecha. */
@Composable
private fun AppRow(
    title: String,
    detail: String,
    artwork: Bitmap?,
    browsable: Boolean,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val c = LocalColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) c.surfaceHigh else c.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(8.dp)).background(c.surfaceHigh), contentAlignment = Alignment.Center) {
            if (artwork != null) Image(artwork.asImageBitmap(), null, Modifier.fillMaxSize())
            else Icon(if (browsable) Icons.folder else Icons.music, c.textMuted, 22.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Label(title, Typography.body, if (selected) c.accent else c.text, 1)
            if (detail.isNotBlank()) Label(detail, Typography.small, c.textMuted, 1)
        }
        if (browsable) Icon(Icons.next, c.textMuted, 18.dp)
    }
}

/**
 * La conexión con el MediaBrowserService de una app. La app decide si comparte su biblioteca: si no contesta o la
 * niega, [failed] lo dice y la vista ofrece abrirla.
 */
@Stable
internal class AppLibrary(context: Context, service: ComponentName) {
    var rows by mutableStateOf<List<LibraryRow>>(emptyList())
        private set
    var folder by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(true)
        private set
    var failed by mutableStateOf(false)
        private set
    val canGoBack: Boolean get() = stack.isNotEmpty()

    private val context = context.applicationContext
    private val service = service
    private val stack = ArrayDeque<Pair<String, String?>>()
    private var browser: MediaBrowser? = null
    private var controller: MediaController? = null
    private var rootId: String? = null
    private var currentId: String? = null
    private var subscribed: String? = null
    private var closed = false

    private val subscription = object : MediaBrowser.SubscriptionCallback() {
        override fun onChildrenLoaded(parentId: String, children: MutableList<MediaBrowser.MediaItem>) {
            if (closed || parentId != currentId) return
            rows = children.mapNotNull { item ->
                val d = item.description ?: return@mapNotNull null
                val title = d.title?.toString()?.trim().orEmpty()
                val id = item.mediaId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                if (title.isEmpty()) return@mapNotNull null
                LibraryRow(
                    id = id,
                    title = title,
                    detail = d.subtitle?.toString()?.trim().orEmpty(),
                    artwork = d.iconBitmap,
                    browsable = item.flags and MediaBrowser.MediaItem.FLAG_BROWSABLE != 0,
                    playable = item.flags and MediaBrowser.MediaItem.FLAG_PLAYABLE != 0,
                )
            }
            loading = false
            failed = false
        }

        override fun onError(parentId: String) {
            if (closed || parentId != currentId) return
            loading = false
            failed = true
        }
    }

    private val connection = object : MediaBrowser.ConnectionCallback() {
        override fun onConnected() {
            if (closed) return
            val b = browser ?: return
            val root = b.root
            if (root.isNullOrBlank()) {
                loading = false
                failed = true
                return
            }
            rootId = root
            controller = runCatching { MediaController(context, b.sessionToken) }.getOrNull()
            browse(root, null)
        }

        override fun onConnectionFailed() {
            if (closed) return
            loading = false
            failed = true
        }

        override fun onConnectionSuspended() {
            if (closed) return
            loading = false
            failed = true
        }
    }

    fun start() {
        if (browser != null || closed) return
        browser = MediaBrowser(context, service, connection, null)
        runCatching { browser?.connect() }.onFailure {
            loading = false
            failed = true
        }
    }

    /** Entra a un álbum, artista o lista. */
    fun enter(row: LibraryRow) {
        if (!row.browsable) return
        currentId?.let { stack.addLast(it to folder) }
        browse(row.id, row.title)
    }

    /** Regresa a la lista anterior; false = ya estaba en la raíz. */
    fun back(): Boolean {
        val (id, title) = stack.removeLastOrNull() ?: return false
        browse(id, title)
        return true
    }

    /** Pone a sonar la canción [id] de la biblioteca. */
    fun play(id: String) {
        runCatching { controller?.transportControls?.playFromMediaId(id, null) }
    }

    private fun browse(id: String, title: String?) {
        val b = browser ?: return
        if (closed) return
        subscribed?.let { old -> runCatching { b.unsubscribe(old) } }
        currentId = id
        subscribed = id
        folder = title
        loading = true
        failed = false
        rows = emptyList()
        runCatching { b.subscribe(id, subscription) }.onFailure {
            loading = false
            failed = true
        }
    }

    fun close() {
        if (closed) return
        closed = true
        subscribed?.let { id -> runCatching { browser?.unsubscribe(id) } }
        subscribed = null
        controller = null
        runCatching { browser?.disconnect() }
        browser = null
    }
}
