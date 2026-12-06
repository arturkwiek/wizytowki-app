package com.wizytowki.data.backup

import android.content.Context
import androidx.core.content.edit
import androidx.core.net.toUri
import com.wizytowki.BuildConfig
import com.wizytowki.data.ActiveEventStore
import com.wizytowki.data.MyCardStore
import com.wizytowki.data.PrefsActiveEventStore
import com.wizytowki.data.PrefsMyCardStore
import com.wizytowki.data.db.DatabaseKeyProvider
import com.wizytowki.data.db.WizytowkiDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Backup and restore for the screens (#146); separate from the files, so view models can be tested. */
interface Backups {
    /** Writes a backup to the file [uri] picked by the user. */
    suspend fun create(uri: String, password: CharArray): BackupManifest

    /** Decrypts and checks the backup in [uri]; the current data is not touched. */
    suspend fun prepare(uri: String, password: CharArray): BackupManifest

    /** Puts the prepared backup in place at the next start; the app is restarted after this. */
    suspend fun stage(manifest: BackupManifest)

    /** Gives up a prepared backup. */
    suspend fun discard()
}

@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: WizytowkiDatabase,
    private val myCard: MyCardStore,
    private val activeEvent: ActiveEventStore,
) : Backups {
    private val paths = BackupPaths.of(context)

    override suspend fun create(uri: String, password: CharArray): BackupManifest = withContext(Dispatchers.IO) {
        val settings = buildMap {
            myCard.cardId.value?.let { put(MY_CARD, "$it") }
            activeEvent.activeEventId.value?.let { put(ACTIVE_EVENT, "$it") }
        }
        val out = context.contentResolver.openOutputStream(uri.toUri(), "wt") ?: throw IOException("Cannot open $uri")
        BufferedOutputStream(out).use { stream ->
            LocalBackup.create(
                db.openHelper.writableDatabase, { block -> db.runInTransaction(block) }, paths, settings,
                "${BuildConfig.VERSION_NAME} · ${BuildConfig.GIT_COMMIT}", stream, password,
            )
        }
    }

    override suspend fun prepare(uri: String, password: CharArray): BackupManifest = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri.toUri()) ?: throw IOException("Cannot open $uri")
        BufferedInputStream(input).use { LocalBackup.prepare(it, password, db.openHelper.readableDatabase.version, paths) }
    }

    override suspend fun stage(manifest: BackupManifest) = withContext(Dispatchers.IO) {
        LocalBackup.stage(paths, DatabaseKeyProvider(context).getPassphrase(), manifest)
    }

    override suspend fun discard() = withContext(Dispatchers.IO) { LocalBackup.discard(paths) }

    companion object {
        private const val MY_CARD = "myCardId"
        private const val ACTIVE_EVENT = "activeEventId"

        /**
         * At start, before anything opens the database: puts a staged backup in place and restores
         * its settings ("Moja wizytówka", the active event). Never fails the start.
         */
        fun applyPendingRestore(context: Context) {
            val settings = runCatching { LocalBackup.applyPending(BackupPaths.of(context)) }.getOrNull() ?: return
            fun write(prefs: String, key: String, value: String?) = context.getSharedPreferences(prefs, Context.MODE_PRIVATE).edit(commit = true) {
                value?.toLongOrNull()?.let { putLong(key, it) } ?: remove(key)
            }
            write(PrefsMyCardStore.PREFS, PrefsMyCardStore.KEY, settings[MY_CARD])
            write(PrefsActiveEventStore.PREFS, PrefsActiveEventStore.KEY, settings[ACTIVE_EVENT])
        }
    }
}
