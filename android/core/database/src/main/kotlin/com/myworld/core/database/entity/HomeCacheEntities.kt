package com.myworld.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_couple_state")
data class CachedCoupleEntity(
    @PrimaryKey
    val coupleId: String,
    val payloadJson: String,
    val updatedAtEpochMs: Long,
)

@Entity(
    tableName = "cached_moods",
    primaryKeys = ["coupleId", "userId"],
)
data class CachedMoodEntity(
    val coupleId: String,
    val userId: String,
    val moodCode: String,
    val optionalText: String?,
    val expiresAtIso: String?,
    val updatedAtIso: String,
)
