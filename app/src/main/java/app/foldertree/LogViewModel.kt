package app.foldertree

import android.app.Application
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.foldertree.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import java.io.File

enum class Purpose { SOURCE, DEST }

sealed interface Overlay {
    /** Choosing a folder. A null [dir] lists the storage volumes. */
    data class Browse(val purpose: Purpose, val dir: String?) : Overlay
    data object Settings : Overlay
    /** A new version is ready, or being installed. */
    data object Update : Overlay
}

data class UiState(
    val access: Boolean = false,
    val folder: String? = null,
    val folderLabel: String = "",
    val dest: String? = null,
    val options: Options = Options(),
    val scanning: Boolean = false,
    /** A log is being written. */
    val saving: Boolean = false,
    val counted: Int = 0,
    val root: Node? = null,
    val lines: List<Line> = emptyList(),
    val mappedAt: Long = 0,
    val error: String? = null,
    val overlay: Overlay? = null,
    val notice: String? = null,
    /** Goes up after access changes, so folder lists read again. */
    val reads: Int = 0,
    /** Chosen in Options: use both screens when there are two. */
    val useSecond: Boolean = true,
    /** Goes up each time Options asks for two screens, to bring the other one back if something covers it. */
    val secondAsks: Int = 0,
    /** With two screens, whether the controls are on the other screen rather than this app's own. */
    val controlsOnSecond: Boolean = true,
    /** Two screens are in use right now. */
    val dual: Boolean = false,
    /** There's a second screen to use. */
    val hasSecond: Boolean = false,
    /** The logo, shown for a moment each time the app opens. */
    val splash: Boolean = true,
    /** True the very first time the app is opened, when the logo stays a little longer. */
    val firstLaunch: Boolean = false,
)

