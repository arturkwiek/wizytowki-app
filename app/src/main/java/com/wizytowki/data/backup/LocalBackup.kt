package com.wizytowki.data.backup

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Properties

/** The app's files a backup reads and a restore replaces (#146). */
class BackupPaths(val database: File, val cards: File, val noBackup: File, val files: File) {
    /** Temporary plain database while a backup is written. */
    val work get() = File(noBackup, "backup_work")

    /** The unpacked, checked backup until it is restored or given up. */
    val staging get() = File(noBackup, "restore_staging")

    /** The backup's database, encrypted with this phone's key, waiting for the next start. */
    val restored get() = File(database.parentFile, "wizytowki_restored.db")

    /** Present while a restore waits for the next start; holds the backup's settings. */
    val pending get() = File(noBackup, "restore_pending.properties")

    companion object {
        fun of(context: Context) = BackupPaths(
            context.getDatabasePath("wizytowki.db"),
            File(context.filesDir, "cards"),
            context.noBackupFilesDir,
            context.filesDir,
        )
    }
}

/**
 * Making and restoring a backup (#146) on the phone's files.
 *
 * Restoring goes in three steps, so the current data is touched only when everything is known
 * to be right: [prepare] decrypts and checks the whole backup in a staging folder; [stage] builds
 * from it a database encrypted with the phone's key; [applyPending] runs at the next start, before
 * the database is opened, moves the current data aside as an automatic backup and puts the new
 * data in its place. An older database schema is then migrated by Room, like an old database.
 */
object LocalBackup {
    private const val PERSONS = "persons"
    private const val CARDS = "business_cards"
    private val NO_KEY = ByteArray(0)

    /** Writes a backup of [db] (read inside [inTransaction], for a consistent copy) to [out]. */
    fun create(
        db: SupportSQLiteDatabase,
        inTransaction: (() -> Unit) -> Unit,
        paths: BackupPaths,
        settings: Map<String, String>,
        appVersion: String,
        out: OutputStream,
        password: CharArray,
        iterations: Int = BackupHeader.DEFAULT_ITERATIONS,
    ): BackupManifest {
        paths.work.deleteRecursively()
        paths.work.mkdirs()
        try {
            val plainFile = File(paths.work, BackupArchive.DATABASE)
            val manifest = DatabaseCopy.open(plainFile, NO_KEY).use { plain ->
                inTransaction { DatabaseCopy.copy(db, plain) }
                // Only photos of saved cards that are really there.
                val photos = photoPaths(plain).values.flatten().map { File(it).name }.distinct().filter { File(paths.cards, it).isFile }
                BackupManifest(
                    schemaVersion = plain.version,
                    createdAt = LocalDateTime.now().withNano(0).toString(),
                    appVersion = appVersion,
                    persons = DatabaseCopy.count(plain, PERSONS),
                    cards = DatabaseCopy.count(plain, CARDS),
                    photos = photos,
                    settings = settings,
                )
            }
            val header = BackupHeader.create(manifest.schemaVersion, iterations)
            BackupCipher.encrypt(out, password, header).use { encrypted ->
                BackupArchive.write(encrypted, manifest, plainFile, manifest.photos.map { File(paths.cards, it) })
            }
            return manifest
        } finally {
            paths.work.deleteRecursively()
        }
    }

    /**
     * Decrypts and unpacks the backup into the staging folder and checks it: password, every
     * encrypted chunk, the archive's contents and the database (SQLite's integrity check, schema
     * version and numbers of people and cards as in the manifest). Nothing of the current data is
     * touched; on any error the staging folder is removed.
     */
    fun prepare(input: InputStream, password: CharArray, maxSchemaVersion: Int, paths: BackupPaths): BackupManifest {
        discard(paths)
        paths.staging.mkdirs()
        try {
            val (header, plain) = BackupCipher.decrypt(input, password, maxSchemaVersion)
            val manifest = plain.use { BackupArchive.extract(it, paths.staging) }
            if (manifest.schemaVersion != header.schemaVersion) throw BackupException.Damaged("schema differs from the header")
            DatabaseCopy.open(File(paths.staging, BackupArchive.DATABASE), NO_KEY, readOnly = true).use { db ->
                val sound = DatabaseCopy.integrityOk(db) && db.version == manifest.schemaVersion &&
                    DatabaseCopy.count(db, PERSONS) == manifest.persons && DatabaseCopy.count(db, CARDS) == manifest.cards
                if (!sound) throw BackupException.Damaged("database differs from the manifest")
            }
            return manifest
        } catch (e: BackupException) {
            discard(paths)
            throw e
        } catch (e: Exception) {
            discard(paths)
            throw BackupException.Damaged(e.message ?: e.javaClass.simpleName)
        }
    }

