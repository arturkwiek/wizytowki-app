package com.wizytowki.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.TypeConverter
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.wizytowki.data.db.entities.CompanyEntity
import com.wizytowki.data.db.entities.EmploymentHistoryEntity
import com.wizytowki.data.db.entities.PersonEntity
import com.wizytowki.data.db.entities.BusinessCardEntity
import com.wizytowki.data.db.dao.PersonDao
import com.wizytowki.data.db.dao.CompanyDao
import com.wizytowki.data.db.dao.EmploymentHistoryDao
import com.wizytowki.data.db.dao.BusinessCardDao
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.wizytowki.data.db.dao.EventDao
import com.wizytowki.data.db.entities.EventEntity
import com.wizytowki.domain.EventNames
import java.time.LocalDate

/**
 * Schema 2 (#126): company cards without a person – the company keeps its own phones and e-mails,
 * and a card can belong to a company. Only columns are added, so existing data stays as it is.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `companies` ADD COLUMN `phones` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `companies` ADD COLUMN `emails` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `business_cards` ADD COLUMN `companyId` INTEGER")
    }
}

/**
 * Schema 3 (WF-36, #129): events as records. Every free-text event of the cards becomes an event
 * – names differing only in case and spaces are one event, dated by its cards – and the cards
 * point to it. The text column stays until the owner confirms the migration.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(CREATE_EVENTS)
        db.execSQL("ALTER TABLE `business_cards` ADD COLUMN `eventId` INTEGER")
        linkTextEvents(db)
    }
}

/**
 * Cards with an event text but no event get one (WF-36): names differing only in case and spaces
 * are one event, dated by its cards. Needs the text column `event` (schemas 2 and 3).
 */
private fun linkTextEvents(db: SupportSQLiteDatabase) {
    val cards = mutableListOf<Triple<Long, String, String>>()
    db.query("SELECT id, event, scannedAt FROM business_cards WHERE eventId IS NULL AND trim(event) <> '' ORDER BY scannedAt, id").use { c ->
        while (c.moveToNext()) cards += Triple(c.getLong(0), c.getString(1), c.getString(2))
    }
    val now = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
    cards.groupBy { EventNames.key(it.second) }.values.forEach { group ->
        val days = group.mapNotNull { runCatching { LocalDateTime.parse(it.third).toLocalDate() }.getOrNull() }
        // An event already saved under the same name (case and spaces aside) is reused.
        var eventId: Long? = null
        db.query("SELECT id, name FROM events").use { c ->
            while (c.moveToNext()) if (EventNames.key(c.getString(1)) == EventNames.key(group.first().second)) eventId = c.getLong(0)
        }
        val id = eventId ?: db.insert(
            "events",
            SQLiteDatabase.CONFLICT_ABORT,
            ContentValues().apply {
                put("name", EventNames.clean(group.first().second))
                put("dateFrom", days.minOrNull()?.toString())
                put("dateTo", days.maxOrNull()?.toString())
                put("place", "")
                put("createdAt", now)
            },
        )
        group.forEach { card -> db.execSQL("UPDATE business_cards SET eventId = ? WHERE id = ?", arrayOf<Any>(id, card.first)) }
    }
}

