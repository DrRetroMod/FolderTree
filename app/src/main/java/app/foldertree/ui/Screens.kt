package app.foldertree.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import app.foldertree.R
import androidx.compose.ui.unit.dp
import app.foldertree.LogViewModel
import app.foldertree.MainActivity
import app.foldertree.Overlay
import app.foldertree.Purpose
import app.foldertree.UiState
import app.foldertree.Updates
import app.foldertree.core.*
import kotlinx.coroutines.delay

enum class Part { WHOLE, CONTROLS, TREE }

@Composable
fun App(s: UiState, vm: LogViewModel, openAccess: () -> Unit, askForFolder: (String) -> Unit, part: Part = Part.WHOLE) {
    if (part == Part.TREE) { TreeScreen(s, vm, askForFolder); return }
    if (!s.access) { Access(openAccess); return }
    BackHandler(s.overlay != null) { vm.back() }
    val config = LocalConfiguration.current
    val landscape = config.screenWidthDp > config.screenHeightDp && config.screenWidthDp >= 640
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        CompositionLocalProvider(LocalReachable provides (s.overlay == null)) {
            when {
                // The small screen, with the tree on the other one.
                part == Part.CONTROLS -> Box(Modifier.fillMaxSize().padding(12.dp), Alignment.TopCenter) {
                    Side(s, vm, Modifier.widthIn(max = 560.dp).fillMaxSize(), hint = "The folder tree is on the other screen.")
                }
                landscape -> Row(Modifier.fillMaxSize().padding(12.dp), Arrangement.spacedBy(12.dp)) {
                    Side(s, vm, Modifier.width(320.dp).fillMaxHeight())
                    Body(s, vm, askForFolder, Modifier.weight(1f), summary = false)
                }
                else -> Column(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).padding(12.dp, 12.dp, 12.dp, 0.dp), Arrangement.spacedBy(10.dp)) {
                        TopBar(s, vm)
                        Body(s, vm, askForFolder, Modifier.weight(1f), summary = true)
                    }
                    BottomBar(s, vm)
                }
            }
        }
        when (val o = s.overlay) {
            is Overlay.Browse -> Browse(o, s, vm, askForFolder)
            Overlay.Settings -> Settings(s, vm, askForFolder)
            Overlay.Update -> Update(vm)
            null -> Unit
        }
    }
}

/** First run. Also shown if access is turned off later. */
@Composable
private fun Access(openAccess: () -> Unit) {
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp, 12.dp), Alignment.Center) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
            Wordmark()
            Label("Let FolderTree read your folders", size = 24, bold = true, lines = 2)
            Label("To map any folder and save logs where you choose, turn on All files access, then come back here. FolderTree only reads, apart from the logs it saves. It only goes online to check for its own updates.", color = Muted, size = 15, lines = 6)
            Action("Open the setting", Modifier.fillMaxWidth().focusRequester(firstFocus(Unit)), onClick = openAccess)
        }
    }
}

@Composable
fun Wordmark(modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Image(painterResource(R.drawable.mark), null, Modifier.size(40.dp))
    Label("FolderTree", size = 26, bold = true)
}

/** The screen with only the tree on it, when there are two. */
@Composable
private fun TreeScreen(s: UiState, vm: LogViewModel, askForFolder: (String) -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Image(painterResource(R.drawable.mark), null, Modifier.size(28.dp))
            Label(if (s.folder == null) "FolderTree" else s.folderLabel, Modifier.weight(1f), size = 18, bold = true)
            s.root?.let { Label("${Units.counts(it.files, it.folders)} · ${Units.size(it.bytes)}", color = Muted) }
        }
        if (!s.access) Empty("FolderTree", "Use the other screen to get started.")
        else CompositionLocalProvider(LocalReachable provides false) { Body(s, vm, askForFolder, Modifier.weight(1f), summary = false) }
    }
}

