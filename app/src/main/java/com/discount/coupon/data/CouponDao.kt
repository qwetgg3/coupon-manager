package com.discount.coupon.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CouponDao {

    @Query("SELECT * FROM coupons ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<Coupon>>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM coupons WHERE status = 'USED'")
    fun observeUsedTotal(): Flow<Double>

    @Query("SELECT * FROM coupons WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): Coupon?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(coupon: Coupon): Long

    @Query("SELECT * FROM coupons ORDER BY id")
    suspend fun getAll(): List<Coupon>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<Coupon>)

    @Update
    suspend fun update(coupon: Coupon)

    @Query("DELETE FROM coupons WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE coupons SET status = :status, usedAt = :usedAt, updatedAt = :now WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, usedAt: Long?, now: Long)

    @Query("SELECT * FROM coupons WHERE status = 'UNUSED' AND expireAt IS NOT NULL AND expireAt < :now")
    suspend fun findExpired(now: Long): List<Coupon>

    @Query("DELETE FROM coupons")
    suspend fun deleteAll()
}
