package com.wizytowki.data

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wizytowki.data.db.MIGRATION_2_3
import com.wizytowki.data.db.WizytowkiDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Schema 2 → 3 (WF-36, #129) on the saved schema 2 (app/schemas): free-text events become
 * events, names differing only in case and spaces are merged, cards point to them, the text
 * stays, and the result matches schema 3 exactly.
 */
@RunWith(AndroidJUnit4::class)
class Migration2To3Test {
    private val name = "migration-2-3-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        WizytowkiDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun textEventsBecomeEvents() {
        helper.createDatabase(name, 2).use { db ->
            db.execSQL(
                "INSERT INTO persons (id, firstName, lastName, phones, emails, websites, socialProfiles, comment, currentCompanyId, createdAt, updatedAt) " +
                    "VALUES (1, 'Łukasz', 'Żółkiewski', '', '', '', '', '', NULL, '2026-11-13T23:37:00', '2026-11-13T23:37:00')",
            )
            card(db, 1, "Targi Infosystem", "2026-11-13T10:00:00")
            card(db, 2, "  targi   INFOSYSTEM ", "2026-11-14T16:30:00")
            card(db, 3, "Meetup w Łodzi", "2026-11-20T18:00:00")
            card(db, 4, "", "2026-11-21T09:00:00")
            card(db, 5, "   ", "2026-11-22T09:00:00")
        }

        helper.runMigrationsAndValidate(name, 3, true, MIGRATION_2_3).use { db ->
            val events = mutableListOf<List<String?>>()
            db.query("SELECT id, name, dateFrom, dateTo, place FROM events ORDER BY id").use { c ->
                while (c.moveToNext()) events += listOf(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4))
            }
            assertEquals(
                listOf(
                    listOf("1", "Targi Infosystem", "2026-11-13", "2026-11-14", ""),
                    listOf("2", "Meetup w Łodzi", "2026-11-20", "2026-11-20", ""),
                ),
                events,
            )
            val cards = mutableListOf<Pair<String?, String>>()
            db.query("SELECT eventId, event FROM business_cards ORDER BY id").use { c ->
                while (c.moveToNext()) cards += (if (c.isNull(0)) null else c.getString(0)) to c.getString(1)
            }
            assertEquals(
                listOf("1" to "Targi Infosystem", "1" to "  targi   INFOSYSTEM ", "2" to "Meetup w Łodzi", null to "", null to "   "),
                cards,
            )
        }
    }

    private fun card(db: androidx.sqlite.db.SupportSQLiteDatabase, id: Long, event: String, scannedAt: String) {
        db.execSQL(
            "INSERT INTO business_cards (id, personId, frontPhotoPath, backPhotoPath, rawOcrText, scannedAt, location, event, companyId) " +
                "VALUES (?, 1, '/cards/f.jpg', '', '', ?, '', ?, NULL)",
            arrayOf<Any>(id, scannedAt, event),
        )
    }
}
