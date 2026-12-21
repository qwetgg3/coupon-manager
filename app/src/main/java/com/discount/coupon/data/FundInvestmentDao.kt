package com.discount.coupon.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FundInvestmentDao {

    @Query("SELECT * FROM fund_investments ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<FundInvestment>>

    @Query("SELECT * FROM fund_investments ORDER BY createdAt ASC, id ASC")
    suspend fun getAll(): List<FundInvestment>

    @Query("SELECT * FROM fund_investments WHERE code = :code ORDER BY createdAt ASC, id ASC")
    suspend fun getAllForCode(code: String): List<FundInvestment>

    @Insert
    suspend fun insert(item: FundInvestment): Long

    @Update
    suspend fun update(item: FundInvestment)

    @Query("SELECT * FROM fund_investments WHERE shares IS NULL AND tradeDate IS NOT NULL ORDER BY createdAt ASC, id ASC")
    suspend fun getPendingPricing(): List<FundInvestment>

    @Query("UPDATE fund_investments SET unitNav = :unitNav, navDate = :navDate, shares = :shares WHERE id = :id AND navDate IS NULL AND shares IS NULL")
    suspend fun updatePricing(id: Long, unitNav: Double, navDate: String, shares: Double): Int

    @Query("UPDATE fund_investments SET unitNav = :unitNav, navDate = :navDate WHERE id = :id AND shares IS NULL")
    suspend fun updateNavCandidate(id: Long, unitNav: Double, navDate: String): Int

    @Query("DELETE FROM fund_investments WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COALESCE(SUM(amount), 0) FROM fund_investments WHERE code = :code")
    suspend fun sumByCode(code: String): Double

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<FundInvestment>)

    @Query("DELETE FROM fund_investments")
    suspend fun deleteAll()
}