/** Everything but the tree, in one column: beside it in landscape, or on its own screen. */
@Composable
private fun Side(s: UiState, vm: LogViewModel, modifier: Modifier, hint: String? = null) {
    Column(modifier, Arrangement.spacedBy(10.dp)) {
        Bar(Modifier.fillMaxWidth(), { vm.browse(Purpose.SOURCE, s.folder?.let(vm::up)) }) {
            Glyph(true)
            Label(if (s.folder == null) "Choose a folder" else s.folderLabel, Modifier.weight(1f, fill = false), bold = true)
            Label("▾", color = Muted)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
            if (s.folder != null) Bar(Modifier.weight(1f), { vm.scan() }) { Label(if (s.scanning) "Mapping" else "Rescan", bold = true) }
            Bar(Modifier.weight(1f), { vm.show(Overlay.Settings) }) { Label("Options", bold = true) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
            Stats(s)
            hint?.let { Label(it, color = Muted, size = 12, lines = 2) }
        }
        s.notice?.let { Label(it, Modifier.fillMaxWidth().clip(Soft).background(Raised).padding(12.dp, 8.dp), Accent, bold = true, lines = 2) }
        Column(Modifier.fillMaxWidth().press { vm.browse(Purpose.DEST, s.dest?.let(vm::up)) }.background(Panel).padding(12.dp, 8.dp)) {
            Label("Saves to · Change", color = Muted, size = 12)
            Label(s.dest?.let(vm::pretty) ?: "Choose when you save", bold = true, lines = 2)
        }
        Action("Save ${s.options.format.label} log", Modifier.fillMaxWidth(), enabled = s.root != null && !s.scanning) { vm.export() }
    }
}

@Composable
private fun Stats(s: UiState) {
    val root = s.root
    Column(Modifier.fillMaxWidth().clip(Soft).background(Panel).padding(14.dp, 12.dp), Arrangement.spacedBy(4.dp)) {
        when {
            s.folder == null -> Label("No folder chosen yet", color = Muted)
            root == null -> Label(if (s.error != null) "Couldn't map this folder" else "Mapping · %,d items".format(s.counted), color = Muted)
            else -> {
                Label(Units.size(root.bytes), size = 24, bold = true)
                Label(Units.counts(root.files, root.folders))
                Label("Mapped ${Report.time(s.mappedAt)}", color = Muted, size = 12)
                Label(Report.describe(s.options), color = Muted, size = 12, lines = 3)
            }
        }
        if (s.scanning) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp), Accent, Raised)
    }
}

@Composable
private fun TopBar(s: UiState, vm: LogViewModel) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        Bar(Modifier.weight(1f), { vm.browse(Purpose.SOURCE, s.folder?.let(vm::up)) }) {
            Glyph(true)
            Label(if (s.folder == null) "Choose a folder" else s.folderLabel, Modifier.weight(1f, fill = false), bold = true)
            Label("▾", color = Muted)
        }
        if (s.folder != null) Bar(Modifier, { vm.scan() }) { Label(if (s.scanning) "Mapping" else "Rescan", bold = true) }
        Bar(Modifier, { vm.show(Overlay.Settings) }) { Label("Options", bold = true) }
    }
}

@Composable
private fun Bar(modifier: Modifier, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) = Row(
    modifier.height(44.dp).press(onClick = onClick).background(Raised).padding(horizontal = 12.dp),
    Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically, content,
)

@Composable
private fun Body(s: UiState, vm: LogViewModel, askForFolder: (String) -> Unit, modifier: Modifier, summary: Boolean) {
    Column(modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
        val root = s.root
        when {
            s.folder == null -> Empty("Choose a folder to map", "FolderTree lists every folder and file inside it, with names, sizes and dates, then saves it as a log you can read anywhere.") {
                if (LocalReachable.current) Action("Choose folder") { vm.browse(Purpose.SOURCE, null) }
            }
            s.error != null -> Empty("Couldn't map this folder", s.error) { if (LocalReachable.current) Action("Choose another") { vm.browse(Purpose.SOURCE, null) } }
            root == null -> Empty("Mapping ${s.folderLabel}", if (s.counted == 0) "Starting" else "%,d items so far".format(s.counted))
            else -> {
                if (summary) {
                    Summary(s, root)
                    Box(Modifier.fillMaxWidth().height(4.dp)) {
                        if (s.scanning) LinearProgressIndicator(Modifier.fillMaxWidth(), Accent, Raised)
                    }
                }
                LazyColumn(Modifier.fillMaxSize().clip(Soft).background(Panel), contentPadding = PaddingValues(vertical = 6.dp)) {
                    items(s.lines, key = { it.node.entry.path }) { EntryRow(it, s, vm, askForFolder) }
                }
            }
        }
    }
}

