package com.wizytowki.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.wizytowki.data.db.entities.PersonEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonDao {
    @Insert
    suspend fun insert(person: PersonEntity): Long

    @Update
    suspend fun update(person: PersonEntity)

    @Query("SELECT * FROM persons WHERE id = :id")
    fun getPersonById(id: Long): Flow<PersonEntity?>

    @Query("SELECT * FROM persons ORDER BY lastName, firstName")
    fun getAllPersons(): Flow<List<PersonEntity>>

    @Query("SELECT COUNT(*) FROM persons")
    fun countPersons(): Flow<Int>

    /** Most recently added or updated people first (home screen). */
    @Query("SELECT * FROM persons ORDER BY updatedAt DESC LIMIT :limit")
    fun recentPersons(limit: Int): Flow<List<PersonEntity>>

    /** Most recently added people first ("Ostatnio dodane" on the home screen); edits do not move them. */
    @Query("SELECT * FROM persons ORDER BY createdAt DESC, id DESC LIMIT :limit")
    fun newestPersons(limit: Int): Flow<List<PersonEntity>>

    /** People with a card scanned at the event (WF-38). */
    @Query("SELECT * FROM persons WHERE id IN (SELECT personId FROM business_cards WHERE eventId = :eventId) ORDER BY lastName, firstName")
    fun personsAtEvent(eventId: Long): Flow<List<PersonEntity>>

    @Query("SELECT * FROM persons WHERE currentCompanyId = :companyId ORDER BY lastName, firstName")
    fun personsOfCompany(companyId: Long): Flow<List<PersonEntity>>

    @Query("SELECT * FROM persons WHERE firstName LIKE :query OR lastName LIKE :query")
    fun searchPersons(query: String): Flow<List<PersonEntity>>

    @Query("DELETE FROM persons WHERE id = :id")
    suspend fun delete(id: Long)
}
