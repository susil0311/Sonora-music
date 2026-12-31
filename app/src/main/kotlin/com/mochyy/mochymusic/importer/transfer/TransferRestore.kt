// TransferRestore.kt

package com.mochyy.mochymusic.importer.transfer

import android.app.Application
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.datastore.preferences.core.edit
import com.mochyy.mochymusic.MainActivity
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.link.tv.TvProfiles
import com.mochyy.mochymusic.markOnboardedOnThisInstall
import com.mochyy.mochymusic.playback.MusicService
import com.mochyy.mochymusic.playback.StoragePlaces
import com.mochyy.mochymusic.playback.StoredKind
import com.mochyy.mochymusic.utils.AppIcons
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.isMainProcess
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.io.File
import kotlin.system.exitProcess

/** finishes an import on the first start after it was unpacked, before room, media3 or the settings open anything */
object TransferRestore {
    private const val Tag = "TransferRestore"
    private const val StagingName = "transfer_staging"
    internal const val DownloadsStagingName = "transfer_staging_download"
    private const val NoteName = "transfer_restored.json"
    internal const val ReadyMarker = "ready.json"

    /** where an unpacked import waits for the next start, next to the data so moving it in is a rename */
    fun stagingDir(context: Context): File = File(context.dataDir, StagingName)

    /** called first thing in App.onCreate, swaps the unpacked import in if one is waiting */
    fun applyPending(app: Application) {
        // the crash screen runs in its own process and must never touch an import
        if (!isMainProcess(app)) return
        val staging = stagingDir(app)
        if (!staging.exists()) return
        val ready = File(staging, ReadyMarker)
        val journal = RestoreJournal(staging)
        if (journal.pending) {
            // Never replay a partially consumed staging directory.
            journal.recover()
            if (!journal.committed) restoreOriginalSettings(app, staging)
            staging.deleteRecursively()
            return
        }
        if (!ready.exists()) {
            // the import was closed halfway through unpacking, so there's nothing whole to use
            staging.deleteRecursively()
            StoragePlaces.sdCards(app).forEach { File(it.root, DownloadsStagingName).deleteRecursively() }
            return
        }
        try {
            swapIn(app, staging, JSONObject(ready.readText()), journal)
            journal.commit()
        } catch (failure: Exception) {
            Log.e(Tag, "Couldn't finish the import", failure)
            journal.recover()
            if (!journal.committed) restoreOriginalSettings(app, staging)
        }
        staging.deleteRecursively()
    }

    /** stops playback and starts the app again, so the next start can swap the import in */
    fun restartToFinish(context: Context) {
        context.stopService(Intent(context, MusicService::class.java))
        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        exitProcess(0)
    }

    /** the welcome line for the first screen after an import, handed out once */
    fun takeRestoredNote(context: Context): String? {
        val file = File(context.noBackupFilesDir, NoteName)
        if (!file.exists()) return null
        val note = runCatching { JSONObject(file.readText()) }.getOrNull()
        file.delete()
        note ?: return null
        val missing = note.optInt("missingLocal")
        return if (missing > 0) {
            context.resources.getQuantityString(R.plurals.s3_transfer_welcome_missing, missing, missing)
        } else {
            context.getString(R.string.s3_transfer_welcome_here)
        }
    }

    // Install only after staging has validated the incoming library.
    private fun swapIn(context: Context, staging: File, ready: JSONObject, journal: RestoreJournal) {
        val databaseName = TvProfiles.databaseName(context)
        check(ready.optString("database", databaseName) == databaseName)
        val library = File(staging, TransferArchive.LibraryEntry)
        check(library.isFile && library.length() > 0)
        val externalDownloadsRoot = ready.optString("downloadsRoot").takeIf { it.isNotBlank() }?.let(::File)
        val externalDownloadsStage = externalDownloadsRoot?.let { File(it, DownloadsStagingName) }?.takeIf { it.exists() }
        val carriesDownloads = externalDownloadsStage != null || File(staging, TransferArchive.FilesPrefix + StoredKind.Downloads.folder).exists()
        check(externalDownloadsRoot == null || externalDownloadsStage != null)
        for (item in File(staging, TransferArchive.FilesPrefix).listFiles().orEmpty()) {
            journal.replace(File(context.filesDir, item.name), item)
        }
        if (externalDownloadsStage != null) {
            val target = File(externalDownloadsRoot, StoredKind.Downloads.folder)
            journal.replace(target, externalDownloadsStage)
        }
        if (carriesDownloads) {
            val marker = File(context.noBackupFilesDir, "storage_place_${StoredKind.Downloads.folder}.txt")
            val replacement = externalDownloadsRoot?.let { root ->
                File(staging, "volume.tmp").apply { writeText(root.path) }
            }
            journal.replace(marker, replacement)
        }
        File(staging, TransferArchive.MediaEntry).takeIf { it.exists() }?.let { media ->
            // the streaming cache's index lived in the old media database, so the cache starts over with the new one
            StoragePlaces.dir(context, StoredKind.SongCache).deleteRecursively()
            journal.database(context.getDatabasePath(TransferArchive.MediaDatabaseName), media)
        }
        journal.database(context.getDatabasePath(databaseName), library)
        saveOriginalSettings(context, staging)
        restorePrefs(context, File(staging, TransferArchive.PrefsPrefix))
        File(staging, TransferArchive.SettingsEntry).takeIf { it.exists() }?.let { settings ->
            val json = JSONObject(settings.readText())
            runBlocking { context.dataStore.edit { TransferArchive.jsonIntoPreferences(json, it) } }
        }
        markOnboardedOnThisInstall(context)
        val note = File(staging, "note.tmp").apply { writeText(ready.toString()) }
        journal.replace(File(context.noBackupFilesDir, NoteName), note)
    }

