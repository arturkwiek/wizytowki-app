package com.wizytowki.data

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wizytowki.data.db.MIGRATION_3_4
import com.wizytowki.data.db.WizytowkiDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Schema 3 → 4 (#144) on the saved schema 3 (app/schemas): every job and card is kept with all
 * its values, a job may now have no company, the old event text is gone – a text without an
 * event gets one first – and the result matches schema 4 exactly.
 */
@RunWith(AndroidJUnit4::class)
class Migration3To4Test {
    private val name = "migration-3-4-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        WizytowkiDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun jobsAndCardsSurvive() {
        helper.createDatabase(name, 3).use { db ->
            db.execSQL(
                "INSERT INTO persons (id, firstName, lastName, phones, emails, websites, socialProfiles, comment, currentCompanyId, createdAt, updatedAt) " +
                    "VALUES (1, 'Łukasz', 'Żółkiewski', '+48600100200', 'l.z@acme.pl', '', '', 'z targów', 7, '2026-11-13T23:37:00', '2026-11-14T10:00:00')",
            )
            db.execSQL(
                "INSERT INTO companies (id, name, nip, website, emailDomain, addressPl, addressEn, descriptionPl, descriptionEn, phones, emails, createdAt, updatedAt) " +
                    "VALUES (7, 'ACME S.A.', '5260250995', 'acme.pl', 'acme.pl', 'ul. Długa 5', '', '', '', '', '', '2026-11-13T23:37:00', '2026-11-13T23:37:00')",
            )
            db.execSQL(
                "INSERT INTO employment_history (id, personId, companyId, positionPl, positionEn, departmentPl, departmentEn, dateFrom, dateTo, isCurrent) " +
                    "VALUES (3, 1, 7, 'Prezes zarządu', 'CEO', 'Zarząd', '', '2026-11-13T23:37:00', NULL, 1)",
            )
            db.execSQL(
                "INSERT INTO events (id, name, dateFrom, dateTo, place, createdAt) VALUES (4, 'Targi Infosystem', '2026-11-13', '2026-11-14', 'Poznań', '2026-11-13T09:00:00')",
            )
            card(db, 10, eventText = "Targi Infosystem", eventId = 4)
            card(db, 11, eventText = "  targi  INFOSYSTEM ", eventId = null)
            card(db, 12, eventText = "Meetup w Łodzi", eventId = null)
            card(db, 13, eventText = "", eventId = null)
        }

        helper.runMigrationsAndValidate(name, 4, true, MIGRATION_3_4).use { db ->
            assertEquals(
                listOf("3|1|7|Prezes zarządu|CEO|Zarząd||2026-11-13T23:37:00|null|1"),
                rows(db, "SELECT id, personId, companyId, positionPl, positionEn, departmentPl, departmentEn, dateFrom, dateTo, isCurrent FROM employment_history"),
            )
            assertEquals(
                listOf(
                    "10|1|/cards/10_f.jpg|/cards/10_b.jpg|OCR 10 Łódź|2026-11-13T10:00:00|52.40640, 16.92520|null|4",
                    "11|1|/cards/11_f.jpg|/cards/11_b.jpg|OCR 11 Łódź|2026-11-13T10:00:00|52.40640, 16.92520|null|4",
                    "12|1|/cards/12_f.jpg|/cards/12_b.jpg|OCR 12 Łódź|2026-11-13T10:00:00|52.40640, 16.92520|null|5",
                    "13|1|/cards/13_f.jpg|/cards/13_b.jpg|OCR 13 Łódź|2026-11-13T10:00:00|52.40640, 16.92520|null|null",
                ),
                rows(db, "SELECT id, personId, frontPhotoPath, backPhotoPath, rawOcrText, scannedAt, location, companyId, eventId FROM business_cards ORDER BY id"),
            )
            assertEquals(listOf("4|Targi Infosystem", "5|Meetup w Łodzi"), rows(db, "SELECT id, name FROM events ORDER BY id"))
            // A job without a company is now allowed.
            db.execSQL("INSERT INTO employment_history (personId, companyId, positionPl, positionEn, departmentPl, departmentEn, isCurrent) VALUES (1, NULL, '', 'Founder', '', '', 0)")
            assertEquals(listOf("2"), rows(db, "SELECT COUNT(*) FROM employment_history"))
        }
    }

    private fun card(db: SupportSQLiteDatabase, id: Long, eventText: String, eventId: Long?) {
        db.execSQL(
            "INSERT INTO business_cards (id, personId, frontPhotoPath, backPhotoPath, rawOcrText, scannedAt, location, event, companyId, eventId) " +
                "VALUES (?, 1, ?, ?, ?, '2026-11-13T10:00:00', '52.40640, 16.92520', ?, NULL, ?)",
            arrayOf<Any?>(id, "/cards/${id}_f.jpg", "/cards/${id}_b.jpg", "OCR $id Łódź", eventText, eventId),
        )
    }

    private fun rows(db: SupportSQLiteDatabase, sql: String): List<String> {
        val out = mutableListOf<String>()
        db.query(sql).use { c ->
            while (c.moveToNext()) out += (0 until c.columnCount).joinToString("|") { if (c.isNull(it)) "null" else c.getString(it) }
        }
        return out
    }
}
