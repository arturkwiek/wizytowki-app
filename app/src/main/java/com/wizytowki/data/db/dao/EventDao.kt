package com.wizytowki.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.wizytowki.data.db.entities.EventEntity
import kotlinx.coroutines.flow.Flow

/** Events where cards were scanned (WF-36). */
@Dao
interface EventDao {
    @Insert
    suspend fun insert(event: EventEntity): Long

    @Update
    suspend fun update(event: EventEntity)

    @Query("SELECT * FROM events WHERE id = :id")
    fun getEventById(id: Long): Flow<EventEntity?>

    /** Newest first. */
    @Query("SELECT * FROM events ORDER BY dateFrom DESC, id DESC")
    fun getAllEvents(): Flow<List<EventEntity>>

    @Query("SELECT COUNT(*) FROM business_cards WHERE eventId = :eventId")
    suspend fun countCards(eventId: Long): Int

    @Query("DELETE FROM events WHERE id = :id")
    suspend fun delete(id: Long)
}
