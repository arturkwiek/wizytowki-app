package com.wizytowki.data.backup

import android.util.Log
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wizytowki.data.db.WizytowkiDatabase
import com.wizytowki.data.db.entities.BusinessCardEntity
import com.wizytowki.data.db.entities.CompanyEntity
import com.wizytowki.data.db.entities.EmploymentHistoryEntity
import com.wizytowki.data.db.entities.EventEntity
import com.wizytowki.data.db.entities.PersonEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Backup on the emulator (#146): save → wipe → restore → compare, with photos; a wrong password
 * changes nothing; a backup of an older schema is migrated. Own database file and folders, never
 * the app's real data.
 */
@RunWith(AndroidJUnit4::class)
class LocalBackupTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "backup-test.db"
    private val key = ByteArray(32) { (it * 7).toByte() }
    private val password = "Zażółć gęślą jaźń 123".toCharArray()
    private val root = File(context.cacheDir, "backup-test")
    private val paths = BackupPaths(context.getDatabasePath(name), File(root, "cards"), File(root, "no_backup"), File(root, "files"))
    private val time = LocalDateTime.of(2026, 12, 6, 10, 15)

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        WizytowkiDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Before
    fun setUp() {
        clean()
        listOf(paths.cards, paths.noBackup, paths.files).forEach { it.mkdirs() }
    }

    @After
    fun clean() {
        root.deleteRecursively()
        context.deleteDatabase(name)
        context.deleteDatabase("backup-v3.db")
    }

    private fun open() = WizytowkiDatabase.build(context, name, key)

    private fun photo(name: String, seed: Int) = File(paths.cards, name).apply { writeBytes(ByteArray(5_000 + seed) { (it * seed).toByte() }) }

    private fun backup(db: WizytowkiDatabase, settings: Map<String, String> = emptyMap()): ByteArray = ByteArrayOutputStream().also { out ->
        LocalBackup.create(db.openHelper.writableDatabase, { block -> db.runInTransaction(block) }, paths, settings, "test", out, password, iterations = 1_000)
    }.toByteArray()

    private fun restore(file: ByteArray): Map<String, String>? {
        val manifest = LocalBackup.prepare(ByteArrayInputStream(file), password, maxSchemaVersion = 4, paths)
        LocalBackup.stage(paths, key, manifest)
        return LocalBackup.applyPending(paths, time)
    }

    @Test
    fun saveWipeRestoreCompare() = runBlocking {
        val front = photo("card_1_front.jpg", 3)
        val back = photo("card_1_back.jpg", 5)
        val originalPhotos = listOf(front.readBytes(), back.readBytes())
        val file = open().let { db ->
            val companyId = db.companyDao().insert(CompanyEntity(name = "ACME Polska Sp. z o.o.", nip = "5260250995"))
            val personId = db.personDao().insert(PersonEntity(firstName = "Łukasz", lastName = "Żółkiewski", phones = "+48600100200", comment = "Poznany na targach", currentCompanyId = companyId))
            db.employmentHistoryDao().insert(EmploymentHistoryEntity(personId = personId, companyId = companyId, positionPl = "Dyrektor sprzedaży"))
            val eventId = db.eventDao().insert(EventEntity(name = "Targi Łódź", dateFrom = LocalDate.of(2026, 11, 13), place = "Łódź"))
            db.businessCardDao().insert(BusinessCardEntity(personId = personId, frontPhotoPath = front.path, backPhotoPath = back.path, rawOcrText = "Łukasz Żółkiewski", eventId = eventId))
            // A deleted person: the next new person must not get its id back.
            db.personDao().delete(db.personDao().insert(PersonEntity(firstName = "Usunięty", lastName = "")))
            backup(db, mapOf("myCardId" to "1")).also { db.close() }
        }

        // Wipe, then other "current" data that the restore replaces and keeps aside.
        context.deleteDatabase(name)
        paths.cards.deleteRecursively()
        paths.cards.mkdirs()
        val currentPhoto = photo("current.jpg", 9).readBytes()
        open().let { db ->
            db.personDao().insert(PersonEntity(firstName = "Obecny", lastName = "Kontakt"))
            db.close()
        }

        assertEquals(mapOf("myCardId" to "1"), restore(file))

        open().let { db ->
            val person = db.personDao().getAllPersons().first().single()
            assertEquals("Łukasz Żółkiewski", "${person.firstName} ${person.lastName}")
            assertEquals("Poznany na targach", person.comment)
            assertEquals("ACME Polska Sp. z o.o.", db.companyDao().getAllCompanies().first().single().name)
            assertEquals("Dyrektor sprzedaży", db.employmentHistoryDao().getHistoryByPerson(person.id).first().single().positionPl)
            assertEquals("Targi Łódź", db.eventDao().getAllEvents().first().single().name)
            val card = db.businessCardDao().getAllCards().first().single()
            assertEquals(File(paths.cards, "card_1_front.jpg").path, card.frontPhotoPath)
            assertArrayEquals(originalPhotos[0], File(card.frontPhotoPath).readBytes())
            assertArrayEquals(originalPhotos[1], File(card.backPhotoPath).readBytes())
            assertEquals(3L, db.personDao().insert(PersonEntity(firstName = "Nowy", lastName = "")))
            db.close()
        }
        val aside = File(paths.files, "backup_before_restore_20261206_101500")
        assertTrue(File(aside, name).isFile)
        assertArrayEquals(currentPhoto, File(aside, "cards/current.jpg").readBytes())
        assertFalse(File(paths.cards, "current.jpg").exists())
        assertFalse(paths.staging.exists() || paths.pending.exists() || paths.restored.exists())
    }

    @Test
    fun wrongPasswordOrDamagedFileChangesNothing() = runBlocking {
        photo("card_2_front.jpg", 2)
        val file = open().let { db ->
            val personId = db.personDao().insert(PersonEntity(firstName = "Anna", lastName = "Nowak"))
            db.businessCardDao().insert(BusinessCardEntity(personId = personId, frontPhotoPath = File(paths.cards, "card_2_front.jpg").path))
            backup(db).also { db.close() }
        }

        assertThrows(BackupException.WrongPassword::class.java) {
            LocalBackup.prepare(ByteArrayInputStream(file), "inne hasło".toCharArray(), 4, paths)
        }
        val damaged = file.copyOf().also { it[it.size / 2] = (it[it.size / 2].toInt() xor 0x55).toByte() }
        // One chunk here: damage in it reads as "wrong password or damaged start" – either way refused.
        assertThrows(BackupException::class.java) { LocalBackup.prepare(ByteArrayInputStream(damaged), password, 4, paths) }

        assertFalse(paths.staging.exists())
        assertNull(LocalBackup.applyPending(paths, time))
        open().let { db ->
            assertEquals("Anna", db.personDao().getAllPersons().first().single().firstName)
            db.close()
        }
        assertTrue(File(paths.cards, "card_2_front.jpg").isFile)
    }

    @Test
    fun olderSchemaIsMigratedAfterRestore() = runBlocking {
        photo("card_3_front.jpg", 4)
        helper.createDatabase("backup-v3.db", 3).use { db ->
            db.execSQL(
                "INSERT INTO persons (id, firstName, lastName, phones, emails, websites, socialProfiles, comment, currentCompanyId, createdAt, updatedAt) " +
                    "VALUES (1, 'Józef', 'Żak', '', '', '', '', '', NULL, '2026-11-13T23:37:00', '2026-11-13T23:37:00')",
            )
            db.execSQL(
                "INSERT INTO business_cards (id, personId, frontPhotoPath, backPhotoPath, rawOcrText, scannedAt, location, event, companyId, eventId) " +
                    "VALUES (1, 1, '/data/inny/telefon/cards/card_3_front.jpg', '', 'Józef Żak', '2026-11-13T23:37:00', '', '', NULL, NULL)",
            )
        }
        val file = DatabaseCopy.open(context.getDatabasePath("backup-v3.db"), ByteArray(0)).use { v3 ->
            ByteArrayOutputStream().also { out ->
                LocalBackup.create(v3, { it() }, paths, emptyMap(), "old", out, password, iterations = 1_000)
            }.toByteArray()
        }
        assertEquals(3, BackupHeader.read(ByteArrayInputStream(file), 4).schemaVersion)

        restore(file)

        open().let { db ->
            assertEquals("Józef", db.personDao().getAllPersons().first().single().firstName)
            assertEquals(File(paths.cards, "card_3_front.jpg").path, db.businessCardDao().getAllCards().first().single().frontPhotoPath)
            db.close()
        }
    }

    /** How long the key takes with the real number of iterations on this device. */
    @Test
    fun keyDerivationTime() {
        val header = BackupHeader.create(4)
        val start = System.nanoTime()
        BackupCipher.deriveKey(password, header)
        Log.i("LocalBackupTest", "PBKDF2 ${header.iterations} iterations: ${(System.nanoTime() - start) / 1_000_000} ms")
    }
}