/**
 * Schema 4 (#144): a job may have no company – a position without a company name no longer
 * creates a company without a name – and the old free-text event of the cards is gone (after
 * schema 3 every event text has an event; any left over gets one first). SQLite cannot change a
 * column's NOT NULL or drop a column in every version, so both tables are rebuilt with all rows.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        linkTextEvents(db)

        db.execSQL(CREATE_JOBS_4.replace("`employment_history`", "`employment_history_new`"))
        db.execSQL(
            "INSERT INTO `employment_history_new` (id, personId, companyId, positionPl, positionEn, departmentPl, departmentEn, dateFrom, dateTo, isCurrent) " +
                "SELECT id, personId, companyId, positionPl, positionEn, departmentPl, departmentEn, dateFrom, dateTo, isCurrent FROM `employment_history`",
        )
        db.execSQL("DROP TABLE `employment_history`")
        db.execSQL("ALTER TABLE `employment_history_new` RENAME TO `employment_history`")

        db.execSQL(CREATE_CARDS_4.replace("`business_cards`", "`business_cards_new`"))
        db.execSQL(
            "INSERT INTO `business_cards_new` (id, personId, frontPhotoPath, backPhotoPath, rawOcrText, scannedAt, location, companyId, eventId) " +
                "SELECT id, personId, frontPhotoPath, backPhotoPath, rawOcrText, scannedAt, location, companyId, eventId FROM `business_cards`",
        )
        db.execSQL("DROP TABLE `business_cards`")
        db.execSQL("ALTER TABLE `business_cards_new` RENAME TO `business_cards`")
    }
}

/** Tables exactly as Room creates them in schema 4 (app/schemas/.../4.json). */
private const val CREATE_JOBS_4 = "CREATE TABLE IF NOT EXISTS `employment_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
    "`personId` INTEGER NOT NULL, `companyId` INTEGER, `positionPl` TEXT NOT NULL, `positionEn` TEXT NOT NULL, " +
    "`departmentPl` TEXT NOT NULL, `departmentEn` TEXT NOT NULL, `dateFrom` TEXT, `dateTo` TEXT, `isCurrent` INTEGER NOT NULL)"

private const val CREATE_CARDS_4 = "CREATE TABLE IF NOT EXISTS `business_cards` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
    "`personId` INTEGER NOT NULL, `frontPhotoPath` TEXT NOT NULL, `backPhotoPath` TEXT NOT NULL, `rawOcrText` TEXT NOT NULL, " +
    "`scannedAt` TEXT NOT NULL, `location` TEXT NOT NULL, `companyId` INTEGER, `eventId` INTEGER)"

/** The events table exactly as Room creates it in schema 3 (app/schemas/.../3.json). */
private const val CREATE_EVENTS = "CREATE TABLE IF NOT EXISTS `events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
    "`name` TEXT NOT NULL, `dateFrom` TEXT, `dateTo` TEXT, `place` TEXT NOT NULL, `createdAt` TEXT NOT NULL)"

@Database(
    entities = [
        PersonEntity::class,
        CompanyEntity::class,
        EmploymentHistoryEntity::class,
        BusinessCardEntity::class,
        EventEntity::class,
    ],
    version = 4,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class WizytowkiDatabase : RoomDatabase() {
    abstract fun personDao(): PersonDao
    abstract fun companyDao(): CompanyDao
    abstract fun employmentHistoryDao(): EmploymentHistoryDao
    abstract fun businessCardDao(): BusinessCardDao
    abstract fun eventDao(): EventDao

    companion object {
        @Volatile
        private var instance: WizytowkiDatabase? = null

        fun getInstance(context: Context, passphrase: ByteArray): WizytowkiDatabase {
            return instance ?: synchronized(this) {
                instance?.let { return it }
                val db = build(context, NAME, passphrase)
                instance = db
                db
            }
        }

        const val NAME = "wizytowki.db"

        /** A database file [name] with all migrations; tests use their own file (#146). */
        fun build(context: Context, name: String, passphrase: ByteArray): WizytowkiDatabase {
            // sqlcipher-android (#147): the native library is loaded before the first database
            // (again is harmless). The factory gets the same key bytes as the former SupportFactory did.
            System.loadLibrary("sqlcipher")
            return Room.databaseBuilder(context.applicationContext, WizytowkiDatabase::class.java, name)
                .openHelperFactory(SupportOpenHelperFactory(passphrase))
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
        }
    }
}

class Converters {
    private val formatter = DateTimeFormatter.ISO_LOCAL_DATE_TIME

    @TypeConverter
    fun fromLocalDateTime(value: String?): LocalDateTime? {
        return value?.let { LocalDateTime.parse(it, formatter) }
    }

    @TypeConverter
    fun toLocalDateTime(value: LocalDateTime?): String? {
        return value?.format(formatter)
    }

    @TypeConverter
    fun fromLocalDate(value: String?): LocalDate? = value?.let { LocalDate.parse(it) }

    @TypeConverter
    fun toLocalDate(value: LocalDate?): String? = value?.toString()
}
