package com.wizytowki.data

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wizytowki.data.db.MIGRATION_1_2
import com.wizytowki.data.db.MIGRATION_2_3
import com.wizytowki.data.db.MIGRATION_3_4
import com.wizytowki.data.db.WizytowkiDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Schema 1 → 2 (#126) → 3 (#129) → 4 (#144) on a database written the way version 1 of the app wrote it:
 * every person, company, job and card is kept, the new columns start empty and the card's event
 * text becomes an event. (Encryption is left out – SQLCipher does not change the schema.)
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "migration-test.db"

    @Test
    fun version1DataSurvivesTheMigration() = runBlocking {
        context.deleteDatabase(name)
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name).apply { parentFile?.mkdirs() }, null).use { db ->
            V1_TABLES.forEach { db.execSQL(it) }
            db.execSQL(
                "INSERT INTO persons (id, firstName, lastName, phones, emails, websites, socialProfiles, comment, currentCompanyId, createdAt, updatedAt) " +
                    "VALUES (1, 'Łukasz', 'Żółkiewski', '+48600100200', 'l.z@acme.pl', '', '', 'z targów', 7, '2026-11-13T23:37:00', '2026-11-13T23:37:00')",
            )
            db.execSQL(
                "INSERT INTO companies (id, name, nip, website, emailDomain, addressPl, addressEn, descriptionPl, descriptionEn, createdAt, updatedAt) " +
                    "VALUES (7, 'ACME S.A.', '5260250995', 'acme.pl', 'acme.pl', 'ul. Długa 5', '', '', '', '2026-11-13T23:37:00', '2026-11-13T23:37:00')",
            )
            db.execSQL(
                "INSERT INTO employment_history (id, personId, companyId, positionPl, positionEn, departmentPl, departmentEn, dateFrom, dateTo, isCurrent) " +
                    "VALUES (1, 1, 7, 'Prezes', '', '', '', '2026-11-13T23:37:00', NULL, 1)",
            )
            db.execSQL(
                "INSERT INTO business_cards (id, personId, frontPhotoPath, backPhotoPath, rawOcrText, scannedAt, location, event) " +
                    "VALUES (1, 1, '/cards/f.jpg', '/cards/b.jpg', 'Łukasz Żółkiewski', '2026-11-13T23:37:00', '52.40640, 16.92520', 'Targi')",
            )
            db.version = 1
        }

        val room = Room.databaseBuilder(context, WizytowkiDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build()
        try {
            val person = room.personDao().getPersonById(1).first()!!
            assertEquals("Żółkiewski", person.lastName)
            assertEquals("z targów", person.comment)
            val company = room.companyDao().getCompanyById(7).first()!!
            assertEquals("ACME S.A.", company.name)
            assertEquals("", company.phones)
            assertEquals("", company.emails)
            assertEquals("Prezes", room.employmentHistoryDao().getHistoryByPerson(1).first().single().positionPl)
            val card = room.businessCardDao().getCardsByPerson(1).first().single()
            assertNull(card.companyId)
            val event = room.eventDao().getEventById(card.eventId!!).first()!!
            assertEquals("Targi", event.name)
            assertEquals(java.time.LocalDate.of(2026, 11, 13), event.dateFrom)
        } finally {
            room.close()
            context.deleteDatabase(name)
        }
    }

    private companion object {
        /** Tables exactly as Room created them in schema 1 (from the generated WizytowkiDatabase_Impl). */
        val V1_TABLES = listOf(
            "CREATE TABLE IF NOT EXISTS `persons` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `firstName` TEXT NOT NULL, `lastName` TEXT NOT NULL, `phones` TEXT NOT NULL, `emails` TEXT NOT NULL, `websites` TEXT NOT NULL, `socialProfiles` TEXT NOT NULL, `comment` TEXT NOT NULL, `currentCompanyId` INTEGER, `createdAt` TEXT NOT NULL, `updatedAt` TEXT NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `companies` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `nip` TEXT NOT NULL, `website` TEXT NOT NULL, `emailDomain` TEXT NOT NULL, `addressPl` TEXT NOT NULL, `addressEn` TEXT NOT NULL, `descriptionPl` TEXT NOT NULL, `descriptionEn` TEXT NOT NULL, `createdAt` TEXT NOT NULL, `updatedAt` TEXT NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `employment_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `personId` INTEGER NOT NULL, `companyId` INTEGER NOT NULL, `positionPl` TEXT NOT NULL, `positionEn` TEXT NOT NULL, `departmentPl` TEXT NOT NULL, `departmentEn` TEXT NOT NULL, `dateFrom` TEXT, `dateTo` TEXT, `isCurrent` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `business_cards` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `personId` INTEGER NOT NULL, `frontPhotoPath` TEXT NOT NULL, `backPhotoPath` TEXT NOT NULL, `rawOcrText` TEXT NOT NULL, `scannedAt` TEXT NOT NULL, `location` TEXT NOT NULL, `event` TEXT NOT NULL)",
        )
    }
}
