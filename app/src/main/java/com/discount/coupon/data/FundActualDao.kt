package com.discount.coupon.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface FundActualDao {

    @Query("SELECT * FROM fund_actuals")
    fun observeAll(): Flow<List<FundActual>>

    @Query("SELECT * FROM fund_actuals ORDER BY code")
    suspend fun getAll(): List<FundActual>

    @Query("SELECT * FROM fund_actuals WHERE code = :code LIMIT 1")
    suspend fun get(code: String): FundActual?

    @Upsert
    suspend fun upsert(item: FundActual)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<FundActual>)

    @Query("DELETE FROM fund_actuals")
    suspend fun deleteAll()
}
