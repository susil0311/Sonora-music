package com.mochyy.mochymusic.importer.transfer

import java.io.File
import java.util.UUID
import org.json.JSONObject

/** Record each swap before touching live data. Backups stay on the same
 * filesystem as their targets, including when downloads live on an SD card. */
internal class RestoreJournal(private val staging: File) {
    private val folder = File(staging, "swap-journal")
    private val complete = File(folder, "committed")
    val pending get() = folder.exists()
    val committed get() = complete.exists()
    private var sequence = 0

    private fun record(name: String, content: String) {
        check(folder.isDirectory || folder.mkdirs())
        val temp = File(folder, "pending")
        temp.outputStream().use { out ->
            out.write(content.toByteArray())
            out.fd.sync()
        }
        check(temp.renameTo(File(folder, name)))
    }

    fun database(target: File, source: File) {
        check(source.isFile)
        for (suffix in listOf("-wal", "-shm", "-journal")) {
            val sidecar = File(target.path + suffix)
            if (sidecar.exists()) replace(sidecar, null)
        }
        replace(target, source)
    }

    fun replace(target: File, source: File?) {
        target.parentFile?.let { check(it.isDirectory || it.mkdirs()) }
        val old = File(target.parentFile, ".restore-" + UUID.randomUUID())
        val existed = target.exists()
        record("${sequence++}.json", JSONObject()
            .put("target", target.path).put("backup", old.path)
            .put("existed", existed).toString())
        if (existed) check(target.renameTo(old))
        // Fail closed if the volume cannot rename. Never copy over a live DB.
        if (source != null) check(source.renameTo(target))
    }

    fun commit() {
        record("committed", "ok")
        recover()
    }

    fun recover() {
        if (!pending) return
        val entries = checkNotNull(folder.listFiles()).filter { it.extension == "json" }
        for (entry in entries.sortedByDescending { it.nameWithoutExtension.toInt() }) {
            val item = JSONObject(entry.readText())
            val target = File(item.getString("target"))
            val old = File(item.getString("backup"))
            if (committed) {
                old.deleteRecursively()
            } else if (old.exists()) {
                check(!target.exists() || target.deleteRecursively())
                check(old.renameTo(target))
            } else if (!item.getBoolean("existed")) {
                check(!target.exists() || target.deleteRecursively())
            }
            check(entry.delete())
        }
    }
}
