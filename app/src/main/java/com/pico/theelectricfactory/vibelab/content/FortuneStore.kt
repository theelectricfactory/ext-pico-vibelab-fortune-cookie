package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import com.pico.spatial.core.math.Vector3
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * A fortune that has been revealed, as it is kept between sessions: what it says, which paper model
 * it is, its own tilt, and where it was left.
 *
 * [messageKey] is the message's key — its string's name in [FORTUNE_MESSAGES] — so the fortune reads
 * in the app's current language and follows it when it changes. [message] is the English text beside
 * it, not uppercased: the fallback should the key ever leave the list, so deleting a message never
 * blanks a fortune the user already has. A key rather than an index, so reordering the list never
 * rewrites one either.
 *
 * [position] is in the scene's space — the frame a fortune's holder hangs in — so the fortunes move
 * with the cookie if the layout changes. The turn about Y is not saved: it follows from the position
 * (see [FortuneTurnSystem]).
 */
internal data class SavedFortune(
    val id: Int,
    val messageKey: String?,
    val message: String,
    val modelUri: String,
    val tiltDegrees: Float,
    val position: Vector3,
)

/**
 * Where revealed fortunes live between sessions: one JSON file in the app's internal storage.
 *
 * **Why a file and not a database.** The fortunes are tens, not thousands, so rewriting the whole
 * file on every change costs well under a millisecond, and it needs no dependency: `org.json` and
 * [AtomicFile] ship with Android. [AtomicFile] writes to a side file and swaps it in, so a process
 * killed mid-write leaves the previous version intact rather than half a file.
 *
 * **When it is written.** Once when a fortune lands — that is when it counts as revealed — and once
 * each time the user lets go of one after dragging it. Never per frame.
 *
 * **Threading.** The in-memory copy is touched only on the main thread, which is where taps, drag
 * callbacks and the fortunes' effects run. Each change snapshots the whole document there, and the
 * disk write goes to one background thread, so writes land in the order they were made and never
 * block a frame.
 *
 * **First run.** No file yet: the store starts empty — the only fortunes on show are ones the user has
 * opened.
 */
internal class FortuneStore(context: Context) {
    private val file = AtomicFile(File(context.filesDir, FORTUNE_STORE_FILE))
    private val writer = Executors.newSingleThreadExecutor()

    /** Keyed by fortune id, in the order the fortunes came out. */
    private val fortunes = LinkedHashMap<Int, SavedFortune>()

    /**
     * The messages already given out in the current round, by key, oldest first — see
     * [pickMessageKey]. Saved with the fortunes, so the round survives the app being closed.
     */
    private val seenMessages = LinkedHashSet<String>()

    /** Only ever grows, and is saved with the fortunes, so an id is never reused. */
    private var nextId = 0

    /**
     * When the cookie was last opened, in epoch milliseconds — null if it never has been, or the
     * wait has been reset. Saved with the fortunes, so the wait survives the app being closed.
     */
    private var lastOpenedAt: Long? = null

    /**
     * How many times the cookie has been opened, ever — it picks the wait after the latest opening
     * from [FORTUNE_WAITS_MILLIS]. Saved with the fortunes, so the progression survives the app being
     * closed.
     */
    private var openedCount = 0

    /** False until [load] returns. Nothing may be saved before then, or it would clobber the file. */
    var isLoaded = false
        private set

    /** Reads every saved fortune — none on the first run. Call once, from the main thread. */
    suspend fun load(): List<SavedFortune> {
        val saved = withContext(Dispatchers.IO) { read() }
        if (saved != null) {
            saved.fortunes.forEach { fortunes[it.id] = it }
            nextId = maxOf(saved.nextId, (fortunes.keys.maxOrNull() ?: -1) + 1)
            lastOpenedAt = saved.lastOpenedAt
            openedCount = saved.openedCount
            seenMessages += saved.seenMessages
        }
        isLoaded = true
        return fortunes.values.toList()
    }

    /** An id no fortune has ever had. Saved with the next write, so it holds across restarts. */
    fun newId(): Int = nextId++

    /**
     * The message for a new fortune: one of [keys] not given out yet this round. Once every message
     * has come out, a new round starts — skipping the very last one, so the round's seam never repeats
     * a message twice in a row. With [FORTUNE_MESSAGES] at 200, no message repeats until all 200 have
     * been seen.
     */
    fun pickMessageKey(keys: List<String>): String {
        var pool = keys.filter { it !in seenMessages }
        if (pool.isEmpty()) {
            val last = seenMessages.lastOrNull()
            seenMessages.clear()
            pool = keys.filter { it != last }.ifEmpty { keys }
        }
        val key = pool.random()
        seenMessages += key
        persist()
        return key
    }

    /** Where every kept fortune is, in the scene's space — for placing a new one clear of them. */
    fun positions(): List<Vector3> = fortunes.values.map { it.position }

    /** Whether the fortune with [id] is kept — revealed and not thrown away. */
    fun has(id: Int): Boolean = id in fortunes

    /**
     * How long until the cookie may be opened again, in milliseconds, at [now] (epoch milliseconds);
     * 0 when it may be opened now. The wait after each opening grows with the openings so far — see
     * [FORTUNE_WAITS_MILLIS].
     */
    fun millisUntilNextFortune(now: Long): Long {
        val opened = lastOpenedAt ?: return 0L
        return (opened + waitAfterOpening(openedCount) - now).coerceAtLeast(0L)
    }

    /** The cookie has just been opened, at [now]: it counts, and the wait for the next one starts. */
    fun markOpened(now: Long) {
        if (!isLoaded) return
        lastOpenedAt = now
        openedCount++
        persist()
    }

