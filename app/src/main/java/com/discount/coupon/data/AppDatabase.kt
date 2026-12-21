
package com.discount.coupon.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Coupon::class,
        ManualSaving::class,
        FundSettings::class,
        FundActual::class,
        FundInvestment::class,
        FundNav::class,
        FundDividend::class,
        FundLedgerTransaction::class,
        FundCatalog::class,
    ],
    version = 16,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun couponDao(): CouponDao

    abstract fun manualSavingDao(): ManualSavingDao

    abstract fun fundSettingsDao(): FundSettingsDao

    abstract fun fundActualDao(): FundActualDao

    abstract fun fundInvestmentDao(): FundInvestmentDao

    abstract fun fundNavDao(): FundNavDao

    abstract fun fundDividendDao(): FundDividendDao

    abstract fun fundLedgerTransactionDao(): FundLedgerTransactionDao

    abstract fun fundCatalogDao(): FundCatalogDao

    companion object {

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `manual_savings` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`amount` REAL NOT NULL, " +
                        "`note` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) = Unit
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `fund_settings` (" +
                        "`id` INTEGER NOT NULL, " +
                        "`baseline` REAL NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "INSERT OR REPLACE INTO `fund_settings` (`id`, `baseline`) " +
                        "SELECT 1, " +
                        "COALESCE((SELECT SUM(`amount`) FROM `coupons` WHERE `status` = 'USED'), 0) + " +
                        "COALESCE((SELECT SUM(`amount`) FROM `manual_savings`), 0)"
                )
                db.execSQL("DROP TABLE IF EXISTS `fund_positions`")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `fund_actuals` (" +
                        "`code` TEXT NOT NULL, " +
                        "`amount` REAL NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`code`))"
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `fund_investments` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`code` TEXT NOT NULL, " +
                        "`amount` REAL NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "INSERT INTO `fund_investments` (`code`, `amount`, `createdAt`) " +
                        "SELECT `code`, `amount`, `updatedAt` " +
                        "FROM `fund_actuals` WHERE `amount` > 0"
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `fund_nav_history` (" +
                        "`code` TEXT NOT NULL, " +
                        "`navDate` TEXT NOT NULL, " +
                        "`unitNav` REAL NOT NULL, " +
                        "`accumulatedNav` REAL, " +
                        "`dailyGrowthRate` REAL, " +
                        "`source` TEXT NOT NULL, " +
                        "`fetchedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`code`, `navDate`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_fund_nav_history_code_navDate` " +
                        "ON `fund_nav_history` (`code`, `navDate`)"
                )
            }
        }

        /**
         * v8 增加历史投入日期、净值、份额、费用和估算状态。
         * 旧投资记录全部保留，新增字段使用安全初始值。
         */
        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `fund_investments_new` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`code` TEXT NOT NULL, " +
                        "`amount` REAL NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`tradeDate` TEXT, " +
                        "`unitNav` REAL, " +
                        "`shares` REAL, " +
                        "`fee` REAL NOT NULL, " +
                        "`isEstimated` INTEGER NOT NULL)"
                )

                db.execSQL(
                    "INSERT INTO `fund_investments_new` " +
                        "(`id`, `code`, `amount`, `createdAt`, " +
                        "`tradeDate`, `unitNav`, `shares`, `fee`, `isEstimated`) " +
                        "SELECT `id`, `code`, `amount`, `createdAt`, " +
                        "NULL, NULL, NULL, 0.0, 0 " +
                        "FROM `fund_investments`"
                )

                db.execSQL("DROP TABLE `fund_investments`")

                db.execSQL(
                    "ALTER TABLE `fund_investments_new` " +
                        "RENAME TO `fund_investments`"
                )
            }
        }


        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `fund_dividends` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `code` TEXT NOT NULL, `eventKey` TEXT NOT NULL, `recordDate` TEXT NOT NULL, `exDate` TEXT NOT NULL, `amountPerShare` REAL NOT NULL, `eligibleShares` REAL, `dividendAmount` REAL, `reinvestNav` REAL, `reinvestShares` REAL, `status` TEXT NOT NULL, `source` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `confirmedAt` INTEGER)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fund_dividends_code_exDate` ON `fund_dividends` (`code`, `exDate`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_fund_dividends_eventKey` ON `fund_dividends` (`eventKey`)")
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `fund_investments` ADD COLUMN `navDate` TEXT")
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `fund_dividends` ADD COLUMN `reinvestDate` TEXT")
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `fund_ledger_transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `code` TEXT NOT NULL, `sourceKey` TEXT NOT NULL, `type` TEXT NOT NULL, `requestDate` TEXT, `effectiveDate` TEXT, `confirmationDate` TEXT, `amount` REAL NOT NULL, `fee` REAL NOT NULL, `unitNav` REAL, `sharesDelta` REAL NOT NULL, `cashFlow` REAL NOT NULL, `dividendAmount` REAL NOT NULL, `status` TEXT NOT NULL, `isEstimated` INTEGER NOT NULL, `source` TEXT NOT NULL, `note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fund_ledger_transactions_code_effectiveDate` ON `fund_ledger_transactions` (`code`, `effectiveDate`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_fund_ledger_transactions_sourceKey` ON `fund_ledger_transactions` (`sourceKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fund_ledger_transactions_status` ON `fund_ledger_transactions` (`status`)")
                // Legacy investments are imported as estimates/review-required, never as real confirmed shares.
                db.execSQL("INSERT OR IGNORE INTO `fund_ledger_transactions` (`code`, `sourceKey`, `type`, `requestDate`, `effectiveDate`, `confirmationDate`, `amount`, `fee`, `unitNav`, `sharesDelta`, `cashFlow`, `dividendAmount`, `status`, `isEstimated`, `source`, `note`, `createdAt`, `updatedAt`) SELECT `code`, 'legacy-investment:' || `id`, 'SUBSCRIPTION', CASE WHEN `tradeDate` IS NOT NULL THEN substr(`tradeDate`, 1, 10) ELSE NULL END, NULL, NULL, `amount`, `fee`, `unitNav`, COALESCE(`shares`, 0.0), -`amount`, 0.0, 'REVIEW_REQUIRED', 1, 'legacy-migration', '旧投资记录迁移；缺少官方份额确认信息，暂作为历史估算', `createdAt`, `createdAt` FROM `fund_investments`")
                // A previously confirmed reinvestment with its actual confirmation date remains confirmed.
                db.execSQL("INSERT OR IGNORE INTO `fund_ledger_transactions` (`code`, `sourceKey`, `type`, `requestDate`, `effectiveDate`, `confirmationDate`, `amount`, `fee`, `unitNav`, `sharesDelta`, `cashFlow`, `dividendAmount`, `status`, `isEstimated`, `source`, `note`, `createdAt`, `updatedAt`) SELECT `code`, 'legacy-dividend:' || `id`, 'DIVIDEND_REINVESTMENT', `exDate`, `reinvestDate`, `reinvestDate`, COALESCE(`dividendAmount`, 0.0), 0.0, `reinvestNav`, COALESCE(`reinvestShares`, 0.0), 0.0, COALESCE(`dividendAmount`, 0.0), CASE WHEN `reinvestDate` IS NOT NULL AND `reinvestNav` > 0 AND `reinvestShares` > 0 THEN 'CONFIRMED' ELSE 'REVIEW_REQUIRED' END, 0, 'legacy-migration', '旧分红记录迁移', `createdAt`, COALESCE(`confirmedAt`, `createdAt`) FROM `fund_dividends` WHERE `status` = 'CONFIRMED'")
            }
        }

        /**
         * v13: 历史申购只保留金额和原始时间。
         * 旧版本推算出的净值、份额和确认基数全部失效，必须按新账本规则重新核验。
         */
        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE `fund_investments` SET `unitNav` = NULL, `navDate` = NULL, " +
                        "`shares` = NULL, `fee` = 0.0, `isEstimated` = 1"
                )
                db.execSQL(
                    "UPDATE `fund_ledger_transactions` SET `effectiveDate` = NULL, " +
                        "`confirmationDate` = NULL, `unitNav` = NULL, `sharesDelta` = 0.0, " +
                        "`fee` = 0.0, `status` = 'REVIEW_REQUIRED', `isEstimated` = 1, " +
                        "`source` = 'historical-reset', " +
                        "`note` = '旧版本历史份额基数已作废；仅保留金额和原始时间，需按新规则重新核验', " +
                        "`updatedAt` = strftime('%s','now') * 1000 " +
                        "WHERE `type` = 'SUBSCRIPTION' AND (`source` IN " +
                        "('legacy-migration', 'historical-backtrace', 'legacy-projection', 'legacy-backup', 'historical-reset') OR `isEstimated` = 1)"
                )
            }
        }

        /**
         * v14: 旧版本自动净值计价记录使用过不可靠的日期顺延规则。
         * 只重置应用自动计价的 PRICED 申购；基金公司 CONFIRMED 数据保持不变。
         * 金额和申请日期保留，份额/净值清空后按严格日期规则重新核验。
         */
        internal val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE `fund_ledger_transactions` SET `effectiveDate` = NULL, " +
                        "`confirmationDate` = NULL, `unitNav` = NULL, `sharesDelta` = 0.0, " +
                        "`fee` = 0.0, `status` = 'REVIEW_REQUIRED', `isEstimated` = 1, " +
                        "`source` = 'historical-reset', " +
                        "`note` = '旧版本自动计价日期需复核；仅保留金额和原始申请日期，按净值序列重新计价', " +
                        "`updatedAt` = strftime('%s','now') * 1000 " +
                        "WHERE `type` = 'SUBSCRIPTION' AND `status` = 'PRICED' " +
                        "AND `source` = 'published-nav-pricing'"
                )
                // Keep the legacy display table in sync with the ledger reset.
                // Otherwise getPendingPricing() would skip rows whose old shares remain non-null.
                db.execSQL(
                    "UPDATE `fund_investments` SET `unitNav` = NULL, `navDate` = NULL, " +
                        "`shares` = NULL, `fee` = 0.0, `isEstimated` = 1 " +
                        "WHERE EXISTS (" +
                        "SELECT 1 FROM `fund_ledger_transactions` l " +
                        "WHERE l.`sourceKey` = 'investment:' || `fund_investments`.`id` " +
                        "AND l.`type` = 'SUBSCRIPTION' " +
                        "AND l.`source` = 'historical-reset' " +
                        "AND l.`status` = 'REVIEW_REQUIRED')"
                )
                // Previously calculated pending dividend entitlements may have used the
                // invalidated subscription shares. Clear them until the ledger is repriced.
                db.execSQL(
                    "UPDATE `fund_dividends` SET `eligibleShares` = NULL, " +
                        "`dividendAmount` = NULL, `status` = 'REVIEW_REQUIRED' " +
                        "WHERE `status` IN ('PENDING', 'REVIEW_REQUIRED') " +
                        "AND EXISTS (" +
                        "SELECT 1 FROM `fund_ledger_transactions` l " +
                        "WHERE l.`code` = `fund_dividends`.`code` " +
                        "AND l.`type` = 'SUBSCRIPTION' " +
                        "AND l.`source` = 'historical-reset' " +
                        "AND l.`status` = 'REVIEW_REQUIRED' " +
                        "AND (l.`requestDate` IS NULL OR l.`requestDate` <= `fund_dividends`.`recordDate`))"
                )
            }
        }

        /**
         * v15: applies the pricing reset to installs that already migrated to v14.
         * Never rely on editing an already-applied Room migration in place.
         */
        internal val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE `fund_ledger_transactions` SET `effectiveDate` = NULL, " +
                        "`confirmationDate` = NULL, `unitNav` = NULL, `sharesDelta` = 0.0, " +
                        "`fee` = 0.0, `status` = 'REVIEW_REQUIRED', `isEstimated` = 1, " +
                        "`source` = 'historical-reset', " +
                        "`note` = '旧版本自动计价数据已重置；保留金额和申请日期，按净值序列重新计价', " +
                        "`updatedAt` = strftime('%s','now') * 1000 " +
                        "WHERE `type` = 'SUBSCRIPTION' AND `status` = 'PRICED' " +
                        "AND `source` = 'published-nav-pricing'"
                )
                db.execSQL(
                    "UPDATE `fund_investments` SET `unitNav` = NULL, `navDate` = NULL, " +
                        "`shares` = NULL, `fee` = 0.0, `isEstimated` = 1 " +
                        "WHERE EXISTS (" +
                        "SELECT 1 FROM `fund_ledger_transactions` l " +
                        "WHERE l.`sourceKey` = 'investment:' || `fund_investments`.`id` " +
                        "AND l.`type` = 'SUBSCRIPTION' " +
                        "AND l.`source` = 'historical-reset' " +
                        "AND l.`status` = 'REVIEW_REQUIRED')"
                )
                db.execSQL(
                    "UPDATE `fund_dividends` SET `eligibleShares` = NULL, " +
                        "`dividendAmount` = NULL, `status` = 'REVIEW_REQUIRED' " +
                        "WHERE `status` IN ('PENDING', 'REVIEW_REQUIRED') " +
                        "AND EXISTS (" +
                        "SELECT 1 FROM `fund_ledger_transactions` l " +
                        "WHERE l.`code` = `fund_dividends`.`code` " +
                        "AND l.`type` = 'SUBSCRIPTION' " +
                        "AND l.`source` = 'historical-reset' " +
                        "AND l.`status` = 'REVIEW_REQUIRED' " +
                        "AND (l.`requestDate` IS NULL OR l.`requestDate` <= `fund_dividends`.`recordDate`))"
                )
            }
        }
        internal val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `fund_catalog` (" +
                        "`code` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`tag` TEXT NOT NULL, " +
                        "`isBuiltIn` INTEGER NOT NULL, " +
                        "`addedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`code`))"
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO `fund_catalog` (`code`, `name`, `tag`, `isBuiltIn`, `addedAt`) VALUES " +
                        "('020602', '易方达中证红利低波动ETF联接发起式A', '红利低波', 1, 0), " +
                        "('008163', '南方标普中国A股大盘红利低波50ETF联接A', 'ETF联接', 1, 0)"
                )
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "discount.db"
            )
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                    MIGRATION_10_11,
                    MIGRATION_11_12,
                    MIGRATION_12_13,
                    MIGRATION_13_14,
                    MIGRATION_14_15,
                    MIGRATION_15_16,
                )
                .build()
    }
}
