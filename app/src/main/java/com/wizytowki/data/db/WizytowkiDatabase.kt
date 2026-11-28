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
import net.sqlcipher.database.SupportFactory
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
        val cards = mutableListOf<Triple<Long, String, String>>()
        db.query("SELECT id, event, scannedAt FROM business_cards WHERE trim(event) <> '' ORDER BY scannedAt, id").use { c ->
            while (c.moveToNext()) cards += Triple(c.getLong(0), c.getString(1), c.getString(2))
        }
        val now = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        cards.groupBy { EventNames.key(it.second) }.values.forEach { group ->
            val days = group.mapNotNull { runCatching { LocalDateTime.parse(it.third).toLocalDate() }.getOrNull() }
            val values = ContentValues().apply {
                put("name", EventNames.clean(group.first().second))
                put("dateFrom", days.minOrNull()?.toString())
                put("dateTo", days.maxOrNull()?.toString())
                put("place", "")
                put("createdAt", now)
            }
            val eventId = db.insert("events", SQLiteDatabase.CONFLICT_ABORT, values)
            group.forEach { card -> db.execSQL("UPDATE business_cards SET eventId = ? WHERE id = ?", arrayOf<Any>(eventId, card.first)) }
        }
    }
}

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
    version = 3,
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
                // SupportFactory clears the passphrase array after opening the database.
                val factory = SupportFactory(passphrase)
                val db = Room.databaseBuilder(
                    context.applicationContext,
                    WizytowkiDatabase::class.java,
                    "wizytowki.db"
                )
                    .openHelperFactory(factory)
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                instance = db
                db
            }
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