class LogViewModel(app: Application) : AndroidViewModel(app) {
    val storage = Storage(app)
    private val prefs = app.getSharedPreferences("foldertree", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state = _state.asStateFlow()

    private var raw: Entry? = null
    private var scanJob: Job? = null
    private var shapeJob: Job? = null
    private var noticeJob: Job? = null
    private var exportAfterPick = false
    private var splashJob: Job? = null

    init {
        // Kept here rather than in the screen, so both screens agree and turning the device doesn't start it again.
        val first = !prefs.getBoolean("launched", false)
        if (first) prefs.edit().putBoolean("launched", true).apply()
        update { copy(firstLaunch = first) }
        splashJob = viewModelScope.launch { delay(if (first) FIRST_SPLASH else SPLASH); endSplash() }
        viewModelScope.launch {
            // Tried once for each version while the app is open, so saying no to Android's question isn't asked again straight away.
            var tried: String? = null
            combine(_state, Updates.state) { s, u ->
                (u.phase as? Updates.Phase.Ready)?.version?.takeIf { u.automatic && s.access && !s.splash && !s.scanning && !s.saving && s.overlay == null }
            }.distinctUntilChanged().collect { version ->
                if (version == null || version == tried) return@collect
                tried = version
                show(Overlay.Update)
                // Without this permission it would close and not come back, so ask first.
                if (Updates.canRestart(getApplication())) Updates.install()
            }
        }
    }

    /** Also when the logo is tapped or a button pressed, so it never holds anyone up. */
    fun endSplash() { splashJob?.cancel(); update { copy(splash = false) } }

    private fun update(change: UiState.() -> UiState) = _state.update(change)

    private fun load(): UiState {
        val o = Options(
            show = enumOr(prefs.getString("show", null), Show.ALL),
            hidden = prefs.getBoolean("hidden", false),
            depth = prefs.getInt("depth", 0),
            sort = enumOr(prefs.getString("sort", null), Sort.NAME),
            format = enumOr(prefs.getString("format", null), Format.TEXT),
        )
        val folder = prefs.getString("folder", null)
        return UiState(folder = folder, folderLabel = folder?.let(::label).orEmpty(), dest = prefs.getString("dest", null), options = o,
            useSecond = prefs.getBoolean("useSecond", true), controlsOnSecond = prefs.getBoolean("controlsOnSecond", true))
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, fallback: T) = enumValues<T>().firstOrNull { it.name == name } ?: fallback

    fun label(path: String) = storage.volumeName(path) ?: File(path).name

    /** A path as people see it, without /storage/emulated/0. */
    fun pretty(path: String): String {
        storage.volumes.forEach { (dir, name) -> if (path == dir.path) return name; if (path.startsWith(dir.path + "/")) return "$name/" + path.removePrefix(dir.path + "/") }
        return path
    }

    fun refreshAccess() {
        val now = Environment.isExternalStorageManager()
        val was = state.value.access
        update { copy(access = now) }
        if (now && !was && raw == null && state.value.folder != null) scan()
    }

    fun scan() {
        val folder = state.value.folder ?: return
        scanJob?.cancel()
        if (!storage.exists(folder)) {
            update { copy(error = "That folder isn't there any more, or Android won't show it.", root = null, lines = emptyList(), scanning = false) }
            return
        }
        update { copy(scanning = true, counted = 0, error = null) }
        scanJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { Scanner.scan(storage.item(folder), storage::list, { n -> update { copy(counted = n) } }, { isActive }) }
            }
            result.onSuccess { raw = it; update { copy(mappedAt = System.currentTimeMillis()) }; reshape() }
                .onFailure { if (it !is CancellationException) update { copy(error = "Couldn't map this folder: ${it.message}") } }
            update { copy(scanning = false) }
        }
    }

    private fun reshape() {
        val entry = raw ?: return
        val o = state.value.options
        shapeJob?.cancel()
        shapeJob = viewModelScope.launch {
            val (node, lines) = withContext(Dispatchers.Default) { Tree.shape(entry, o).let { it to Tree.lines(it) } }
            update { copy(root = node, lines = lines) }
        }
    }

    fun setOptions(o: Options) {
        update { copy(options = o) }
        prefs.edit().putString("show", o.show.name).putBoolean("hidden", o.hidden).putInt("depth", o.depth)
            .putString("sort", o.sort.name).putString("format", o.format.name).apply()
        reshape()
    }

    fun setUseSecond(on: Boolean) { prefs.edit().putBoolean("useSecond", on).apply(); update { copy(useSecond = on, secondAsks = if (on) secondAsks + 1 else secondAsks) } }

    fun swapScreens() { val now = !state.value.controlsOnSecond; prefs.edit().putBoolean("controlsOnSecond", now).apply(); update { copy(controlsOnSecond = now) } }

    fun setDual(dual: Boolean, hasSecond: Boolean) = update { copy(dual = dual, hasSecond = hasSecond) }

    fun show(overlay: Overlay?) = update { copy(overlay = overlay) }

    fun browse(purpose: Purpose, dir: String?) = show(Overlay.Browse(purpose, dir))

    /** Back closes what's open, or goes up a folder while choosing one. Returns false when there's nothing to close. */
    fun back(): Boolean {
        val o = state.value.overlay ?: return false
        if (o is Overlay.Browse && o.dir != null) browse(o.purpose, up(o.dir))
        else { if (o is Overlay.Update) Updates.cancel(); exportAfterPick = false; show(null) }
        return true
    }

    /** The folder above, or null at the top of a volume. */
    fun up(dir: String): String? = if (storage.volumes.any { it.first.path == dir }) null else File(dir).parent

    fun folders(dir: String): List<Item>? = storage.list(dir)?.filter { it.folder }?.sortedBy { it.name.lowercase() }

    fun pick(purpose: Purpose, dir: String) {
        when (purpose) {
            Purpose.SOURCE -> {
                prefs.edit().putString("folder", dir).apply()
                raw = null
                update { copy(folder = dir, folderLabel = label(dir), root = null, lines = emptyList(), overlay = null) }
                scan()
            }
            Purpose.DEST -> {
                if (!File(dir).canWrite()) { notice("Logs can't be saved there. Choose another folder."); return }
                prefs.edit().putString("dest", dir).apply()
                update { copy(dest = dir, overlay = null) }
                if (exportAfterPick) { exportAfterPick = false; export() } else notice("Logs will be saved in ${pretty(dir)}")
            }
        }
    }

    fun newFolder(dir: String) {
        val made = generateSequence(1) { it + 1 }.map { File(dir, if (it == 1) "FolderTree Logs" else "FolderTree Logs $it") }.first { !it.exists() }
        if (made.mkdir()) browse(Purpose.DEST, made.path) else notice("Couldn't make a folder there.")
    }

    /** After the picker gives access to a private folder. */
    fun granted(ok: Boolean) {
        update { copy(reads = reads + 1) }
        if (!ok) { notice("Android didn't give access to that folder."); return }
        notice("Access given")
        if (state.value.folder != null) scan()
    }

    fun export() {
        val s = state.value
        val root = s.root ?: return
        val dest = s.dest?.takeIf { File(it).isDirectory }
        if (dest == null) { exportAfterPick = true; browse(Purpose.DEST, null); return }
        update { copy(saving = true) }
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    File(dest, Report.fileName(s.folderLabel, s.mappedAt, s.options.format)).apply {
                        writeText(Report.render(root, s.folderLabel, s.options, s.mappedAt))
                    }
                }
            }
            update { copy(saving = false) }
            saved.onSuccess {
                // So it shows up straight away over USB.
                MediaScannerConnection.scanFile(getApplication(), arrayOf(it.path), null, null)
                notice("Saved ${it.name}")
            }.onFailure { notice("Couldn't save the log: ${it.message}") }
        }
    }

    fun notice(text: String) {
        noticeJob?.cancel()
        update { copy(notice = text) }
        noticeJob = viewModelScope.launch { delay(4000); update { copy(notice = null) } }
    }

    companion object {
        const val SPLASH = 2000L
        const val FIRST_SPLASH = 4000L
    }
}