@Composable
private fun Summary(s: UiState, root: Node) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Label("${Units.counts(root.files, root.folders)} · ${Units.size(root.bytes)}", Modifier.weight(1f), bold = true)
        Label("Mapped " + Report.time(s.mappedAt).substringAfter(' ').substringBeforeLast(':'), color = Muted, size = 12)
    }
}

@Composable
private fun Empty(title: String, body: String, action: @Composable () -> Unit = {}) {
    Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
        Label(title, size = 20, bold = true, lines = 2)
        Label(body, color = Muted, lines = 5)
        action()
    }
}

private val Step = 16.dp

/** One file or folder, with branch lines drawn to it so the structure reads like the saved log. */
@Composable
private fun EntryRow(line: Line, s: UiState, vm: LogViewModel, askForFolder: (String) -> Unit) {
    val n = line.node
    val e = n.entry
    val root = line.depth == 0
    val canAsk = e.unreadable && vm.storage.isPrivate(e.path)
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min)
            .then(if (canAsk) Modifier.press { askForFolder(e.path) } else Modifier.ring())
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Guides(line.guide, Modifier.fillMaxHeight())
        Row(Modifier.weight(1f).padding(vertical = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Glyph(e.folder, dim = e.unreadable)
            Column(Modifier.weight(1f)) {
                Label(if (root) s.folderLabel else e.name, bold = e.folder)
                val details = when {
                    e.unreadable -> if (canAsk) "Android keeps this private · Tap to give access" else "No access"
                    root -> vm.pretty(e.path)
                    e.folder && !wide -> "${Units.counts(n.files, n.folders)} · ${Report.time(e.modified).dropLast(3)}"
                    e.folder -> Units.counts(n.files, n.folders)
                    !wide -> Report.time(e.modified).dropLast(3)
                    else -> null
                }
                details?.let { Label(it, color = if (canAsk) Caution else Muted, size = 12) }
            }
            if (wide) Label(Report.time(e.modified).dropLast(3), Modifier.width(118.dp), Muted, 12)
            Label(Units.size(n.bytes), Modifier.width(76.dp), if (e.folder) Ink else Muted, 13)
        }
    }
}

/** A focus ring for rows that do nothing, so a gamepad can still scroll through them. */
private fun Modifier.ring() = composed {
    var focused by remember { mutableStateOf(false) }
    onFocusChanged { focused = it.isFocused }.then(if (focused) Modifier.border(2.dp, Ink, Soft) else Modifier).focusable()
}

/** Draws the "│   ├── └── " of a row as lines that join up with the rows above and below. */
@Composable
private fun Guides(guide: String, modifier: Modifier) {
    val parts = guide.chunked(4)
    if (parts.isEmpty()) return
    Canvas(modifier.width(Step * parts.size)) {
        val step = Step.toPx()
        val color = Muted.copy(alpha = 0.45f)
        val stroke = 1.5.dp.toPx()
        parts.forEachIndexed { i, part ->
            val x = step * i + step / 2
            val mid = size.height / 2
            when (part[0]) {
                '│' -> drawLine(color, Offset(x, 0f), Offset(x, size.height), stroke)
                '├' -> { drawLine(color, Offset(x, 0f), Offset(x, size.height), stroke); drawLine(color, Offset(x, mid), Offset(x + step / 2, mid), stroke) }
                '└' -> { drawLine(color, Offset(x, 0f), Offset(x, mid), stroke); drawLine(color, Offset(x, mid), Offset(x + step / 2, mid), stroke) }
            }
        }
    }
}

@Composable
private fun BottomBar(s: UiState, vm: LogViewModel) {
    Column(Modifier.fillMaxWidth().background(Panel)) {
        s.notice?.let { Label(it, Modifier.fillMaxWidth().background(Raised).padding(14.dp, 8.dp), Accent, bold = true, lines = 2) }
        Row(Modifier.fillMaxWidth().padding(12.dp, 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f).press { vm.browse(Purpose.DEST, s.dest?.let(vm::up)) }.padding(8.dp, 4.dp)) {
                Label("Saves to · Change", color = Muted, size = 12)
                Label(s.dest?.let(vm::pretty) ?: "Choose when you save", bold = true)
            }
            Action("Save ${s.options.format.label} log", enabled = s.root != null && !s.scanning) { vm.export() }
        }
    }
}

