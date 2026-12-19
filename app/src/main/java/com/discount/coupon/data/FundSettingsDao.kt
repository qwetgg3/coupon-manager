package com.discount.coupon.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface FundSettingsDao {

    @Query("SELECT * FROM fund_settings WHERE id = 1")
    fun observe(): Flow<FundSettings?>

    @Query("SELECT * FROM fund_settings WHERE id = 1")
    suspend fun get(): FundSettings?

    @Upsert
    suspend fun upsert(settings: FundSettings)

    @Query("DELETE FROM fund_settings")
    suspend fun deleteAll()
}
