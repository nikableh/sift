package moe.nikableh.sift

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.Executors

/** [color] indexes the folder palette and stays with the folder when the buttons are rearranged */
class Dest(val path: String, var label: String, val color: Int)

/** Settings and the queue of planned moves. Touch it from the main thread only. */
object Store {
    const val ORDER_NEWEST = 0
    const val ORDER_OLDEST = 1
    const val ORDER_NAME = 2

    private const val MAX_JOURNALS = 20

    private lateinit var dir: File
    private var configLoaded = false
    private val io = Executors.newSingleThreadExecutor()

    /** Albums to sort, in the order they were added. */
    val sources = ArrayList<String>()

    /**
     * Albums a Move emptied. They stay in [sources] and are still read, so one that holds photos
     * again leaves this set by itself
     */
    val sorted = HashSet<String>()

    /** Albums a Move took photos from since the last read. That read tells which of them are empty now */
    private val movedFrom = HashSet<String>()

    /** The settings come from a version that kept neither set, so only the journals know what was moved. */
    var sortedUnknown = false
        private set
    var recursive = false
    var order = ORDER_NEWEST
    val dests = ArrayList<Dest>()
    var lastPath: String? = null

    /** The position when the app last left the screen, and the order of the list it was in, or -1 for none yet. */
    var lastIndex = 0
    var lastOrder = -1
    var lastPickerDir: String? = null

    /** Tells a first launch from photo access that was refused. */
    var askedPhotos = false

    /**
     * Set once Media management was on or skipped. From then on a switch that is off only gets a card on Home
     * instead of the setup screen
     */
    var accessSetUp = false

    /** Videos start without sound until the user turns it on, and the choice is kept. */
    var videoMuted = true

    /**
     * Photo path to its destination folder paths, never an empty list. With more than one, Move
     * copies the photo into all but the last and moves it into that one. Nothing on disk changes until Move
     */
    var pending = LinkedHashMap<String, List<String>>()
        private set

    /**
     * False until [useQueue] has the log in. Until then [pending] is empty, and a change to it
     * would be lost when the read one replaces it
     */
    var ready = false
        private set

    /** Bumped whenever the photo list has to be scanned again. */
    var scanVersion = 0

    private val configFile get() = File(dir, "config.json")
    private val pendingFile get() = File(dir, "pending.log")
    private val journalDir get() = File(dir, "journals")
    private val runningFile get() = File(dir, "running")

    /** Reads the settings. The queue log can hold 200,000 lines, so it comes separately from [readQueue] */
    fun init(ctx: Context) {
        if (configLoaded) return
        dir = ctx.applicationContext.filesDir
        loadConfig()
        configLoaded = true
    }

    /**
     * Parses the log into a new map and rewrites it when it holds removals, overrides or a torn
     * line. It touches no shared state, so it can run off the main thread, where a big queue would
     * take seconds
     */
    fun readQueue(): LinkedHashMap<String, List<String>> {
        val pending = LinkedHashMap<String, List<String>>()
        val lines = readLines(pendingFile) { a ->
            val dests = (1 until a.length()).map { a.optString(it) }.filter { it.isNotEmpty() }
            if (dests.isEmpty()) pending.remove(a.getString(0)) else pending[a.getString(0)] = dests
        }
        // One line per entry means nothing to drop, and rewriting a big queue anyway costs seconds.
        // A file torn right before its last newline still parses, but the next append would join
        // that line, so it gets rewritten too. Nothing else writes the log before [useQueue]
        if (lines >= 0 && (lines != pending.size || !endsWithNewline(pendingFile))) {
            writeAtomic(pendingFile, pendingText(pending))
        }
        // Left by versions that could skip photos
        File(dir, "skipped.log").delete()
        return pending
    }

    /** A Move or an undo whose process died under it. [moved] counts the photos its journal lists. */
    class Interrupted(val journal: File, val undo: Boolean, val moved: Int)

    /**
     * Names the journal of the run about to start. Written at once instead of queued, because the
     * process may die before a queued write lands
     */
    fun markRunning(journal: File, undo: Boolean) {
        try {
            runningFile.writeText(mark(journal, undo))
        } catch (e: Exception) {
        }
    }

    /**
     * Queued behind [compactPending], so the mark is gone only once the settled queue is on disk.
     * By then the next run may have put its own mark there, and that one stays
     */
    fun clearRunning(journal: File, undo: Boolean) {
        val mine = mark(journal, undo)
        io.execute {
            try {
                if (runningFile.readText() == mine) runningFile.delete()
            } catch (e: Exception) {
            }
        }
    }