    /** Adds a revealed fortune, or replaces the saved one with the same id. */
    fun save(fortune: SavedFortune) {
        if (!isLoaded) return
        fortunes[fortune.id] = fortune
        persist()
    }

    /** Where a fortune was left after it was dragged, in the scene's space. Unknown ids are ignored. */
    fun updatePosition(id: Int, position: Vector3) {
        val fortune = fortunes[id] ?: return
        save(fortune.copy(position = position))
    }

    /** Forgets a fortune for good. Only the saved copy — removing its entity is up to the caller. */
    fun delete(id: Int) {
        if (!isLoaded || fortunes.remove(id) == null) return
        persist()
    }

    /** Lets any queued writes finish, then stops the writer thread. */
    fun close() {
        writer.shutdown()
    }

    private fun persist() {
        // A drag can end in the same frame the volume is torn down; a closed writer would throw.
        if (writer.isShutdown) return
        // Serialised here, on the main thread, so the write carries this exact moment's state even if
        // another change comes in before it runs.
        val json = encode(nextId, lastOpenedAt, openedCount, seenMessages, fortunes.values).toString()
        writer.execute {
            val stream = file.startWrite()
            try {
                stream.write(json.toByteArray(Charsets.UTF_8))
                file.finishWrite(stream)
            } catch (e: Exception) {
                file.failWrite(stream)
                Log.e(TAG, "Could not save the fortunes", e)
            }
        }
    }

    private class Saved(
        val nextId: Int,
        val lastOpenedAt: Long?,
        val openedCount: Int,
        val seenMessages: List<String>,
        val fortunes: List<SavedFortune>,
    )

    /** Null when there is no file yet — the first run. */
    private fun read(): Saved? {
        if (!file.baseFile.exists()) return null
        return try {
            decode(JSONObject(String(file.readFully(), Charsets.UTF_8)))
        } catch (e: Exception) {
            // Keep the unreadable file beside the new one rather than overwriting the only copy.
            Log.e(TAG, "Fortunes file is unreadable; starting empty", e)
            file.baseFile.copyTo(File(file.baseFile.path + ".corrupt"), overwrite = true)
            Saved(
                nextId = 0,
                lastOpenedAt = null,
                openedCount = 0,
                seenMessages = emptyList(),
                fortunes = emptyList(),
            )
        }
    }

    private fun encode(
        nextId: Int,
        lastOpenedAt: Long?,
        openedCount: Int,
        seenMessages: Collection<String>,
        fortunes: Collection<SavedFortune>,
    ): JSONObject =
        JSONObject()
            .put("version", FORTUNE_STORE_VERSION)
            .put("nextId", nextId)
            .put("lastOpenedAt", lastOpenedAt ?: JSONObject.NULL)
            .put("openedCount", openedCount)
            .put("seenMessages", JSONArray(seenMessages))
            .put(
                "fortunes",
                JSONArray().apply {
                    fortunes.forEach { fortune ->
                        put(
                            JSONObject()
                                .put("id", fortune.id)
                                .put("messageKey", fortune.messageKey ?: JSONObject.NULL)
                                .put("message", fortune.message)
                                .put("model", fortune.modelUri)
                                .put("tilt", fortune.tiltDegrees.toDouble())
                                .put("x", fortune.position.x.toDouble())
                                .put("y", fortune.position.y.toDouble())
                                .put("z", fortune.position.z.toDouble())
                        )
                    }
                },
            )

    private fun decode(json: JSONObject): Saved {
        val array = json.getJSONArray("fortunes")
        val fortunes =
            (0 until array.length()).map { i ->
                val item = array.getJSONObject(i)
                val message = item.getString("message")
                SavedFortune(
                    id = item.getInt("id"),
                    messageKey =
                        if (item.isNull("messageKey")) null else item.getString("messageKey"),
                    message = message,
                    modelUri = item.getString("model"),
                    tiltDegrees = item.optDouble("tilt", 0.0).toFloat(),
                    position =
                        Vector3(
                            item.getDouble("x").toFloat(),
                            item.getDouble("y").toFloat(),
                            item.getDouble("z").toFloat(),
                        ),
                )
            }
        // Null until the cookie is first opened: no wait, the cookie is ready.
        val lastOpenedAt = if (json.isNull("lastOpenedAt")) null else json.getLong("lastOpenedAt")
        val seen = json.getJSONArray("seenMessages")
        return Saved(
            nextId = json.getInt("nextId"),
            lastOpenedAt = lastOpenedAt,
            openedCount = json.getInt("openedCount"),
            seenMessages = (0 until seen.length()).map(seen::getString),
            fortunes = fortunes,
        )
    }
}

private const val FORTUNE_STORE_FILE = "fortunes.json"

/**
 * How long after each opening the next may be opened, in order: after the 1st, 30 seconds; after the
 * 2nd, a minute; and so on. Past the end of the list, the last wait repeats — an hour, from then on.
 */
private val FORTUNE_WAITS_MILLIS =
    listOf(
        30L * 1000L, // after the 1st
        1L * 60L * 1000L, // after the 2nd
        5L * 60L * 1000L, // after the 3rd
        15L * 60L * 1000L, // after the 4th
        30L * 60L * 1000L, // after the 5th
        60L * 60L * 1000L, // after the 6th, and every one after
    )

/** The wait after the [openings]-th opening (1 is the first) — see [FORTUNE_WAITS_MILLIS]. */
private fun waitAfterOpening(openings: Int): Long =
    FORTUNE_WAITS_MILLIS[(openings - 1).coerceIn(0, FORTUNE_WAITS_MILLIS.lastIndex)]

/**
 * The file format's version, written into the file. Bump it when the shape of the file changes, and
 * teach [FortuneStore] to read the old one.
 */
private const val FORTUNE_STORE_VERSION = 1

private const val TAG = "FortuneStore"
