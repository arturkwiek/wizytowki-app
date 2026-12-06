package com.wizytowki.data.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The archive inside a backup (#146): complete contents, or nothing is accepted. */
class BackupArchiveTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val manifest = BackupManifest(
        schemaVersion = 4,
        createdAt = "2026-12-06T10:15:00",
        appVersion = "0.1.0 · b5413b4",
        persons = 7,
        cards = 2,
        photos = listOf("card_1_front.jpg", "card_1_back.jpg"),
        settings = mapOf("myCardId" to "5", "note" to "Łódź – ąęść"),
    )

    private fun source(): Pair<File, List<File>> {
        val dir = temp.newFolder()
        val db = File(dir, "plain.db").apply { writeBytes(ByteArray(3000) { it.toByte() }) }
        val photos = manifest.photos.mapIndexed { i, name -> File(dir, name).apply { writeBytes(ByteArray(500 + i) { (i + it).toByte() }) } }
        return db to photos
    }

    private fun archive(): ByteArray {
        val (db, photos) = source()
        return ByteArrayOutputStream().also { BackupArchive.write(it, manifest, db, photos) }.toByteArray()
    }

    @Test
    fun `manifest survives with Polish letters`() {
        assertEquals(manifest, BackupManifest.parse(manifest.toText()))
    }

    @Test
    fun `database and photos are unpacked unchanged`() {
        val (db, photos) = source()
        val target = temp.newFolder("staging")

        val read = BackupArchive.extract(ByteArrayInputStream(archive()), target)

        assertEquals(manifest, read)
        assertArrayEquals(db.readBytes(), File(target, BackupArchive.DATABASE).readBytes())
        photos.forEach { assertArrayEquals(it.readBytes(), File(target, "cards/${it.name}").readBytes()) }
    }

    @Test
    fun `encrypted archive is read back in full`() {
        val header = BackupHeader.create(4, iterations = 1_000, chunkSize = 256)
        val file = ByteArrayOutputStream().also { out ->
            BackupCipher.encrypt(out, "hasło".toCharArray(), header).use { it.write(archive()) }
        }.toByteArray()

        val (_, plain) = BackupCipher.decrypt(ByteArrayInputStream(file), "hasło".toCharArray(), 4)
        assertEquals(manifest, BackupArchive.extract(plain, temp.newFolder("staging")))

        // The ZIP ends before the last chunk: a cut-off last chunk must still fail.
        val cut = file.copyOf(file.size - 5)
        val (_, broken) = BackupCipher.decrypt(ByteArrayInputStream(cut), "hasło".toCharArray(), 4)
        assertThrows(BackupException.Damaged::class.java) { BackupArchive.extract(broken, temp.newFolder("staging2")) }
    }

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip -> entries.forEach { (name, bytes) -> zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry() } }
    }.toByteArray()

    private val manifestEntry get() = BackupArchive.MANIFEST to manifest.toText().toByteArray()

    @Test
    fun `missing photo or database is refused`() {
        val noPhoto = zip(manifestEntry, BackupArchive.DATABASE to ByteArray(10), "cards/card_1_front.jpg" to ByteArray(10))
        assertThrows(BackupException.Damaged::class.java) { BackupArchive.extract(ByteArrayInputStream(noPhoto), temp.newFolder("a")) }

        val noDb = zip(manifestEntry, "cards/card_1_front.jpg" to ByteArray(1), "cards/card_1_back.jpg" to ByteArray(1))
        assertThrows(BackupException.Damaged::class.java) { BackupArchive.extract(ByteArrayInputStream(noDb), temp.newFolder("b")) }
    }

    @Test
    fun `nothing is written outside the staging folder`() {
        val target = temp.newFolder("c")
        val evil = manifest.copy(photos = listOf("../../evil.jpg"))
        val bytes = zip(
            BackupArchive.MANIFEST to evil.toText().toByteArray(),
            BackupArchive.DATABASE to ByteArray(10),
            "cards/../../evil.jpg" to ByteArray(10),
        )
        assertThrows(BackupException.Damaged::class.java) { BackupArchive.extract(ByteArrayInputStream(bytes), target) }
        assertFalse(File(target.parentFile, "evil.jpg").exists())
        assertFalse(File(target.parentFile.parentFile, "evil.jpg").exists())
    }

    @Test
    fun `unexpected entries and a late manifest are refused`() {
        val extra = zip(manifestEntry, BackupArchive.DATABASE to ByteArray(1), "other.txt" to ByteArray(1))
        assertThrows(BackupException.Damaged::class.java) { BackupArchive.extract(ByteArrayInputStream(extra), temp.newFolder("d")) }

        val late = zip(BackupArchive.DATABASE to ByteArray(1), manifestEntry)
        assertThrows(BackupException.Damaged::class.java) { BackupArchive.extract(ByteArrayInputStream(late), temp.newFolder("e")) }
    }
}
