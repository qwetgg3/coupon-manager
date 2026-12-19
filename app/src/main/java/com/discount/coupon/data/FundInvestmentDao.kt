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

    @Query("DELETE FROM fund_investments WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COALESCE(SUM(amount), 0) FROM fund_investments WHERE code = :code")
    suspend fun sumByCode(code: String): Double

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<FundInvestment>)

    @Query("DELETE FROM fund_investments")
    suspend fun deleteAll()
}
