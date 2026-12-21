package com.discount.coupon.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FundLedgerTransactionDao {
    @Query("SELECT * FROM fund_ledger_transactions ORDER BY COALESCE(effectiveDate, requestDate) DESC, id DESC")
    fun observeAll(): Flow<List<FundLedgerTransaction>>

    @Query("SELECT * FROM fund_ledger_transactions WHERE code = :code ORDER BY COALESCE(effectiveDate, requestDate), id")
    fun observeForCode(code: String): Flow<List<FundLedgerTransaction>>

    @Query("SELECT * FROM fund_ledger_transactions WHERE code = :code ORDER BY COALESCE(effectiveDate, requestDate), id")
    suspend fun getAllForCode(code: String): List<FundLedgerTransaction>

    @Query("SELECT * FROM fund_ledger_transactions WHERE sourceKey = :sourceKey LIMIT 1")
    suspend fun findBySourceKey(sourceKey: String): FundLedgerTransaction?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(item: FundLedgerTransaction): Long

    @Update
    suspend fun update(item: FundLedgerTransaction)

    @Query("UPDATE fund_ledger_transactions SET status = 'CANCELLED', updatedAt = :updatedAt WHERE id = :id AND status NOT IN ('CONFIRMED', 'PRICED')")
    suspend fun cancelPending(id: Long, updatedAt: Long = System.currentTimeMillis()): Int

    @Query("DELETE FROM fund_ledger_transactions WHERE sourceKey IN (:sourceKeys) AND status != 'CONFIRMED'")
    suspend fun deleteUnconfirmedBySourceKeys(sourceKeys: List<String>)

    @Query("DELETE FROM fund_ledger_transactions")
    suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<FundLedgerTransaction>)
}
