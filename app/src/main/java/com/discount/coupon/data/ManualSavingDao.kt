package com.discount.coupon.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ManualSavingDao {

    @Query("SELECT * FROM manual_savings ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<ManualSaving>>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM manual_savings")
    fun observeTotal(): Flow<Double>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ManualSaving): Long

    @Query("SELECT * FROM manual_savings ORDER BY id")
    suspend fun getAll(): List<ManualSaving>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ManualSaving>)

    @Query("DELETE FROM manual_savings WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM manual_savings")
    suspend fun deleteAll()
}
