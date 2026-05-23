package com.mediaflow.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mediaflow.data.local.entity.RadioStationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RadioStationDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(station: RadioStationEntity)

    @Query("DELETE FROM radio_stations WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM radio_stations ORDER BY addedAt DESC")
    fun getAllFavorites(): Flow<List<RadioStationEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM radio_stations WHERE id = :id)")
    suspend fun isFavorite(id: String): Boolean
}
