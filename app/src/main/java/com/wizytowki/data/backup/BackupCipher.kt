package com.wizytowki.data.backup

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Why a backup file cannot be read (#146). */
sealed class BackupException(message: String) : IOException(message) {
    /** Not a backup of this app at all. */
    class NotABackup : BackupException("Not a Wizytówki backup")

    /** Written by a newer app version: a newer file format or database schema. */
    class TooNew(val formatVersion: Int, val schemaVersion: Int) : BackupException("Backup from a newer app version")

    /** The first part does not decrypt: a wrong password (or a damaged start of the file). */
    class WrongPassword : BackupException("Wrong password")

    /** A later part does not decrypt, is missing or the contents are inconsistent. */
    class Damaged(detail: String) : BackupException("Damaged backup: $detail")
}

/**
 * The unencrypted start of a backup file (#146). It tells which format and database schema the
 * backup has, before the password is asked, and is authenticated with every encrypted chunk, so
 * changing it makes the whole file unreadable.
 */
class BackupHeader(
    val formatVersion: Int,
    val schemaVersion: Int,
    val iterations: Int,
    val salt: ByteArray,
    val noncePrefix: ByteArray,
    val chunkSize: Int,
) {
    fun toBytes(): ByteArray {
        val buffer = ByteBuffer.allocate(SIZE)
        buffer.put(MAGIC).putInt(formatVersion).putInt(schemaVersion).putInt(iterations)
        buffer.put(salt).put(noncePrefix).putInt(chunkSize)
        return buffer.array()
    }

    companion object {
        /** "WIZYTOWKI-KOPIA" and a newline: the file says what it is even in a text editor. */
        private val MAGIC = "WIZYTOWKI-KOPIA\n".toByteArray(Charsets.US_ASCII)
        const val FORMAT_VERSION = 1
        const val SALT_BYTES = 16
        const val NONCE_PREFIX_BYTES = 8
        const val SIZE = 16 + 4 + 4 + 4 + SALT_BYTES + NONCE_PREFIX_BYTES + 4

        /** OWASP 2023 for PBKDF2-HMAC-SHA256; kept in the header, so it can grow in later versions. */
        const val DEFAULT_ITERATIONS = 600_000
        const val DEFAULT_CHUNK_SIZE = 1 shl 20

        fun create(schemaVersion: Int, iterations: Int = DEFAULT_ITERATIONS, chunkSize: Int = DEFAULT_CHUNK_SIZE): BackupHeader {
            val random = SecureRandom()
            return BackupHeader(
                FORMAT_VERSION, schemaVersion, iterations,
                ByteArray(SALT_BYTES).also(random::nextBytes),
                ByteArray(NONCE_PREFIX_BYTES).also(random::nextBytes),
                chunkSize,
            )
        }

        /**
         * Reads the header. [maxSchemaVersion] is the app's own database version: a backup of a newer
         * schema cannot be restored (an older one is migrated by the app, like an old database).
         */
        fun read(input: InputStream, maxSchemaVersion: Int): BackupHeader {
            val bytes = ByteArray(SIZE)
            try {
                DataInputStream(input).readFully(bytes)
            } catch (e: EOFException) {
                throw BackupException.NotABackup()
            }
            val buffer = ByteBuffer.wrap(bytes)
            val magic = ByteArray(MAGIC.size).also { buffer.get(it) }
            if (!magic.contentEquals(MAGIC)) throw BackupException.NotABackup()
            val format = buffer.int
            val schema = buffer.int
            if (format > FORMAT_VERSION || schema > maxSchemaVersion) throw BackupException.TooNew(format, schema)
            val iterations = buffer.int
            val salt = ByteArray(SALT_BYTES).also { buffer.get(it) }
            val prefix = ByteArray(NONCE_PREFIX_BYTES).also { buffer.get(it) }
            val chunkSize = buffer.int
            if (format < 1 || schema < 1 || iterations !in 1..MAX_ITERATIONS || chunkSize !in 1..MAX_CHUNK_SIZE) {
                throw BackupException.NotABackup()
            }
            return BackupHeader(format, schema, iterations, salt, prefix, chunkSize)
        }

        private const val MAX_ITERATIONS = 10_000_000
        private const val MAX_CHUNK_SIZE = 16 shl 20
    }
}

/**
 * Encryption of a backup (#146): AES-256-GCM with a key from the password (PBKDF2-HMAC-SHA256).
 *
 * The data is cut into chunks of [BackupHeader.chunkSize], each sealed on its own, so a backup of
 * any size is written and read without holding it in memory. Each chunk has its own nonce (random
 * prefix + chunk number) and is bound to the header, its number and whether it is the last one:
 * a changed, swapped, removed or cut-off chunk is detected.
 */
object BackupCipher {
    private const val TAG_BYTES = 16
    private const val KEY_BITS = 256

    fun deriveKey(password: CharArray, header: BackupHeader): SecretKeySpec {
        val spec = PBEKeySpec(password, header.salt, header.iterations, KEY_BITS)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    /** Writes [header] to [out] and returns the stream that encrypts everything written to it. */
    fun encrypt(out: OutputStream, password: CharArray, header: BackupHeader): OutputStream {
        val key = deriveKey(password, header)
        val headerBytes = header.toBytes()
        out.write(headerBytes)
        return EncryptingStream(out, key, header, headerBytes)
    }

    /** Reads the header from [input] and returns it with the stream of the decrypted data. */
    fun decrypt(input: InputStream, password: CharArray, maxSchemaVersion: Int): Pair<BackupHeader, InputStream> {
        val header = BackupHeader.read(input, maxSchemaVersion)
        return header to DecryptingStream(input, deriveKey(password, header), header, header.toBytes())
    }

    private fun cipher(mode: Int, key: SecretKeySpec, header: BackupHeader, headerBytes: ByteArray, index: Int, last: Boolean): Cipher {
        if (index < 0) throw BackupException.Damaged("too many chunks")
        val nonce = ByteBuffer.allocate(header.noncePrefix.size + 4).put(header.noncePrefix).putInt(index).array()
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(TAG_BYTES * 8, nonce))
            updateAAD(ByteBuffer.allocate(headerBytes.size + 5).put(headerBytes).putInt(index).put(if (last) 1 else 0).array())
        }
    }

    private class EncryptingStream(
        out: OutputStream,
        private val key: SecretKeySpec,
        private val header: BackupHeader,
        private val headerBytes: ByteArray,
    ) : OutputStream() {
        private val out = DataOutputStream(out)
        private val buffer = ByteArray(header.chunkSize)
        private var filled = 0
        private var index = 0
        private var closed = false

        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        override fun write(b: ByteArray, off: Int, len: Int) {
            check(!closed) { "Closed" }
            var from = off
            val end = off + len
            while (from < end) {
                // A full chunk is sealed only when more data comes: the last chunk must be marked as last.
                if (filled == buffer.size) seal(last = false)
                val n = minOf(end - from, buffer.size - filled)
                System.arraycopy(b, from, buffer, filled, n)
                filled += n
                from += n
            }
        }

        private fun seal(last: Boolean) {
            out.write(cipher(Cipher.ENCRYPT_MODE, key, header, headerBytes, index++, last).doFinal(buffer, 0, filled))
            filled = 0
        }

        override fun flush() = out.flush()

        /** Seals the last chunk (empty when the data ended on a chunk boundary). */
        override fun close() {
            if (closed) return
            closed = true
            try {
                seal(last = true)
                buffer.fill(0)
            } finally {
                out.close()
            }
        }
    }

    private class DecryptingStream(
        input: InputStream,
        private val key: SecretKeySpec,
        private val header: BackupHeader,
        private val headerBytes: ByteArray,
    ) : InputStream() {
        private val input = PushbackInputStream(input, 1)
        private val sealed = ByteArray(header.chunkSize + TAG_BYTES)
        private var plain = ByteArray(0)
        private var position = 0
        private var index = 0
        private var finished = false

        override fun read(): Int {
            if (!fill()) return -1
            return plain[position++].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (!fill()) return -1
            val n = minOf(len, plain.size - position)
            System.arraycopy(plain, position, b, off, n)
            position += n
            return n
        }

        /** Makes sure unread data is buffered; false at the authenticated end of the data. */
        private fun fill(): Boolean {
            while (position == plain.size) {
                if (finished) return false
                val size = readChunk()
                // The chunk is the last one when nothing follows it.
                val next = input.read()
                val last = next == -1
                if (!last) input.unread(next)
                plain = try {
                    cipher(Cipher.DECRYPT_MODE, key, header, headerBytes, index, last).doFinal(sealed, 0, size)
                } catch (e: AEADBadTagException) {
                    throw if (index == 0) BackupException.WrongPassword() else BackupException.Damaged("chunk $index")
                }
                position = 0
                index++
                finished = last
            }
            return true
        }

        private fun readChunk(): Int {
            var size = 0
            while (size < sealed.size) {
                val n = input.read(sealed, size, sealed.size - size)
                if (n < 0) break
                size += n
            }
            if (size < TAG_BYTES) throw if (index == 0) BackupException.NotABackup() else BackupException.Damaged("cut off")
            return size
        }

        override fun close() = input.close()
    }
}
