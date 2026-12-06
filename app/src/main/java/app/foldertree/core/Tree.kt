package app.foldertree.core

import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

/** One file or folder as a listing gives it. */
class Item(val name: String, val path: String, val folder: Boolean, val bytes: Long, val modified: Long)

/** One file or folder as found on disk, before anything is left out. */
class Entry(
    val name: String,
    val path: String,
    val folder: Boolean,
    val bytes: Long,
    val modified: Long,
    val children: List<Entry>,
    /** A folder Android wouldn't let us look inside. */
    val unreadable: Boolean = false,
) {
    val hidden get() = name.startsWith(".")
}

object Scanner {
    /** Walks everything under [root]. [list] gives a folder's contents, or null where it can't be read. */
    fun scan(root: Item, list: (String) -> List<Item>?, progress: (Int) -> Unit = {}, active: () -> Boolean = { true }): Entry {
        var count = 0
        fun visit(item: Item): Entry {
            if (++count % 250 == 0) {
                if (!active()) throw CancellationException()
                progress(count)
            }
            if (!item.folder) return Entry(item.name, item.path, false, item.bytes, item.modified, emptyList())
            val inside = list(item.path)
            return Entry(item.name, item.path, true, 0, item.modified, inside?.map { visit(it) }.orEmpty(), inside == null)
        }
        return visit(root).also { progress(count) }
    }
}

enum class Show(val label: String) { ALL("Folders and files"), FOLDERS("Folders only") }
enum class Sort(val label: String) { NAME("Name"), SIZE("Size"), DATE("Date") }
enum class Format(val ext: String, val label: String) { TEXT("txt", "Text"), CSV("csv", "CSV"), JSON("json", "JSON") }

data class Options(
    val show: Show = Show.ALL,
    val hidden: Boolean = false,
    /** How many levels below the chosen folder are listed. 0 lists them all. */
    val depth: Int = 0,
    val sort: Sort = Sort.NAME,
    val format: Format = Format.TEXT,
)

/** A file or folder with what's left out removed. Totals always count everything inside, even what isn't listed. */
class Node(val entry: Entry, val bytes: Long, val files: Int, val folders: Int, val children: List<Node>)

/** One row of the tree, with the branch lines that lead to it. */
class Line(val node: Node, val depth: Int, val guide: String)

object Tree {
    fun shape(root: Entry, o: Options): Node = node(root, 0, o)

    private fun node(e: Entry, level: Int, o: Options): Node {
        if (!e.folder) return Node(e, e.bytes, 0, 0, emptyList())
        val kids = e.children.filter { o.hidden || !it.hidden }.map { node(it, level + 1, o) }
        val listed = if (o.depth == 0 || level < o.depth) kids.filter { o.show == Show.ALL || it.entry.folder }.sortedWith(order(o.sort)) else emptyList()
        return Node(
            e,
            kids.sumOf { it.bytes },
            kids.sumOf { if (it.entry.folder) it.files else 1 },
            kids.sumOf { if (it.entry.folder) it.folders + 1 else 0 },
            listed,
        )
    }

    private fun order(sort: Sort): Comparator<Node> {
        val name = compareBy<Node> { it.entry.name.lowercase() }
        return when (sort) {
            Sort.NAME -> compareBy<Node> { !it.entry.folder }.then(name)
            Sort.SIZE -> compareByDescending<Node> { it.bytes }.then(name)
            Sort.DATE -> compareByDescending<Node> { it.entry.modified }.then(name)
        }
    }

    fun lines(root: Node): List<Line> {
        val out = ArrayList<Line>()
        out += Line(root, 0, "")
        fun walk(n: Node, depth: Int, lead: String) {
            n.children.forEachIndexed { i, c ->
                val last = i == n.children.lastIndex
                out += Line(c, depth, lead + if (last) "└── " else "├── ")
                walk(c, depth + 1, lead + if (last) "    " else "│   ")
            }
        }
        walk(root, 1, "")
        return out
    }
}

object Units {
    /** In 1000s, as Android's own Files app counts. */
    fun size(bytes: Long): String {
        if (bytes < 1000) return "$bytes B"
        var v = bytes.toDouble()
        var unit = -1
        val units = listOf("KB", "MB", "GB", "TB")
        while (v >= 1000 && unit < units.lastIndex) { v /= 1000; unit++ }
        val pattern = if (v < 10) "%.2f %s" else if (v < 100) "%.1f %s" else "%.0f %s"
        return String.format(Locale.US, pattern, v, units[unit])
    }

    fun counts(files: Int, folders: Int): String =
        "${plural(folders, "folder")}, ${plural(files, "file")}"

    fun plural(n: Int, word: String) = String.format(Locale.US, "%,d %s", n, if (n == 1) word else word + "s")
}