    private fun mark(journal: File, undo: Boolean) = (if (undo) "undo" else "move") + "\n" + journal.name

    /**
     * Start-up, off the main thread, on the map [readQueue] returned. A Move cut short had no
     * chance to drop what it moved from the queue, so its journal does that here
     */
    fun recover(ctx: Context, pending: LinkedHashMap<String, List<String>>): Interrupted? {
        val mark = try {
            runningFile.readLines()
        } catch (e: Exception) {
            return null
        }
        val journal = File(journalDir, mark.getOrNull(1) ?: return null)
        val undo = mark[0] == "undo"
        if (!undo) Mover.settle(journal)
        val moves = Mover.readJournal(journal)
        if (!undo) {
            var dropped = false
            for (m in moves) if (dropDest(pending, m.from, m.destDir)) dropped = true
            if (dropped) writeAtomic(pendingFile, pendingText(pending))
            // The run tells MediaStore at its end, which it never reached
            Mover.rescan(ctx, moves.flatMap { listOf(it.from, it.to) })
        }
        runningFile.delete()
        return Interrupted(journal, undo, moves.size)
    }

    /** Main thread: takes over what [readQueue] read. */
    /** Takes one folder off a photo, and the photo off the queue with its last folder. */
    fun dropDest(pending: MutableMap<String, List<String>>, path: String, dest: String): Boolean {
        val dests = pending[path] ?: return false
        if (dest !in dests) return false
        if (dests.size == 1) pending.remove(path) else pending[path] = dests - dest
        return true
    }

    fun useQueue(pending: LinkedHashMap<String, List<String>>) {
        this.pending = pending
        ready = true
    }

    /** Counts the lines that aren't blank, or returns -1 when the file can't be read. */
    private fun readLines(file: File, use: (JSONArray) -> Unit): Int {
        var lines = 0
        try {
            file.forEachLine { line ->
                if (line.isBlank()) return@forEachLine
                lines++
                try {
                    use(JSONArray(line))
                } catch (e: Exception) {
                    // A torn last line after a crash is expected, skip it
                }
            }
        } catch (e: Exception) {
            return -1
        }
        return lines
    }

