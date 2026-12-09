package com.music.bitchord.data.stats

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * The tracks played recently on this device, newest first.
 *
 * Just an ordered list of ids: the Replay already keeps the numbers, and this
 * exists only to draw a row of what was played last. Small enough to keep in
 * memory and rewrite whole, which is what makes it a single JSON file rather
 * than the month buckets [ListeningStats] needs.
 */
object LocalPlayHistory {

    private lateinit var file: File

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val writer = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Mutex()
    private val lock = Any()

    /** Newest first, one entry per video id. Guarded by [lock]. */
    private var entries: List<Played> = emptyList()

    fun init(context: Context) {
        file = File(context.filesDir, FILE_NAME)
        writer.launch { load() }
    }

    private fun load() {
        val stored = runCatching {
            file.takeIf { it.exists() }?.readText()
        }.getOrNull()?.let { text ->
            runCatching { json.decodeFromString(StoredHistory.serializer(), text) }
                .onFailure { Log.w(TAG, "Discarding unreadable play history", it) }
                .getOrNull()
        } ?: return
        synchronized(lock) {
            entries = (entries + stored.entries)
                .filter { it.videoId.isNotBlank() }
                .distinctBy { it.videoId }
                .sortedByDescending { it.playedAtMillis }
                .take(MAX_ENTRIES)
        }
    }

    /** Moves [videoId] to the front, whether it is new or a replay. */
    fun record(videoId: String) {
        if (videoId.isBlank() || !this::file.isInitialized) return
        val snapshot = synchronized(lock) {
            entries = (listOf(Played(videoId, System.currentTimeMillis())) +
                entries.filterNot { it.videoId == videoId })
                .take(MAX_ENTRIES)
            entries
        }
        writer.launch { write(snapshot) }
    }

    fun ids(): List<String> = synchronized(lock) { entries.map { it.videoId } }

    private suspend fun write(snapshot: List<Played>) = writeLock.withLock {
        runCatching {
            val temporary = File(file.parentFile, "$FILE_NAME.tmp")
            temporary.writeText(json.encodeToString(StoredHistory.serializer(), StoredHistory(entries = snapshot)))
            if (!temporary.renameTo(file)) {
                // renameTo will not replace on some filesystems; the delete is
                // what keeps that from leaving a .tmp per play.
                if (file.delete() && temporary.renameTo(file)) Unit else temporary.delete()
            }
        }.onFailure { Log.w(TAG, "Could not write play history", it) }
    }

    @Serializable
    private data class Played(
        val videoId: String,
        val playedAtMillis: Long,
    )

    @Serializable
    private data class StoredHistory(
        val version: Int = 1,
        val entries: List<Played> = emptyList(),
    )

    private const val TAG = "BitChordPlayHistory"
    private const val FILE_NAME = "local_play_history.json"
    private const val MAX_ENTRIES = 100
}
