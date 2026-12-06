package app.foldertree.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Turns a mapped folder into the log that gets saved. */
object Report {
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private val fileStamp = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")

    fun time(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        if (ms <= 0) "-" else stamp.format(Instant.ofEpochMilli(ms).atZone(zone))

    fun fileName(label: String, at: Long, format: Format, zone: ZoneId = ZoneId.systemDefault()): String {
        val safe = label.replace(Regex("[^A-Za-z0-9._-]+"), "-").trim('-').ifEmpty { "folder" }
        return "FolderTree_${safe}_${fileStamp.format(Instant.ofEpochMilli(at).atZone(zone))}.${format.ext}"
    }

    fun describe(o: Options): String = listOf(
        o.show.label,
        if (o.hidden) "hidden items included" else "hidden items left out",
        if (o.depth == 0) "all levels" else "${o.depth} ${if (o.depth == 1) "level" else "levels"} deep",
        "sorted by ${o.sort.label.lowercase()}",
    ).joinToString(" · ")

    fun render(root: Node, label: String, o: Options, at: Long, zone: ZoneId = ZoneId.systemDefault()): String = when (o.format) {
        Format.TEXT -> text(root, label, o, at, zone)
        Format.CSV -> csv(root, zone)
        Format.JSON -> json(root, label, o, at, zone)
    }

    private fun text(root: Node, label: String, o: Options, at: Long, zone: ZoneId) = buildString {
        appendLine("FOLDERTREE LOG")
        appendLine("Folder     $label")
        appendLine("Path       ${root.entry.path}")
        appendLine("Mapped     ${time(at, zone)}")
        appendLine("Contents   ${Units.counts(root.files, root.folders)}, ${Units.size(root.bytes)}")
        appendLine("Showing    ${describe(o)}")
        appendLine()
        appendLine("MODIFIED".padEnd(19) + "  " + "SIZE".padStart(10) + "  NAME")
        Tree.lines(root).forEach { line ->
            val n = line.node
            val e = n.entry
            append(time(e.modified, zone).padEnd(19)).append("  ")
            append(Units.size(n.bytes).padStart(10)).append("  ")
            append(line.guide).append(e.name)
            if (e.folder) {
                append("/")
                if (e.unreadable) append("   [no access]") else append("   [${Units.counts(n.files, n.folders)}]")
            }
            appendLine()
        }
    }

    private fun csv(root: Node, zone: ZoneId) = buildString {
        appendLine("Path,Name,Type,Level,Size (bytes),Size,Modified,Files inside,Folders inside,Note")
        Tree.lines(root).forEach { line ->
            val n = line.node
            val e = n.entry
            listOf(
                e.path, e.name, if (e.folder) "Folder" else "File", line.depth.toString(), n.bytes.toString(), Units.size(n.bytes), time(e.modified, zone),
                if (e.folder) n.files.toString() else "", if (e.folder) n.folders.toString() else "", if (e.unreadable) "No access" else "",
            ).joinTo(this, ",") { cell(it) }
            appendLine()
        }
    }

    private fun cell(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    private fun json(root: Node, label: String, o: Options, at: Long, zone: ZoneId) = buildString {
        append("{\n")
        append("  \"folder\": ").append(quote(label)).append(",\n")
        append("  \"path\": ").append(quote(root.entry.path)).append(",\n")
        append("  \"mapped\": ").append(quote(time(at, zone))).append(",\n")
        append("  \"showing\": ").append(quote(describe(o))).append(",\n")
        append("  \"tree\": ")
        node(root, "  ", zone)
        append("\n}\n")
    }

    private fun StringBuilder.node(n: Node, indent: String, zone: ZoneId) {
        val e = n.entry
        val inner = "$indent  "
        append("{\n")
        append(inner).append("\"name\": ").append(quote(e.name)).append(",\n")
        append(inner).append("\"type\": ").append(quote(if (e.folder) "folder" else "file")).append(",\n")
        append(inner).append("\"size\": ").append(n.bytes).append(",\n")
        append(inner).append("\"sizeText\": ").append(quote(Units.size(n.bytes))).append(",\n")
        append(inner).append("\"modified\": ").append(quote(time(e.modified, zone)))
        if (e.folder) {
            append(",\n").append(inner).append("\"files\": ").append(n.files)
            append(",\n").append(inner).append("\"folders\": ").append(n.folders)
            if (e.unreadable) append(",\n").append(inner).append("\"noAccess\": true")
            append(",\n").append(inner).append("\"children\": [")
            n.children.forEachIndexed { i, c ->
                append(if (i == 0) "\n" else ",\n").append(inner).append("  ")
                node(c, "$inner  ", zone)
            }
            if (n.children.isNotEmpty()) append("\n").append(inner)
            append("]")
        }
        append("\n").append(indent).append("}")
    }

    private fun quote(s: String) = buildString {
        append('"')
        s.forEach { c ->
            when {
                c == '"' -> append("\\\"")
                c == '\\' -> append("\\\\")
                c == '\n' -> append("\\n")
                c == '\t' -> append("\\t")
                c < ' ' -> append(String.format("\\u%04x", c.code))
                else -> append(c)
            }
        }
        append('"')
    }
}
