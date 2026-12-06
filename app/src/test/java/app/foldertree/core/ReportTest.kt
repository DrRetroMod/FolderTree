package app.foldertree.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class ReportTest {
    private val utc = ZoneOffset.UTC

    private fun file(path: String, bytes: Long) = Entry(path.substringAfterLast('/'), path, false, bytes, 1_700_000_000_000, emptyList())
    private fun dir(path: String, vararg kids: Entry) = Entry(path.substringAfterLast('/'), path, true, 0, 1_700_000_000_000, kids.toList())

    private val sample = dir(
        "/r/ROMs",
        dir("/r/ROMs/gba", file("/r/ROMs/gba/b.gba", 2_000_000), file("/r/ROMs/gba/a.gba", 500)),
        file("/r/ROMs/readme.txt", 1_500),
        dir("/r/ROMs/.cache", file("/r/ROMs/.cache/x", 9)),
    )

    @Test fun totalsLeaveOutHiddenItems() {
        val n = Tree.shape(sample, Options())
        assertEquals(3, n.files)
        assertEquals(1, n.folders)
        assertEquals(2_002_000L, n.bytes)
    }

    @Test fun treeHasBranchLines() {
        val text = Report.render(Tree.shape(sample, Options()), "ROMs", Options(), 1_700_000_000_000, utc)
        assertTrue(text, text.contains("├── gba/   [0 folders, 2 files]"))
        assertTrue(text, text.contains("│   ├── a.gba"))
        assertTrue(text, text.contains("│   └── b.gba"))
        assertTrue(text, text.contains("└── readme.txt"))
        assertTrue(text, text.contains("2.00 MB"))
    }

    @Test fun depthAndFoldersOnlyKeepTotals() {
        val o = Options(show = Show.FOLDERS, depth = 1)
        val lines = Tree.lines(Tree.shape(sample, o)).map { it.guide + it.node.entry.name }
        assertEquals(listOf("ROMs", "└── gba"), lines)
        assertEquals(2, Tree.shape(sample, o).children[0].files)
    }

    @Test fun scannerMarksUnreadableFolders() {
        val listings = mapOf("/a" to listOf(Item("b", "/a/b", true, 0, 0), Item("c.txt", "/a/c.txt", false, 5, 0)))
        val e = Scanner.scan(Item("a", "/a", true, 0, 0), { listings[it] })
        assertEquals(false, e.unreadable)
        assertEquals(true, e.children.first { it.name == "b" }.unreadable)
    }

    @Test fun csvQuotesCommasAndJsonEscapes() {
        val odd = dir("/r", file("/r/a,\"b\".txt", 1))
        val csv = Report.render(Tree.shape(odd, Options()), "r", Options(format = Format.CSV), 0, utc)
        assertTrue(csv, csv.contains("\"a,\"\"b\"\".txt\""))
        val json = Report.render(Tree.shape(odd, Options()), "r", Options(format = Format.JSON), 0, utc)
        assertTrue(json, json.contains("\"name\": \"a,\\\"b\\\".txt\""))
    }

    @Test fun sizes() {
        assertEquals("999 B", Units.size(999))
        assertEquals("1.50 KB", Units.size(1_500))
        assertEquals("4.20 GB", Units.size(4_200_000_000))
    }
}
