package app.foldertree

import android.content.Context
import android.net.Uri
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import app.foldertree.core.Item
import java.io.File
import java.nio.file.Files

/**
 * Reads folders. Most are read directly with All files access. Android/data and Android/obb are closed even then,
 * so those are read through access given in Android's own folder picker.
 */
class Storage(private val context: Context) {
    private val manager = context.getSystemService(StorageManager::class.java)
    private val resolver = context.contentResolver

    /** Internal storage and any SD cards, with their names. */
    val volumes: List<Pair<File, String>>
        get() = manager.storageVolumes.mapNotNull { v -> v.directory?.let { it to v.getDescription(context) } }

    fun volumeName(path: String): String? = volumes.firstOrNull { it.first.path == path }?.second

    /** The picker's ID for a path, like "primary:Android/data" for /storage/emulated/0/Android/data. */
    private fun docId(path: String): String? {
        val volume = manager.storageVolumes.firstOrNull { v -> v.directory?.path?.let { path == it || path.startsWith("$it/") } == true } ?: return null
        val rel = path.removePrefix(volume.directory!!.path).trim('/')
        val id = if (volume.isPrimary) "primary" else volume.uuid ?: return null
        return "$id:$rel"
    }

    /** True inside Android/data or Android/obb, which Android keeps private. */
    fun isPrivate(path: String): Boolean {
        val rel = docId(path)?.substringAfter(':') ?: return false
        return PRIVATE.any { rel == it || rel.startsWith("$it/") }
    }

    /** Access given earlier in the picker that covers this path. */
    private fun grantFor(path: String): Uri? {
        val id = docId(path) ?: return null
        return resolver.persistedUriPermissions.filter { it.isReadPermission && it.uri.authority == AUTHORITY }.map { it.uri }.firstOrNull { uri ->
            val top = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return@firstOrNull false
            id == top || id.startsWith(if (top.endsWith(":")) top else "$top/")
        }
    }

    fun hasGrant(path: String) = grantFor(path) != null

    /** Where the picker should open, so the right folder is already showing. */
    fun pickerStart(path: String): Uri? = docId(path)?.let { DocumentsContract.buildDocumentUri(AUTHORITY, it) }

    /** Keeps access from the picker after the app closes. */
    fun keep(uri: Uri) = runCatching {
        resolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }.isSuccess

    fun exists(path: String) = File(path).isDirectory || (isPrivate(path) && hasGrant(path))

    fun item(path: String): Item {
        val f = File(path)
        return Item(volumeName(path) ?: f.name, path, true, 0, f.lastModified())
    }

    /** What's in a folder, or null if Android won't show it. */
    fun list(path: String): List<Item>? {
        if (isPrivate(path)) grantFor(path)?.let { uri -> picked(uri, docId(path)!!, path)?.let { return it } }
        val files = File(path).listFiles() ?: return null
        // Android shows these two as empty rather than refusing.
        if (files.isEmpty() && docId(path)?.substringAfter(':') in PRIVATE) return null
        return files.map { f ->
            val folder = f.isDirectory && !Files.isSymbolicLink(f.toPath())
            Item(f.name, f.path, folder, if (folder) 0 else f.length(), f.lastModified())
        }
    }

    private fun picked(tree: Uri, id: String, path: String): List<Item>? = runCatching {
        val columns = arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED)
        resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, id), columns, null, null, null)?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val name = c.getString(0) ?: continue
                    val folder = c.getString(1) == Document.MIME_TYPE_DIR
                    add(Item(name, "$path/$name", folder, if (folder || c.isNull(2)) 0 else c.getLong(2), if (c.isNull(3)) 0 else c.getLong(3)))
                }
            }
        }
    }.getOrNull()

    companion object {
        private const val AUTHORITY = "com.android.externalstorage.documents"
        private val PRIVATE = listOf("Android/data", "Android/obb")
    }
}
