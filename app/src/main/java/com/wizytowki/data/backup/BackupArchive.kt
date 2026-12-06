package com.wizytowki.data.backup

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.StringReader
import java.io.StringWriter
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * What a backup holds (#146), written first in the archive: the database schema, when and by which
 * app version it was made, how many people and cards it has, the names of the card photos and the
 * app's own settings ("Moja wizytówka", the active event). Never the database key: it belongs to
 * the phone, the backup has its own password.
 */
data class BackupManifest(
    val schemaVersion: Int,
    val createdAt: String,
    val appVersion: String,
    val persons: Int,
    val cards: Int,
    val photos: List<String>,
    val settings: Map<String, String> = emptyMap(),
) {
    fun toText(): String {
        val p = Properties()
        p["schema"] = "$schemaVersion"
        p["createdAt"] = createdAt
        p["appVersion"] = appVersion
        p["persons"] = "$persons"
        p["cards"] = "$cards"
        p["photos"] = "${photos.size}"
        photos.forEachIndexed { i, name -> p["photo.$i"] = name }
        settings.forEach { (key, value) -> p["setting.$key"] = value }
        return StringWriter().also { p.store(it, null) }.toString()
    }

    companion object {
        fun parse(text: String): BackupManifest {
            val p = Properties().apply { load(StringReader(text)) }
            fun int(key: String) = p.getProperty(key)?.toIntOrNull() ?: throw BackupException.Damaged("manifest: $key")
            val photos = (0 until int("photos")).map { p.getProperty("photo.$it") ?: throw BackupException.Damaged("manifest: photo.$it") }
            val settings = p.stringPropertyNames().filter { it.startsWith(SETTING) }.associate { it.removePrefix(SETTING) to p.getProperty(it) }
            return BackupManifest(
                int("schema"), p.getProperty("createdAt").orEmpty(), p.getProperty("appVersion").orEmpty(),
                int("persons"), int("cards"), photos, settings,
            )
        }

        private const val SETTING = "setting."
    }
}

/**
 * The contents of a backup (#146): a ZIP with the manifest, the database (unencrypted SQLite: the
 * whole archive is encrypted by [BackupCipher]) and the card photos. Restoring unpacks it to a
 * staging folder and checks it is complete before anything of the current data is touched.
 */
object BackupArchive {
    const val MANIFEST = "manifest.properties"
    const val DATABASE = "database.sqlite"
    const val PHOTOS = "cards/"

    /** Writes the archive; [photos] are the files named in [manifest], in the same order. */
    fun write(out: OutputStream, manifest: BackupManifest, database: File, photos: List<File>) {
        require(photos.map { it.name } == manifest.photos) { "Photos differ from the manifest" }
        val zip = ZipOutputStream(out)
        zip.putNextEntry(ZipEntry(MANIFEST))
        zip.write(manifest.toText().toByteArray(Charsets.UTF_8))
        zip.closeEntry()
        zip.putNextEntry(ZipEntry(DATABASE))
        database.inputStream().use { it.copyTo(zip) }
        zip.closeEntry()
        photos.forEach { photo ->
            zip.putNextEntry(ZipEntry(PHOTOS + photo.name))
            photo.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
        zip.finish()
    }

    /**
     * Unpacks the archive from [input] into the empty folder [target]: [DATABASE] and the photos in
     * [PHOTOS]. Reads [input] to its end, so every encrypted chunk is checked, and fails when an
     * entry is missing, unexpected or repeated.
     */
    fun extract(input: InputStream, target: File): BackupManifest {
        val photoDir = File(target, PHOTOS).apply { mkdirs() }
        var manifest: BackupManifest? = null
        val seen = mutableSetOf<String>()
        try {
            val zip = ZipInputStream(input)
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                if (!seen.add(name)) throw BackupException.Damaged("repeated $name")
                when {
                    name == MANIFEST -> manifest = BackupManifest.parse(zip.readBytes().toString(Charsets.UTF_8))
                    manifest == null -> throw BackupException.Damaged("manifest is not first")
                    name == DATABASE -> File(target, DATABASE).outputStream().use { zip.copyTo(it) }
                    name.startsWith(PHOTOS) && name.removePrefix(PHOTOS) in manifest.photos && isPlainName(name.removePrefix(PHOTOS)) ->
                        File(photoDir, name.removePrefix(PHOTOS)).outputStream().use { zip.copyTo(it) }
                    else -> throw BackupException.Damaged("unexpected $name")
                }
            }
            // Past the ZIP's own end: the rest of the stream holds the last, authenticated chunk.
            // (OutputStream.nullOutputStream() needs Android 13, minSdk is 26.)
            val skip = ByteArray(8192)
            while (input.read(skip) >= 0) Unit
        } catch (e: ZipException) {
            throw BackupException.Damaged("zip: ${e.message}")
        }
        val found = manifest ?: throw BackupException.Damaged("no manifest")
        if (DATABASE !in seen) throw BackupException.Damaged("no database")
        found.photos.firstOrNull { PHOTOS + it !in seen }?.let { throw BackupException.Damaged("missing photo $it") }
        return found
    }

    /** Only "name.jpg"-like names: nothing can be written outside the staging folder. */
    private fun isPlainName(name: String) = name.isNotEmpty() && name != "." && name != ".." && '/' !in name && '\\' !in name
}
