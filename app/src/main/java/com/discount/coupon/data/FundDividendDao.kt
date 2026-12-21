package com.discount.coupon.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FundDividendDao {
    @Query("SELECT * FROM fund_dividends ORDER BY exDate DESC, id DESC")
    fun observeAll(): Flow<List<FundDividend>>

    @Query("SELECT * FROM fund_dividends WHERE code = :code ORDER BY exDate DESC, id DESC")
    fun observeForCode(code: String): Flow<List<FundDividend>>

    @Query("SELECT * FROM fund_dividends WHERE code = :code ORDER BY exDate ASC, id ASC")
    suspend fun getAllForCode(code: String): List<FundDividend>

    @Query("SELECT * FROM fund_dividends WHERE code = :code AND recordDate = :recordDate ORDER BY id")
    suspend fun findByCodeAndRecordDate(code: String, recordDate: String): List<FundDividend>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: FundDividend): Long

    @Query("UPDATE fund_dividends SET exDate = :exDate, amountPerShare = :amountPerShare, source = :source, eligibleShares = NULL, dividendAmount = NULL, status = 'PENDING' WHERE id = :id AND status IN ('PENDING', 'REVIEW_REQUIRED')")
    suspend fun updateAnnouncement(id: Long, exDate: String, amountPerShare: Double, source: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<FundDividend>)

    @Query("UPDATE fund_dividends SET eligibleShares = :shares, dividendAmount = :amount, status = 'PENDING' WHERE id = :id AND status IN ('PENDING', 'REVIEW_REQUIRED')")
    suspend fun updateEntitlement(id: Long, shares: Double, amount: Double): Int

    @Query("UPDATE fund_dividends SET eligibleShares = NULL, dividendAmount = NULL, status = 'REVIEW_REQUIRED' WHERE id = :id AND status IN ('PENDING', 'REVIEW_REQUIRED')")
    suspend fun markReviewRequired(id: Long): Int

    @Query("UPDATE fund_dividends SET reinvestNav = :nav, reinvestShares = :shares, status = 'CONFIRMED', confirmedAt = :confirmedAt, reinvestDate = :reinvestDate WHERE id = :id AND status = 'PENDING'")
    suspend fun confirmReinvestment(id: Long, nav: Double, shares: Double, confirmedAt: Long, reinvestDate: String): Int

    @Query("SELECT COALESCE(SUM(dividendAmount), 0) FROM fund_dividends WHERE code = :code AND status = 'CONFIRMED'")
    suspend fun confirmedDividendTotal(code: String): Double

    @Query("SELECT COALESCE(SUM(reinvestShares), 0) FROM fund_dividends WHERE code = :code AND status = 'CONFIRMED'")
    suspend fun confirmedReinvestShares(code: String): Double

    @Query("DELETE FROM fund_dividends")
    suspend fun deleteAll()
}
