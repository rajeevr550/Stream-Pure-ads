package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface StreamDao {
    @Query("SELECT * FROM streams ORDER BY isCustom DESC, createdAt ASC")
    fun getAllStreams(): Flow<List<StreamEntity>>

    @Query("SELECT * FROM streams WHERE isSavedToPlaylist = 1 ORDER BY createdAt DESC")
    fun getSavedStreams(): Flow<List<StreamEntity>>

    @Query("SELECT * FROM streams WHERE isLiked = 1 ORDER BY createdAt DESC")
    fun getLikedStreams(): Flow<List<StreamEntity>>

    @Query("SELECT * FROM streams WHERE lastPlayedAt > 0 ORDER BY lastPlayedAt DESC")
    fun getWatchHistory(): Flow<List<StreamEntity>>

    @Query("SELECT COUNT(*) FROM streams")
    suspend fun getStreamCount(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(streams: List<StreamEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStream(stream: StreamEntity)

    @Query("UPDATE streams SET isLiked = NOT isLiked WHERE id = :id")
    suspend fun toggleLiked(id: String)

    @Query("UPDATE streams SET isSavedToPlaylist = NOT isSavedToPlaylist WHERE id = :id")
    suspend fun toggleSaved(id: String)

    @Query("UPDATE streams SET lastPlayedAt = :timestamp WHERE id = :id")
    suspend fun updateLastPlayedAt(id: String, timestamp: Long)

    @Query("UPDATE streams SET lastPlayedAt = 0")
    suspend fun clearWatchHistory()

    @Query("DELETE FROM streams WHERE id = :id AND isCustom = 1")
    suspend fun deleteCustomStream(id: String)
}
