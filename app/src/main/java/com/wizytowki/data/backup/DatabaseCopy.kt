package com.wizytowki.data.backup

import androidx.sqlite.db.SupportSQLiteDatabase
import net.zetetic.database.sqlcipher.SQLiteDatabase
import java.io.File

/**
 * Copies a database table by table (#146): the encrypted database of the app into a plain one for
 * the backup, and a plain one from a backup into a new database encrypted with the phone's key.
 *
 * Only statements on the two connections, no ATTACH: attaching to the open Room database would
 * switch it out of WAL mode. Tables, rows, indexes, AUTOINCREMENT counters and the schema version
 * (user_version) are copied; Android's own `android_metadata` is left to each file.
 */
object DatabaseCopy {
    /** Opens (and creates) [file]; an empty [key] gives a plain SQLite file. */
    fun open(file: File, key: ByteArray, readOnly: Boolean = false): SQLiteDatabase {
        System.loadLibrary("sqlcipher")
        val mode = if (readOnly) SQLiteDatabase.OPEN_READONLY else SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY
        return SQLiteDatabase.openDatabase(file.path, key, null, mode or SQLiteDatabase.NO_LOCALIZED_COLLATORS, null, null)
    }

    private class Item(val type: String, val name: String, val sql: String)

    /** Copies everything of [from] into the empty database [to]. */
    fun copy(from: SupportSQLiteDatabase, to: SupportSQLiteDatabase) {
        val items = from.query(
            "SELECT type, name, sql FROM sqlite_master WHERE sql IS NOT NULL " +
                "AND name NOT LIKE 'sqlite_%' AND name <> 'android_metadata'",
        ).use { c -> buildList { while (c.moveToNext()) add(Item(c.getString(0), c.getString(1), c.getString(2))) } }
        to.beginTransaction()
        try {
            items.filter { it.type == "table" }.forEach { table ->
                to.execSQL(table.sql)
                copyRows(from, to, table.name)
            }
            // Indexes and triggers after the rows: faster, and triggers do not fire on copied rows.
            items.filter { it.type != "table" }.forEach { to.execSQL(it.sql) }
            // The counters as in the source (they also count deleted rows), not the ones inserting made.
            if (hasTable(from, "sqlite_sequence") && hasTable(to, "sqlite_sequence")) {
                to.execSQL("DELETE FROM sqlite_sequence")
                copyRows(from, to, "sqlite_sequence")
            }
            to.setTransactionSuccessful()
        } finally {
            to.endTransaction()
        }
        to.version = from.version
    }

    private fun hasTable(db: SupportSQLiteDatabase, name: String) =
        db.query("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?", arrayOf(name)).use { it.moveToFirst() }

    private fun copyRows(from: SupportSQLiteDatabase, to: SupportSQLiteDatabase, table: String) {
        from.query("SELECT * FROM ${quote(table)}").use { c ->
            val columns = c.columnNames
            val insert = "INSERT INTO ${quote(table)} (${columns.joinToString { quote(it) }}) VALUES (${columns.joinToString { "?" }})"
            val values = arrayOfNulls<Any?>(columns.size)
            while (c.moveToNext()) {
                for (i in columns.indices) {
                    values[i] = when (c.getType(i)) {
                        android.database.Cursor.FIELD_TYPE_NULL -> null
                        android.database.Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                        android.database.Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
                        android.database.Cursor.FIELD_TYPE_BLOB -> c.getBlob(i)
                        else -> c.getString(i)
                    }
                }
                to.execSQL(insert, values)
            }
        }
    }

    private fun quote(name: String) = "\"" + name.replace("\"", "\"\"") + "\""

    /** Number of rows of [table], for checking a backup against its manifest. */
    fun count(db: SupportSQLiteDatabase, table: String): Int =
        db.query("SELECT COUNT(*) FROM ${quote(table)}").use { it.moveToFirst(); it.getInt(0) }

    /** SQLite's own check of the file structure: "ok" when sound. */
    fun integrityOk(db: SupportSQLiteDatabase): Boolean =
        db.query("PRAGMA integrity_check").use { it.moveToFirst() && it.getString(0) == "ok" }
}
