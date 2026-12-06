package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ClipDao {
    @Query("SELECT * FROM recorded_clips ORDER BY createdAt DESC")
    fun getAllClips(): Flow<List<RecordedClipEntity>>

    @Query("SELECT * FROM recorded_clips WHERE id = :id")
    suspend fun getClipById(id: Long): RecordedClipEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClip(clip: RecordedClipEntity): Long

    @Query("UPDATE recorded_clips SET mp4FilePath = :mp4Path WHERE id = :id")
    suspend fun updateMp4Path(id: Long, mp4Path: String)

    @Query("DELETE FROM recorded_clips WHERE id = :id")
    suspend fun deleteClipById(id: Long)
}
