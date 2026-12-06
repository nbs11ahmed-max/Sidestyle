package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "recorded_clips")
data class RecordedClipEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val styleTag: String,
    val score: Int,
    val resetsCount: Int,
    val stallsCount: Int,
    val durationSec: Float,
    val tricksSummary: String,
    val framesFilePath: String,
    val mp4FilePath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
