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

@Database(
    entities = [
        PersonEntity::class,
        CompanyEntity::class,
        EmploymentHistoryEntity::class,
        BusinessCardEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class WizytowkiDatabase : RoomDatabase() {
    abstract fun personDao(): PersonDao
    abstract fun companyDao(): CompanyDao
    abstract fun employmentHistoryDao(): EmploymentHistoryDao
    abstract fun businessCardDao(): BusinessCardDao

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
                    .addMigrations(MIGRATION_1_2)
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
}