    // Only retain the settings this archive will change. Never snapshot login keys.
    private fun saveOriginalSettings(context: Context, staging: File) {
        val undo = JSONObject()
        fun keep(name: String, incoming: JSONObject, previous: JSONObject) {
            val values = JSONObject()
            for (key in incoming.keys()) {
                if (key !in TransferArchive.LoginKeys) values.put(key, previous.opt(key) ?: JSONObject.NULL)
            }
            undo.put(name, values)
        }
        for (file in File(staging, TransferArchive.PrefsPrefix).listFiles().orEmpty()) {
            val logical = file.name.removeSuffix(".json")
            val name = TransferArchive.PrefsToCarry[logical] ?: continue
            val incoming = JSONObject(file.readText())
            keysLeftBehind(logical, incoming).forEach { incoming.remove(it) }
            keep(logical, incoming, TransferArchive.sharedPreferencesToJson(
                context.getSharedPreferences(name, Context.MODE_PRIVATE),
            ))
        }
        val settings = File(staging, TransferArchive.SettingsEntry)
        if (settings.exists()) {
            val original = runBlocking { context.dataStore.data.first() }
            keep("_settings", JSONObject(settings.readText()),
                TransferArchive.preferencesToJson(original, TransferArchive.LoginKeys))
        }
        val temp = File(staging, "undo.tmp")
        temp.outputStream().use { out ->
            out.write(undo.toString().toByteArray())
            out.fd.sync()
        }
        check(temp.renameTo(File(staging, "undo.json")))
    }

    private fun restoreOriginalSettings(context: Context, staging: File) {
        val saved = File(staging, "undo.json")
        if (!saved.exists()) return
        val undo = JSONObject(saved.readText())
        for (logical in undo.keys()) {
            val values = undo.getJSONObject(logical)
            if (logical == "_settings") {
                runBlocking {
                    context.dataStore.edit { prefs ->
                        for (key in values.keys()) {
                            if (values.isNull(key)) prefs.remove(androidx.datastore.preferences.core.stringPreferencesKey(key))
                        }
                        TransferArchive.jsonIntoPreferences(values, prefs)
                    }
                }
            } else {
                val name = TransferArchive.PrefsToCarry[logical] ?: continue
                val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
                for (key in values.keys()) if (values.isNull(key)) editor.remove(key)
                TransferArchive.jsonIntoSharedPreferences(values, editor)
                check(editor.commit())
                if (logical == "app_icon") runCatching { AppIcons.apply(context, AppIcons.current(context)) }
            }
        }
    }

    private fun restorePrefs(context: Context, folder: File) {
        for (file in folder.listFiles().orEmpty()) {
            val logicalName = file.name.removeSuffix(".json")
            val fileName = TransferArchive.PrefsToCarry[logicalName] ?: continue
            val json = JSONObject(file.readText())
            keysLeftBehind(logicalName, json).forEach { json.remove(it) }
            val editor = context.getSharedPreferences(fileName, Context.MODE_PRIVATE).edit()
            TransferArchive.jsonIntoSharedPreferences(json, editor)
            check(editor.commit())
            // the launcher icon is a switched-on alias, not just the saved pick, so flip it to match
            if (logicalName == "app_icon") runCatching { AppIcons.apply(context, AppIcons.current(context)) }
        }
    }

    // an archive never registers code modules or pre-approves a script warning here, and the old install's update check state means nothing to this one
    private fun keysLeftBehind(logicalName: String, json: JSONObject): List<String> = json.keys().asSequence().filter { key ->
        when (logicalName) {
            "source_modules" -> key == "code_modules" || key.startsWith("script_warn_ack_")
            "updates" -> key == "update_available" || key == "last_checked_time"
            else -> false
        }
    }.toList()
}
