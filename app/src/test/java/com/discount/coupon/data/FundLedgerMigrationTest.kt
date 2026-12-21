package com.discount.coupon.data

import android.content.Context
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class FundLedgerMigrationTest {

    private fun openFixture(migration: Migration): Pair<SupportSQLiteOpenHelper, SupportSQLiteDatabase> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val callback = object : SupportSQLiteOpenHelper.Callback(migration.startVersion) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE fund_ledger_transactions (" +
                        "id INTEGER PRIMARY KEY NOT NULL, sourceKey TEXT NOT NULL, code TEXT NOT NULL, " +
                        "type TEXT NOT NULL, requestDate TEXT, effectiveDate TEXT, confirmationDate TEXT, " +
                        "unitNav REAL, sharesDelta REAL NOT NULL, fee REAL NOT NULL, status TEXT NOT NULL, " +
                        "isEstimated INTEGER NOT NULL, source TEXT NOT NULL, note TEXT NOT NULL, updatedAt INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE fund_investments (" +
                        "id INTEGER PRIMARY KEY NOT NULL, unitNav REAL, navDate TEXT, shares REAL, " +
                        "fee REAL NOT NULL, isEstimated INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE fund_dividends (" +
                        "id INTEGER PRIMARY KEY NOT NULL, code TEXT NOT NULL, recordDate TEXT NOT NULL, " +
                        "eligibleShares REAL, dividendAmount REAL, status TEXT NOT NULL)"
                )
                db.execSQL(
                    "INSERT INTO fund_ledger_transactions VALUES " +
                        "(1, 'investment:1', '020602', 'SUBSCRIPTION', '2026-12-01', '2026-12-01', " +
                        "'2026-12-02', 1.25, 80.0, 0.0, 'PRICED', 0, 'published-nav-pricing', 'old auto price', 1)"
                )
                db.execSQL(
                    "INSERT INTO fund_ledger_transactions VALUES " +
                        "(2, 'investment:2', '020602', 'SUBSCRIPTION', '2026-12-01', '2026-12-01', " +
                        "'2026-12-02', 1.25, 80.0, 0.0, 'CONFIRMED', 0, 'fund-company-confirmation', 'official', 2)"
                )
                db.execSQL("INSERT INTO fund_investments VALUES (1, 1.25, '2026-12-01', 80.0, 0.0, 0)")
                db.execSQL("INSERT INTO fund_investments VALUES (2, 1.25, '2026-12-01', 80.0, 0.0, 0)")
                db.execSQL("INSERT INTO fund_dividends VALUES (1, '020602', '2026-12-03', 80.0, 8.0, 'PENDING')")
                db.execSQL("INSERT INTO fund_dividends VALUES (2, '020602', '2026-12-03', 80.0, 8.0, 'CONFIRMED')")
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(null)
            .callback(callback)
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(configuration)
        return helper to helper.writableDatabase
    }

    private fun assertResetMigration(migration: Migration) {
        val (helper, db) = openFixture(migration)
        try {
            migration.migrate(db)

            db.query("SELECT status, isEstimated, effectiveDate, confirmationDate, unitNav, sharesDelta, fee, source FROM fund_ledger_transactions WHERE id = 1")
                .use { cursor ->
                    check(cursor.moveToFirst())
                    assertEquals("REVIEW_REQUIRED", cursor.getString(0))
                    assertEquals(1, cursor.getInt(1))
                    assertNull(cursor.getString(2))
                    assertNull(cursor.getString(3))
                    assertNull(cursor.getString(4))
                    assertEquals(0.0, cursor.getDouble(5), 0.0)
                    assertEquals(0.0, cursor.getDouble(6), 0.0)
                    assertEquals("historical-reset", cursor.getString(7))
                }

            // Officially confirmed subscription data must never be reset.
            db.query("SELECT status, source, sharesDelta FROM fund_ledger_transactions WHERE id = 2")
                .use { cursor ->
                    check(cursor.moveToFirst())
                    assertEquals("CONFIRMED", cursor.getString(0))
                    assertEquals("fund-company-confirmation", cursor.getString(1))
                    assertEquals(80.0, cursor.getDouble(2), 0.0)
                }

            db.query("SELECT unitNav, navDate, shares, isEstimated FROM fund_investments WHERE id = 1")
                .use { cursor ->
                    check(cursor.moveToFirst())
                    assertNull(cursor.getString(0))
                    assertNull(cursor.getString(1))
                    assertNull(cursor.getString(2))
                    assertEquals(1, cursor.getInt(3))
                }
            db.query("SELECT shares, isEstimated FROM fund_investments WHERE id = 2")
                .use { cursor ->
                    check(cursor.moveToFirst())
                    assertEquals(80.0, cursor.getDouble(0), 0.0)
                    assertEquals(0, cursor.getInt(1))
                }

            db.query("SELECT eligibleShares, dividendAmount, status FROM fund_dividends WHERE id = 1")
                .use { cursor ->
                    check(cursor.moveToFirst())
                    assertNull(cursor.getString(0))
                    assertNull(cursor.getString(1))
                    assertEquals("REVIEW_REQUIRED", cursor.getString(2))
                }
            db.query("SELECT eligibleShares, dividendAmount, status FROM fund_dividends WHERE id = 2")
                .use { cursor ->
                    check(cursor.moveToFirst())
                    assertEquals(80.0, cursor.getDouble(0), 0.0)
                    assertEquals(8.0, cursor.getDouble(1), 0.0)
                    assertEquals("CONFIRMED", cursor.getString(2))
                }
        } finally {
            helper.close()
        }
    }

    @Test
    fun migration13To14ResetsOnlyUntrustedAutomaticPricing() {
        assertResetMigration(AppDatabase.MIGRATION_13_14)
    }

    @Test
    fun migration14To15ResetsOnlyUntrustedAutomaticPricing() {
        assertResetMigration(AppDatabase.MIGRATION_14_15)
    }
}
