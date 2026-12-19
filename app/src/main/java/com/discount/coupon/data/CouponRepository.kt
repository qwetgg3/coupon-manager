package com.discount.coupon.data

import android.content.Context
import android.util.Base64
import com.discount.coupon.util.DateUtils
import com.discount.coupon.util.ImageStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.roundToLong

data class ImportResult(
    val coupons: Int,
    val manualSavings: Int,
    val fundActuals: Int,
    val fundInvestments: Int = 0,
)

class CouponRepository(
    private val dao: CouponDao,
    private val manualDao: ManualSavingDao,
    private val fundDao: FundSettingsDao,
    private val actualDao: FundActualDao,
    private val investmentDao: FundInvestmentDao,
    private val context: Context,
) {
    val coupons: Flow<List<Coupon>> = dao.observeAll()

    /** Savings that came from coupons marked as used. */
    val couponUsedTotal: Flow<Double> = dao.observeUsedTotal()

    /** Savings the user added by hand, one record at a time. */
    val manualSavings: Flow<List<ManualSaving>> = manualDao.observeAll()
    val manualTotal: Flow<Double> = manualDao.observeTotal()

    /** 累计已省 = used coupons + hand-entered records. */
    val usedTotal: Flow<Double> = combine(couponUsedTotal, manualTotal) { coupon, manual ->
        coupon + manual
    }

    /** 每只基金由用户手动录入的实际投资金额（累计值）。 */
    val fundActuals: Flow<List<FundActual>> = actualDao.observeAll()

    /** 每只基金每次投入的金额明细，新记录在前。 */
    val fundInvestments: Flow<List<FundInvestment>> = investmentDao.observeAll()

    /**
     * The 累计已省 frozen when this feature first ran. Existing users keep their
     * current fund at 0; only savings made after that point count as reinvestment.
     */
    private val baseline: Flow<Double> = fundDao.observe().map { it?.baseline ?: 0.0 }

    /**
     * 优惠再投资金额 = the part of 累计已省 above the baseline, floored at 0.
     * It rises when coupons are used or savings are added, and never goes negative.
     */
    val reinvestTotal: Flow<Double> = combine(usedTotal, baseline) { total, base ->
        val extra = total - base
        if (extra <= 0.0) 0.0 else (extra * 100.0).roundToLong() / 100.0
    }

    suspend fun add(coupon: Coupon): Long = dao.insert(coupon)

    suspend fun update(coupon: Coupon) {
        dao.update(coupon.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun find(id: Long): Coupon? = dao.findById(id)

    suspend fun setStatus(coupon: Coupon, status: CouponStatus) {
        val now = System.currentTimeMillis()
        val usedAt = if (status == CouponStatus.USED) (coupon.usedAt ?: now) else null
        dao.updateStatus(coupon.id, status.name, usedAt, now)
    }

    suspend fun delete(coupon: Coupon) {
        dao.deleteById(coupon.id)
        ImageStore.delete(coupon.imagePath)
    }

    suspend fun addManualSaving(amount: Double, note: String) {
        manualDao.insert(ManualSaving(amount = amount, note = note.trim()))
    }

    suspend fun deleteManualSaving(item: ManualSaving) {
        manualDao.deleteById(item.id)
    }

    /** Saves the hand-entered actual investment for one built-in fund. */
    suspend fun setFundActual(code: String, amount: Double) {
        if (code.isBlank()) return
        if (amount < 0.0 || amount.isNaN() || amount.isInfinite()) return
        val rounded = roundCents(amount)
        val expected = expectedFundAmount(reinvestTotal.first())
        if (rounded > expected + 0.000001) {
            throw IllegalArgumentException("不能超投，当前应投资金额为 ¥${DateUtils.money(expected)}")
        }
        actualDao.upsert(FundActual(code = code, amount = rounded, updatedAt = System.currentTimeMillis()))
    }

    /** 实际投资额由每笔记录求和得出，保存明细与汇总保持一致。 */
    private suspend fun refreshFundActual(code: String, now: Long) {
        val total = roundCents(investmentDao.sumByCode(code))
        actualDao.upsert(FundActual(code = code, amount = total, updatedAt = now))
    }

    /** 校验本次金额加进去后不超过该基金的应投资金额（不允许超投）。 */
    private suspend fun checkFundLimit(code: String, amount: Double, excludingId: Long? = null) {
        val expected = expectedFundAmount(reinvestTotal.first())
        val otherTotal = roundCents(
            investmentDao.getAllForCode(code)
                .filter { it.id != excludingId }
                .sumOf { it.amount }
        )
        val newTotal = roundCents(otherTotal + amount)
        if (newTotal > expected + 0.000001) {
            val remaining = roundCents((expected - otherTotal).coerceAtLeast(0.0))
            val message = if (remaining <= 0.0) {
                "已达到应投资金额，不能超投"
            } else {
                "不能超投，当前最多还可投入 ¥${DateUtils.money(remaining)}"
            }
            throw IllegalArgumentException(message)
        }
    }

    private fun requirePositiveAmount(amount: Double) {
        if (amount <= 0.0 || amount.isNaN() || amount.isInfinite()) {
            throw IllegalArgumentException("请输入大于 0 的金额")
        }
    }

    /**
     * Adds one investment record for [code] and recalculates the cumulative
     * actual investment from all records. Amounts above expected are rejected.
     */
    suspend fun addFundInvestment(code: String, amount: Double) {
        if (code.isBlank()) return
        requirePositiveAmount(amount)
        val rounded = roundCents(amount)
        if (rounded <= 0.0) throw IllegalArgumentException("金额至少为 ¥0.01")
        checkFundLimit(code, rounded)
        val now = System.currentTimeMillis()
        investmentDao.insert(FundInvestment(code = code, amount = rounded, createdAt = now))
        refreshFundActual(code, now)
    }

    /** Edits one investment record; the new total must stay within the expected amount. */
    suspend fun updateFundInvestment(item: FundInvestment, amount: Double) {
        if (item.code.isBlank()) return
        requirePositiveAmount(amount)
        val rounded = roundCents(amount)
        if (rounded <= 0.0) throw IllegalArgumentException("金额至少为 ¥0.01")
        checkFundLimit(item.code, rounded, excludingId = item.id)
        val now = System.currentTimeMillis()
        investmentDao.update(item.copy(amount = rounded))
        refreshFundActual(item.code, now)
    }

    /** Deletes one record and recalculates the fund's actual investment. */
    suspend fun deleteFundInvestment(item: FundInvestment) {
        investmentDao.deleteById(item.id)
        refreshFundActual(item.code, System.currentTimeMillis())
    }

    /** Moves UNUSED coupons whose expiry date has passed into the EXPIRED library. */
    suspend fun sweepExpired(now: Long = System.currentTimeMillis()) {
        dao.findExpired(now).forEach {
            dao.updateStatus(it.id, CouponStatus.EXPIRED.name, null, now)
        }
    }

    suspend fun clearAll() {
        dao.deleteAll()
        manualDao.deleteAll()
        fundDao.deleteAll()
        actualDao.deleteAll()
        investmentDao.deleteAll()
        ImageStore.clearAll(context)
    }

    /**
     * Exports coupons, manual savings, fund baseline/actual investments and coupon
     * photos into one self-contained JSON document. The user can save it to a USB
     * drive through the system file picker.
     */
    suspend fun exportJson(): String {
        val root = JSONObject()
        root.put("app", "coupon-manager")
        root.put("formatVersion", 1)
        root.put("exportedAt", System.currentTimeMillis())

        val images = JSONObject()
        val couponArray = JSONArray()
        dao.getAll().forEach { coupon ->
            val obj = JSONObject()
            obj.put("id", coupon.id)
            obj.put("platform", coupon.platform)
            obj.put("title", coupon.title)
            obj.put("amount", coupon.amount)
            obj.put("threshold", coupon.threshold)
            obj.put("expireAt", coupon.expireAt ?: JSONObject.NULL)
            obj.put("status", coupon.status)
            obj.put("imagePath", coupon.imagePath ?: JSONObject.NULL)
            obj.put("note", coupon.note)
            obj.put("ocrText", coupon.ocrText)
            obj.put("createdAt", coupon.createdAt)
            obj.put("updatedAt", coupon.updatedAt)
            obj.put("usedAt", coupon.usedAt ?: JSONObject.NULL)
            couponArray.put(obj)

            val path = coupon.imagePath
            if (!path.isNullOrBlank()) {
                val file = File(path)
                if (file.exists()) {
                    runCatching {
                        images.put(path, Base64.encodeToString(file.readBytes(), Base64.NO_WRAP))
                    }
                }
            }
        }
        root.put("coupons", couponArray)
        root.put("images", images)

        val manualArray = JSONArray()
        manualDao.getAll().forEach { item ->
            manualArray.put(
                JSONObject()
                    .put("id", item.id)
                    .put("amount", item.amount)
                    .put("note", item.note)
                    .put("createdAt", item.createdAt)
            )
        }
        root.put("manualSavings", manualArray)

        root.put("fundSettings", JSONObject().put("baseline", fundDao.get()?.baseline ?: 0.0))

        val actualArray = JSONArray()
        actualDao.getAll().forEach { item ->
            actualArray.put(
                JSONObject()
                    .put("code", item.code)
                    .put("amount", item.amount)
                    .put("updatedAt", item.updatedAt)
            )
        }
        root.put("fundActuals", actualArray)

        val investmentArray = JSONArray()
        investmentDao.getAll().forEach { item ->
            investmentArray.put(
                JSONObject()
                    .put("id", item.id)
                    .put("code", item.code)
                    .put("amount", item.amount)
                    .put("createdAt", item.createdAt)
            )
        }
        root.put("fundInvestments", investmentArray)

        return root.toString(2)
    }

    /**
     * Replaces all local data with the backup. Everything is parsed and validated
     * before the existing data is touched, so a malformed file cannot wipe the app.
     */
    suspend fun importJson(json: String): ImportResult {
        val root = try {
            JSONObject(json)
        } catch (t: Throwable) {
            throw IllegalArgumentException("备份文件不是有效的 JSON")
        }
        if (root.optString("app") != "coupon-manager") {
            throw IllegalArgumentException("不是优惠券管家的备份文件")
        }
        val format = root.optInt("formatVersion", 1)
        if (format > 1) {
            throw IllegalArgumentException("备份文件版本过新，请升级 App 后再导入")
        }

        val coupons = mutableListOf<Coupon>()
        val couponArray = root.optJSONArray("coupons") ?: JSONArray()
        for (i in 0 until couponArray.length()) {
            val o = couponArray.optJSONObject(i) ?: continue
            coupons += Coupon(
                id = o.optLong("id", 0L),
                platform = o.optString("platform", ""),
                title = o.optString("title", ""),
                amount = o.optDouble("amount", 0.0),
                threshold = o.optDouble("threshold", 0.0),
                expireAt = if (o.isNull("expireAt")) null else o.optLong("expireAt"),
                status = CouponStatus.from(o.optString("status", CouponStatus.UNUSED.name)).name,
                imagePath = if (o.isNull("imagePath")) null else o.optString("imagePath").takeIf { it.isNotBlank() },
                note = o.optString("note", ""),
                ocrText = o.optString("ocrText", ""),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                usedAt = if (o.isNull("usedAt")) null else o.optLong("usedAt"),
            )
        }

        val manualSavings = mutableListOf<ManualSaving>()
        val manualArray = root.optJSONArray("manualSavings") ?: JSONArray()
        for (i in 0 until manualArray.length()) {
            val o = manualArray.optJSONObject(i) ?: continue
            manualSavings += ManualSaving(
                id = o.optLong("id", 0L),
                amount = o.optDouble("amount", 0.0),
                note = o.optString("note", ""),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
        }

        val actuals = mutableListOf<FundActual>()
        val actualArray = root.optJSONArray("fundActuals") ?: JSONArray()
        for (i in 0 until actualArray.length()) {
            val o = actualArray.optJSONObject(i) ?: continue
            val code = o.optString("code", "")
            if (code.isNotBlank()) {
                actuals += FundActual(
                    code = code,
                    amount = o.optDouble("amount", 0.0),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                )
            }
        }

        val investments = mutableListOf<FundInvestment>()
        val investmentArray = root.optJSONArray("fundInvestments") ?: JSONArray()
        for (i in 0 until investmentArray.length()) {
            val o = investmentArray.optJSONObject(i) ?: continue
            val code = o.optString("code", "")
            val amount = o.optDouble("amount", 0.0)
            if (code.isNotBlank() && amount > 0.0) {
                investments += FundInvestment(
                    id = o.optLong("id", 0L),
                    code = code,
                    amount = amount,
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                )
            }
        }
        if (investments.isEmpty() && actuals.any { it.amount > 0.0 }) {
            // Backups made by older versions only stored the cumulative amount;
            // turn it into a single record so the history list stays consistent.
            actuals.filter { it.amount > 0.0 }.forEach { item ->
                investments += FundInvestment(
                    code = item.code,
                    amount = item.amount,
                    createdAt = item.updatedAt,
                )
            }
        }

        val baseline = root.optJSONObject("fundSettings")?.optDouble("baseline", 0.0) ?: 0.0

        val imageBytes = mutableMapOf<String, ByteArray>()
        root.optJSONObject("images")?.let { images ->
            val keys = images.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val encoded = images.optString(key, "")
                if (encoded.isNotBlank()) {
                    runCatching {
                        imageBytes[key] = Base64.decode(encoded, Base64.DEFAULT)
                    }
                }
            }
        }

        dao.deleteAll()
        manualDao.deleteAll()
        fundDao.deleteAll()
        actualDao.deleteAll()
        investmentDao.deleteAll()
        ImageStore.clearAll(context)

        val restoredPaths = mutableMapOf<String, String>()
        imageBytes.forEach { (oldPath, bytes) ->
            runCatching {
                restoredPaths[oldPath] = ImageStore.restoreBackupBytes(context, bytes)
            }
        }
        dao.insertAll(
            coupons.map { coupon ->
                coupon.copy(imagePath = coupon.imagePath?.let { restoredPaths[it] })
            }
        )
        manualDao.insertAll(manualSavings)
        fundDao.upsert(FundSettings(id = 1, baseline = baseline))
        actualDao.insertAll(actuals)
        investmentDao.insertAll(investments)

        return ImportResult(
            coupons = coupons.size,
            manualSavings = manualSavings.size,
            fundActuals = actuals.size,
            fundInvestments = investments.size,
        )
    }
}