@Composable
private fun Settings(s: UiState, vm: LogViewModel, askForFolder: (String) -> Unit) {
    val o = s.options
    val first = firstFocus(Overlay.Settings)
    Sheet({ vm.show(null) }) {
        Label("Options", size = 20, bold = true)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            Option("Show") {
                Choice("Folders and files", o.show == Show.ALL, Modifier.weight(1.4f).focusRequester(first)) { vm.setOptions(o.copy(show = Show.ALL)) }
                Choice("Folders only", o.show == Show.FOLDERS, Modifier.weight(1f)) { vm.setOptions(o.copy(show = Show.FOLDERS)) }
            }
            Option("Hidden items") {
                Choice("Leave out", !o.hidden, Modifier.weight(1f)) { vm.setOptions(o.copy(hidden = false)) }
                Choice("Include", o.hidden, Modifier.weight(1f)) { vm.setOptions(o.copy(hidden = true)) }
            }
            Option("Levels") {
                listOf(0 to "All", 1 to "1", 2 to "2", 3 to "3", 5 to "5").forEach { (d, t) -> Choice(t, o.depth == d, Modifier.weight(1f)) { vm.setOptions(o.copy(depth = d)) } }
            }
            Option("Sort by") {
                Sort.entries.forEach { v -> Choice(v.label, o.sort == v, Modifier.weight(1f)) { vm.setOptions(o.copy(sort = v)) } }
            }
            Option("Log format") {
                Format.entries.forEach { v -> Choice(v.label, o.format == v, Modifier.weight(1f)) { vm.setOptions(o.copy(format = v)) } }
            }
            if (s.hasSecond) Option("Screens") {
                Choice("One", !s.useSecond, Modifier.weight(1f)) { vm.setUseSecond(false) }
                Choice("Two", s.useSecond, Modifier.weight(1f)) { vm.setUseSecond(true) }
                if (s.useSecond) Choice("Swap", false, Modifier.weight(1f)) { vm.swapScreens() }
            }
            val updates by Updates.state.collectAsState()
            Option("Updates") {
                Choice("Automatic", updates.automatic, Modifier.weight(1f)) { Updates.setAutomatic(true) }
                Choice("Off", !updates.automatic, Modifier.weight(1f)) { Updates.setAutomatic(false) }
            }
            Option("") {
                val phase = updates.phase
                val text = when (phase) {
                    Updates.Phase.Idle -> "Check for updates (${Updates.version})"
                    Updates.Phase.Checking -> "Checking…"
                    Updates.Phase.UpToDate -> "Up to date (${Updates.version})"
                    is Updates.Phase.Downloading -> "Downloading ${phase.version}…"
                    is Updates.Phase.Ready -> "Install ${phase.version} and restart"
                    is Updates.Phase.Installing -> "Installing ${phase.version}…"
                    is Updates.Phase.Failed -> phase.reason
                }
                Choice(text, phase is Updates.Phase.Ready, Modifier.weight(1f)) { if (phase is Updates.Phase.Ready) vm.show(Overlay.Update) else Updates.checkNow() }
            }
            Option("Saves to") {
                Choice(s.dest?.let(vm::pretty) ?: "Not chosen yet", false, Modifier.weight(1f)) { vm.browse(Purpose.DEST, s.dest?.let(vm::up)) }
            }
            val primary = vm.storage.volumes.firstOrNull()?.first?.path
            if (primary != null) Option("Android folders") {
                listOf("data", "obb").forEach { name ->
                    val path = "$primary/Android/$name"
                    Choice(if (vm.storage.hasGrant(path)) "$name ✓" else "Allow $name", false, Modifier.weight(1f)) { askForFolder(path) }
                }
            }
            Label(
                "Android/data and Android/obb are closed to apps, even with All files access. Allow opens Android's folder picker: choose Use this folder there. On Android 13 and later it may only allow one app's folder inside them at a time.",
                color = Muted, size = 12, lines = 6,
            )
        }
        Action("Done", Modifier.fillMaxWidth()) { vm.show(null) }
    }
}

