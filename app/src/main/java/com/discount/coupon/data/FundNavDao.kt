
package com.discount.coupon.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FundNavDao {

    @Query("SELECT * FROM fund_nav_history ORDER BY navDate DESC")
    fun observeAll(): Flow<List<FundNav>>

    @Query(
        "SELECT * FROM fund_nav_history " +
            "WHERE code = :code " +
            "ORDER BY navDate DESC LIMIT :limit"
    )
    fun observeLatest(
        code: String,
        limit: Int = 90
    ): Flow<List<FundNav>>

    @Query(
        "SELECT * FROM fund_nav_history " +
            "WHERE code = :code " +
            "ORDER BY navDate DESC LIMIT 1"
    )
    suspend fun latest(code: String): FundNav?

    @Query(
        "SELECT * FROM fund_nav_history " +
            "WHERE code = :code " +
            "ORDER BY navDate ASC"
    )
    suspend fun history(code: String): List<FundNav>

    /** 查询指定日期当天或之后第一个有效净值。 */
    @Query(
        "SELECT * FROM fund_nav_history " +
            "WHERE code = :code AND navDate >= :date " +
            "ORDER BY navDate ASC LIMIT 1"
    )
    suspend fun firstOnOrAfter(
        code: String,
        date: String
    ): FundNav?

    /** 查询指定日期当天或之前最近的有效净值。 */
    @Query(
        "SELECT * FROM fund_nav_history " +
            "WHERE code = :code AND navDate <= :date " +
            "ORDER BY navDate DESC LIMIT 1"
    )
    suspend fun latestOnOrBefore(
        code: String,
        date: String
    ): FundNav?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rows: List<FundNav>)

    @Query(
        "SELECT DISTINCT code FROM fund_investments " +
            "UNION SELECT code FROM fund_actuals"
    )
    suspend fun investedCodes(): List<String>

    @Query(
        "SELECT COUNT(*) FROM fund_nav_history WHERE code = :code"
    )
    suspend fun count(code: String): Int
}
