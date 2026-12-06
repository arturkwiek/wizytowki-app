package com.wizytowki.data.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.random.Random

/** Encryption of the backup file (#146): what goes in comes out, and every change is detected. */
class BackupCipherTest {
    private val password = "Zażółć gęślą jaźń 123".toCharArray()

    /** Few iterations and tiny chunks keep the tests fast and spread the data over many chunks. */
    private fun header(schema: Int = 4, chunk: Int = 64) = BackupHeader.create(schema, iterations = 1_000, chunkSize = chunk)

    private fun encrypt(data: ByteArray, header: BackupHeader = header(), pass: CharArray = password): ByteArray {
        val out = ByteArrayOutputStream()
        BackupCipher.encrypt(out, pass, header).use { it.write(data) }
        return out.toByteArray()
    }

    private fun decrypt(file: ByteArray, pass: CharArray = password, maxSchema: Int = 4): ByteArray =
        BackupCipher.decrypt(ByteArrayInputStream(file), pass, maxSchema).second.use { it.readBytes() }

    private fun data(size: Int) = Random(size).nextBytes(size)

    /** Offset of chunk [index] in a file made with [header] (chunks of 64 bytes + 16 bytes of tag). */
    private fun chunkAt(index: Int) = BackupHeader.SIZE + index * (64 + 16)

    @Test
    fun `data of any length comes back unchanged`() {
        listOf(0, 1, 63, 64, 65, 128, 1000).forEach { size ->
            val original = data(size)
            assertArrayEquals("size $size", original, decrypt(encrypt(original)))
        }
    }

    @Test
    fun `header tells format and schema before the password`() {
        val file = encrypt(data(10), header(schema = 3))
        val header = BackupHeader.read(ByteArrayInputStream(file), maxSchemaVersion = 4)
        assertEquals(BackupHeader.FORMAT_VERSION, header.formatVersion)
        assertEquals(3, header.schemaVersion)
    }

    @Test
    fun `the same data is encrypted differently every time`() {
        val original = data(100)
        assert(!encrypt(original).contentEquals(encrypt(original)))
    }

    @Test
    fun `wrong password is recognised on the first chunk`() {
        assertThrows(BackupException.WrongPassword::class.java) { decrypt(encrypt(data(500)), "zle haslo".toCharArray()) }
    }

    @Test
    fun `a changed byte anywhere is detected`() {
        val file = encrypt(data(500))
        listOf(chunkAt(0) + 5, chunkAt(3) + 1, file.size - 1).forEach { at ->
            val changed = file.copyOf().also { it[at] = (it[at].toInt() xor 1).toByte() }
            assertThrows("byte $at", BackupException::class.java) { decrypt(changed) }
        }
    }

    @Test
    fun `a changed header is detected`() {
        val file = encrypt(data(500), header(schema = 4))
        // Schema 4 → 3 in the header: an older schema would pass the check, but not authentication.
        val schemaAt = 16 + 4 + 3
        val changed = file.copyOf().also { it[schemaAt] = 3 }
        assertThrows(BackupException.WrongPassword::class.java) { decrypt(changed) }
    }

    @Test
    fun `cut off file is detected, also on a chunk boundary`() {
        val file = encrypt(data(500))
        assertThrows(BackupException.Damaged::class.java) { decrypt(file.copyOf(chunkAt(3))) }
        assertThrows(BackupException.Damaged::class.java) { decrypt(file.copyOf(chunkAt(3) + 30)) }
        assertThrows(BackupException::class.java) { decrypt(file.copyOf(file.size - 1)) }
    }

    @Test
    fun `swapped or removed chunks are detected`() {
        val file = encrypt(data(500))
        val size = 64 + 16
        val swapped = file.copyOf().also {
            System.arraycopy(file, chunkAt(2), it, chunkAt(3), size)
            System.arraycopy(file, chunkAt(3), it, chunkAt(2), size)
        }
        assertThrows(BackupException.Damaged::class.java) { decrypt(swapped) }
        val removed = file.copyOfRange(0, chunkAt(2)) + file.copyOfRange(chunkAt(3), file.size)
        assertThrows(BackupException.Damaged::class.java) { decrypt(removed) }
    }

    @Test
    fun `backup of a newer app version is refused before the password`() {
        val newer = encrypt(data(10), header(schema = 5))
        val error = assertThrows(BackupException.TooNew::class.java) { decrypt(newer, "obojętne".toCharArray(), maxSchema = 4) }
        assertEquals(5, error.schemaVersion)
    }

    @Test
    fun `other files are not backups`() {
        assertThrows(BackupException.NotABackup::class.java) { decrypt("BEGIN:VCARD\r\nEND:VCARD\r\n".toByteArray()) }
        assertThrows(BackupException.NotABackup::class.java) { decrypt(ByteArray(0)) }
        val headerOnly = encrypt(data(10)).copyOf(BackupHeader.SIZE)
        assertThrows(BackupException.NotABackup::class.java) { decrypt(headerOnly) }
    }
}