    /**
     * Builds the database of the prepared backup, encrypted with the phone's [key], with photo
     * paths of this phone, and marks it to be put in place at the next start.
     */
    fun stage(paths: BackupPaths, key: ByteArray, manifest: BackupManifest) {
        databaseFiles(paths.restored).forEach { it.delete() }
        DatabaseCopy.open(File(paths.staging, BackupArchive.DATABASE), NO_KEY, readOnly = true).use { plain ->
            DatabaseCopy.open(paths.restored, key).use { target ->
                DatabaseCopy.copy(plain, target)
                movePhotoPaths(target, paths.cards)
            }
        }
        val pending = Properties()
        manifest.settings.forEach { (k, v) -> pending[k] = v }
        // Written whole, then renamed: a half-written marker never exists.
        val part = File(paths.pending.path + ".part")
        part.outputStream().use { pending.store(it, null) }
        check(part.renameTo(paths.pending)) { "Cannot mark the restore" }
    }

    /**
     * At start, before the database is opened: puts a staged backup in place. The current database
     * and photos are moved (not deleted) to `files/backup_before_restore_<time>`. Returns the
     * backup's settings, or null when no restore was waiting or it could not be completed (then
     * the current data stays as it was).
     */
    fun applyPending(paths: BackupPaths, now: LocalDateTime = LocalDateTime.now()): Map<String, String>? {
        if (!paths.pending.isFile) return null
        try {
            val newPhotos = File(paths.staging, BackupArchive.PHOTOS)
            if (!paths.restored.isFile || !newPhotos.isDirectory) return null
            val settings = Properties().apply { paths.pending.inputStream().use { load(it) } }
                .let { p -> p.stringPropertyNames().associateWith { p.getProperty(it) } }

            val aside = File(paths.files, "backup_before_restore_" + now.format(STAMP)).apply { mkdirs() }
            val oldDb = databaseFiles(paths.database).filter { it.exists() }
            val oldPhotos = File(aside, "cards")
            var swapped = false
            /** Everything back as it was: never the new database with the old photos or the reverse. */
            fun undo(): Map<String, String>? {
                if (oldPhotos.exists() && !paths.cards.exists()) oldPhotos.renameTo(paths.cards)
                if (swapped) databaseFiles(paths.database).forEach { it.delete() }
                oldDb.forEach { File(aside, it.name).takeIf { moved -> moved.exists() }?.renameTo(it) }
                aside.delete()
                return null
            }
            try {
                if (!oldDb.all { it.renameTo(File(aside, it.name)) }) return undo()
                swapped = paths.restored.renameTo(paths.database)
                if (!swapped) return undo()
                if (paths.cards.exists() && !paths.cards.renameTo(oldPhotos)) return undo()
                if (!newPhotos.renameTo(paths.cards)) return undo()
            } catch (e: Exception) {
                return undo()
            }
            return settings
        } catch (e: Exception) {
            return null
        } finally {
            paths.pending.delete()
            discard(paths)
        }
    }

    /** Gives up a prepared or staged restore. */
    fun discard(paths: BackupPaths) {
        paths.staging.deleteRecursively()
        databaseFiles(paths.restored).forEach { it.delete() }
    }

    /** Card id → its photo paths (front, back), without empty ones. */
    private fun photoPaths(db: SupportSQLiteDatabase): Map<Long, List<String>> =
        db.query("SELECT id, frontPhotoPath, backPhotoPath FROM $CARDS").use { c ->
            buildMap { while (c.moveToNext()) put(c.getLong(0), listOf(c.getString(1).orEmpty(), c.getString(2).orEmpty()).filter { it.isNotBlank() }) }
        }

    /** Photo paths of another phone (or folder) point to [cards] on this one. */
    private fun movePhotoPaths(db: SupportSQLiteDatabase, cards: File) {
        db.query("SELECT id, frontPhotoPath, backPhotoPath FROM $CARDS").use { c ->
            while (c.moveToNext()) {
                val (front, back) = listOf(c.getString(1).orEmpty(), c.getString(2).orEmpty())
                    .map { if (it.isBlank()) "" else File(cards, File(it).name).path }
                db.execSQL("UPDATE $CARDS SET frontPhotoPath = ?, backPhotoPath = ? WHERE id = ?", arrayOf<Any>(front, back, c.getLong(0)))
            }
        }
    }

    private fun databaseFiles(db: File) = listOf("", "-wal", "-shm", "-journal").map { File(db.path + it) }

    private val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
}