@Composable
private fun Update(vm: LogViewModel) {
    val phase = Updates.state.collectAsState().value.phase
    val context = LocalContext.current
    // Watched, as the setting opens on the main screen while this may be on the other.
    var restarts by remember { mutableStateOf(Updates.canRestart(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            val now = Updates.canRestart(context)
            // Just allowed, so carry on with the update.
            if (now && !restarts && Updates.state.value.automatic) Updates.install()
            restarts = now
        }
    }
    val version = (phase as? Updates.Phase.Ready)?.version ?: (phase as? Updates.Phase.Installing)?.version
    val ready = phase is Updates.Phase.Ready
    val first = firstFocus(ready)
    Sheet({ vm.back() }) {
        Label(
            when (phase) {
                is Updates.Phase.Installing -> "Installing FolderTree $version"
                is Updates.Phase.Failed -> phase.reason
                else -> if (version == null) "No update waiting" else "FolderTree $version is ready"
            }, size = 20, bold = true, lines = 2,
        )
        if (version != null) Label(
            if (restarts) "It closes to install, then opens again by itself."
            else "Choose Allow restart and turn it on, and updates install and reopen FolderTree by themselves from now on. Without it, you open FolderTree yourself after each update.",
            color = Muted, lines = 5,
        )
        if (ready && !restarts) Action("Allow restart", Modifier.fillMaxWidth().focusRequester(first)) { MainActivity.now?.openRestartSetting() }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            Action(if (ready) "Later" else if (version != null) "Cancel" else "Close", Modifier.weight(1f).then(if (ready) Modifier else Modifier.focusRequester(first)), primary = false) { vm.back() }
            if (ready) Action(if (restarts) "Install and restart" else "Install", Modifier.weight(1.4f).then(if (restarts) Modifier.focusRequester(first) else Modifier), primary = restarts) { Updates.install() }
        }
    }
}

@Composable
private fun Option(name: String, choices: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    Label(name, Modifier.width(104.dp), Muted, lines = 2)
    choices()
}

@Composable
private fun Browse(o: Overlay.Browse, s: UiState, vm: LogViewModel, askForFolder: (String) -> Unit) {
    val dir = o.dir
    val folders = remember(dir, s.reads) { dir?.let(vm::folders) }
    val first = firstFocus(o)
    Sheet({ vm.back() }) {
        Label(if (o.purpose == Purpose.SOURCE) "Choose a folder to map" else "Choose where logs are saved", size = 20, bold = true, lines = 2)
        Label(dir?.let(vm::pretty) ?: "Storage", color = Muted, lines = 2)
        LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (dir == null) {
                items(vm.storage.volumes, key = { it.first.path }) { (volume, name) ->
                    Pick(name, Modifier.focusRequester(first)) { vm.browse(o.purpose, volume.path) }
                }
            } else {
                item(key = "up") { Pick("‹ Up", Modifier.focusRequester(first), folder = false) { vm.browse(o.purpose, vm.up(dir)) } }
                if (o.purpose == Purpose.DEST) item(key = "new") { Pick("+ New folder here", folder = false) { vm.newFolder(dir) } }
                when {
                    folders == null -> item(key = "closed") {
                        Column(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                            if (vm.storage.isPrivate(dir)) {
                                Warning("Android keeps this folder private. Allow it in Android's folder picker to read it here.")
                                Action("Allow access", Modifier.fillMaxWidth()) { askForFolder(dir) }
                            } else Label("Android won't show what's in this folder.", color = Muted, lines = 2)
                        }
                    }
                    folders.isEmpty() -> item(key = "none") { Label("No folders inside", Modifier.padding(12.dp), Muted) }
                    else -> items(folders, key = { it.path }) { f -> Pick(f.name) { vm.browse(o.purpose, f.path) } }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            Action("Cancel", Modifier.weight(1f), primary = false) { vm.show(null) }
            Action(if (o.purpose == Purpose.SOURCE) "Map this folder" else "Save here", Modifier.weight(1.4f), enabled = dir != null && (o.purpose == Purpose.DEST || folders != null)) {
                dir?.let { vm.pick(o.purpose, it) }
            }
        }
    }
}

@Composable
private fun Pick(text: String, modifier: Modifier = Modifier, folder: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 44.dp).press(onClick = onClick).background(Raised).padding(horizontal = 12.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        if (folder) Glyph(true)
        Label(text, Modifier.weight(1f), bold = !folder)
    }
}
