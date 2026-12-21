package com.discount.coupon.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FundCatalogDao {
    @Query("SELECT * FROM fund_catalog ORDER BY isBuiltIn DESC, addedAt ASC, code ASC")
    fun observeAll(): Flow<List<FundCatalog>>

    @Query("SELECT * FROM fund_catalog ORDER BY isBuiltIn DESC, addedAt ASC, code ASC")
    suspend fun getAll(): List<FundCatalog>

    @Query("SELECT * FROM fund_catalog WHERE code = :code LIMIT 1")
    suspend fun find(code: String): FundCatalog?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: FundCatalog): Long

    @Query("DELETE FROM fund_catalog WHERE code = :code AND isBuiltIn = 0")
    suspend fun deleteCustom(code: String): Int
}
