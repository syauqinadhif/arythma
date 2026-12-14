package com.arythma.wear.storage

import java.io.File
import java.io.IOException

/**
 * Durable FIFO of byte payloads, one file per entry, ordered by key.
 * Keys must be filesystem-safe and sort in delivery order.
 */
class FileQueue(private val dir: File, private val maxBytes: Long = DEFAULT_MAX_BYTES) {
    init {
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("cannot create $dir")
        dir.listFiles { f -> f.name.endsWith(TMP_SUFFIX) }?.forEach { it.delete() }
    }

    /** Stores [bytes] under [key]; returns keys evicted (oldest first) to stay under the size cap. */
    @Synchronized
    fun put(key: String, bytes: ByteArray): List<String> {
        require(KEY_PATTERN.matches(key)) { "invalid key: $key" }
        val tmp = File(dir, key + TMP_SUFFIX)
        tmp.writeBytes(bytes)
        val target = File(dir, key + SUFFIX)
        if (!tmp.renameTo(target)) {
            tmp.delete()
            throw IOException("cannot commit $target")
        }
        return evictOverCap(protect = key)
    }

    @Synchronized
    fun keys(): List<String> = entries().map { it.name.removeSuffix(SUFFIX) }

    @Synchronized
    fun read(key: String): ByteArray? = File(dir, key + SUFFIX).takeIf { it.isFile }?.readBytes()

    @Synchronized
    fun remove(key: String): Boolean = File(dir, key + SUFFIX).delete()

    @Synchronized
    fun sizeBytes(): Long = entries().sumOf { it.length() }

    private fun entries(): List<File> =
        dir.listFiles { f -> f.isFile && f.name.endsWith(SUFFIX) }.orEmpty().sortedBy { it.name }

    private fun evictOverCap(protect: String): List<String> {
        val files = entries()
        var total = files.sumOf { it.length() }
        val evicted = ArrayList<String>()
        for (f in files) {
            if (total <= maxBytes) break
            val key = f.name.removeSuffix(SUFFIX)
            if (key == protect) continue
            total -= f.length()
            if (f.delete()) evicted += key
        }
        return evicted
    }

    companion object {
        const val DEFAULT_MAX_BYTES = 200L * 1024 * 1024
        private const val SUFFIX = ".pb"
        private const val TMP_SUFFIX = ".tmp"
        private val KEY_PATTERN = Regex("[A-Za-z0-9._-]+")
    }
}