    private fun loadConfig() {
        val json = try {
            JSONObject(configFile.readText())
        } catch (e: Exception) {
            return
        }
        sources.clear()
        val albums = json.optJSONArray("sources")
        if (albums != null) {
            for (i in 0 until albums.length()) albums.optString(i).ifEmpty { null }?.let { sources.add(it) }
        } else {
            // Written by versions that sorted one album at a time
            json.optString("source").ifEmpty { null }?.let { sources.add(it) }
        }
        sortedUnknown = !json.has("sorted")
        readAlbums(json, "sorted", sorted)
        readAlbums(json, "movedFrom", movedFrom)
        recursive = json.optBoolean("recursive")
        order = json.optInt("order", ORDER_NEWEST)
        lastPath = json.optString("lastPath").ifEmpty { null }
        lastIndex = json.optInt("lastIndex")
        lastOrder = json.optInt("lastOrder", -1)
        lastPickerDir = json.optString("lastPickerDir").ifEmpty { null }
        askedPhotos = json.optBoolean("askedPhotos")
        accessSetUp = json.optBoolean("accessSetUp")
        videoMuted = json.optBoolean("videoMuted", true)
        dests.clear()
        val arr = json.optJSONArray("dests") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val d = arr.getJSONObject(i)
            // Older versions coloured each button by its place, which this keeps
            dests.add(Dest(d.getString("path"), d.getString("label"), d.optInt("color", i)))
        }
    }

    private fun readAlbums(json: JSONObject, key: String, into: MutableSet<String>) {
        into.clear()
        val arr = json.optJSONArray(key) ?: return
        for (i in 0 until arr.length()) arr.optString(i).takeIf { it in sources }?.let { into.add(it) }
    }

    /** Called when a Move ends, with the paths it took. A big batch has 100,000 of them */
    fun noteMovedFrom(paths: List<String>) {
        var added = false
        for (path in paths) {
            if (movedFrom.size == sources.size) break
            val album = sources.getOrNull(albumOf(path)) ?: continue
            if (movedFrom.add(album)) added = true
        }
        // The process can be gone before the next read
        if (added) saveConfig()
    }

    /** Called when a read ends, with what each of [albums] holds now. */
    fun settleSorted(albums: List<String>, totals: IntArray) {
        var changed = movedFrom.isNotEmpty()
        albums.forEachIndexed { i, album ->
            if (totals[i] > 0) {
                if (sorted.remove(album)) changed = true
            } else if (album in movedFrom) {
                if (sorted.add(album)) changed = true
            }
        }
        movedFrom.clear()
        if (changed) saveConfig()
    }

    fun forgetRemoved() {
        sorted.retainAll(sources.toSet())
        movedFrom.retainAll(sources.toSet())
    }

    fun saveConfig() {
        val json = JSONObject()
        json.put("sources", JSONArray(sources))
        json.put("sorted", JSONArray(sorted))
        json.put("movedFrom", JSONArray(movedFrom))
        json.put("recursive", recursive)
        json.put("order", order)
        json.put("lastPath", lastPath ?: "")
        json.put("lastIndex", lastIndex)
        json.put("lastOrder", lastOrder)
        json.put("lastPickerDir", lastPickerDir ?: "")
        json.put("askedPhotos", askedPhotos)
        json.put("accessSetUp", accessSetUp)
        json.put("videoMuted", videoMuted)
        val arr = JSONArray()
        for (d in dests) arr.put(JSONObject().put("path", d.path).put("label", d.label).put("color", d.color))
        json.put("dests", arr)
        val text = json.toString()
        io.execute { writeAtomic(configFile, text) }
    }

    /** Appends one decision to the log, so a tap costs the same at 10 or 10000 queued photos. */
    fun setPending(path: String, dests: List<String>) {
        if (dests.isEmpty()) pending.remove(path) else pending[path] = dests
        val line = entryLine(path, dests.ifEmpty { listOf("") })
        io.execute {
            try {
                FileOutputStream(pendingFile, true).use { it.write(line.toByteArray()) }
            } catch (e: Exception) {
            }
        }
    }

    fun compactPending() {
        val text = pendingText(pending)
        io.execute { writeAtomic(pendingFile, text) }
    }

    /** One line per photo, the last for a path wins, and a blank folder takes the photo out. */
    private fun entryLine(path: String, dests: List<String>): String {
        val a = JSONArray().put(path)
        for (d in dests) a.put(d)
        return a.toString() + "\n"
    }

    private fun pendingText(pending: Map<String, List<String>>): String {
        val sb = StringBuilder()
        for ((path, dests) in pending) sb.append(entryLine(path, dests))
        return sb.toString()
    }

    /** Photos queued per folder. A photo going to two folders counts in both. */
    fun counts(): Map<String, Int> {
        val out = HashMap<String, Int>()
        for (dests in pending.values) for (dest in dests) out[dest] = (out[dest] ?: 0) + 1
        return out
    }

    /**
     * Index in [albums] of the album a photo belongs to, or -1. An album inside another one is
     * the closer of the two, the way a folder read counts it
     */
    fun albumOf(photoPath: String, albums: List<String> = sources): Int {
        val parent = photoPath.substringBeforeLast('/')
        var best = -1
        albums.forEachIndexed { i, album ->
            val holds = parent == album || (recursive && parent.startsWith("$album/"))
            if (holds && (best < 0 || album.length > albums[best].length)) best = i
        }
        return best
    }

    /** The palette colour fewest destinations use, the first of those, so a new button looks unlike the others. */
    fun nextColor(paletteSize: Int): Int {
        val uses = IntArray(paletteSize)
        for (d in dests) uses[d.color.mod(paletteSize)]++
        return uses.indices.minBy { uses[it] }
    }

    fun labelFor(destPath: String): String =
        dests.firstOrNull { it.path == destPath }?.label ?: File(destPath).name

    /** Newest first. Each file lists the moves of one batch. */
    fun journals(): List<File> =
        (journalDir.listFiles { f -> f.name.endsWith(".log") } ?: emptyArray())
            .sortedByDescending { it.name }

    fun newJournal(): File {
        journalDir.mkdirs()
        journals().drop(MAX_JOURNALS - 1).forEach { Mover.discard(it) }
        return File(journalDir, "batch-${System.currentTimeMillis()}.log")
    }

    private fun endsWithNewline(f: File): Boolean = try {
        f.length() == 0L || RandomAccessFile(f, "r").use {
            it.seek(it.length() - 1)
            it.read() == '\n'.code
        }
    } catch (e: Exception) {
        false
    }

    private fun writeAtomic(target: File, text: String) {
        try {
            val tmp = File(target.path + ".tmp")
            FileOutputStream(tmp).use {
                it.write(text.toByteArray())
                it.fd.sync()
            }
            if (!tmp.renameTo(target)) {
                target.delete()
                tmp.renameTo(target)
            }
        } catch (e: Exception) {
        }
    }
}
