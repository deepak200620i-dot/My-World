package com.myworld.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.myworld.core.database.entity.CachedCoupleEntity
import com.myworld.core.database.entity.CachedMoodEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HomeCacheDao {

    @Query("SELECT * FROM cached_couple_state LIMIT 1")
    fun observeCouple(): Flow<CachedCoupleEntity?>

    @Query("SELECT * FROM cached_couple_state LIMIT 1")
    suspend fun getCouple(): CachedCoupleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveCouple(entity: CachedCoupleEntity)

    @Query("DELETE FROM cached_couple_state")
    suspend fun clearCouple()

    @Query("SELECT * FROM cached_moods WHERE coupleId = :coupleId")
    fun observeMoods(coupleId: String): Flow<List<CachedMoodEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMoods(moods: List<CachedMoodEntity>)

    @Query("DELETE FROM cached_moods WHERE coupleId = :coupleId AND userId = :userId")
    suspend fun deleteMood(coupleId: String, userId: String)

    @Query("DELETE FROM cached_moods WHERE coupleId = :coupleId")
    suspend fun clearMoodsForCouple(coupleId: String)
}
