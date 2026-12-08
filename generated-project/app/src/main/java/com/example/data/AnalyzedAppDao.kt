package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AnalyzedAppDao {

    @Query("SELECT * FROM analyzed_apps ORDER BY analyzedAtEpochMs DESC")
    fun observeAll(): Flow<List<AnalyzedAppEntity>>

    @Query("SELECT * FROM analyzed_apps ORDER BY analyzedAtEpochMs DESC LIMIT 1")
    fun observeLatest(): Flow<AnalyzedAppEntity?>

    @Query("SELECT * FROM analyzed_apps WHERE id = :id")
    fun observeById(id: Long): Flow<AnalyzedAppEntity?>

    @Query("SELECT * FROM analyzed_apps WHERE id = :id")
    suspend fun getById(id: Long): AnalyzedAppEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AnalyzedAppEntity): Long

    @Query("DELETE FROM analyzed_apps WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM analyzed_apps")
    suspend fun deleteAll()
}
