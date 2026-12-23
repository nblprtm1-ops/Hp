package com.example.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

object Formatters {
    private val idLocale = Locale("id", "ID")
    private val rupiahFormat = NumberFormat.getNumberInstance(idLocale).apply {
        maximumFractionDigits = 0
    }
    private val dateFormat = SimpleDateFormat("dd MMM yyyy", idLocale)
    private val dateTimeFormat = SimpleDateFormat("dd MMM, HH:mm", idLocale)

    fun rupiah(amount: Long?): String {
        if (amount == null || amount <= 0L) return "Rp —"
        return "Rp${rupiahFormat.format(amount)}"
    }

    fun rupiahSigned(amount: Long): String {
        val prefix = if (amount >= 0) "+Rp" else "-Rp"
        return "$prefix${rupiahFormat.format(kotlin.math.abs(amount))}"
    }

    fun rupiahCompact(amount: Long?): String {
        if (amount == null || amount <= 0L) return "—"
        return when {
            amount >= 1_000_000L -> {
                val jt = amount / 1_000_000.0
                val formatted = if (amount % 1_000_000L == 0L) {
                    String.format(idLocale, "%.0f", jt)
                } else {
                    String.format(idLocale, "%.2f", jt).trimEnd('0').trimEnd(',')
                }
                "Rp$formatted jt"
            }
            amount >= 1_000L -> "Rp${amount / 1_000L} rb"
            else -> "Rp$amount"
        }
    }

    fun formatDate(timestamp: Long): String = dateFormat.format(Date(timestamp))

    fun formatDateTime(timestamp: Long): String = dateTimeFormat.format(Date(timestamp))

    /**
     * Mengubah input string bebas angka (misal "2.450.000", "2,45jt", "2450k") menjadi Long Rupiah.
     */
    fun parseRupiahInput(raw: String): Long? {
        val clean = raw.trim().lowercase(idLocale)
        if (clean.isEmpty()) return null
        return try {
            when {
                clean.endsWith("jt") || clean.endsWith("juta") -> {
                    val numStr = clean.removeSuffix("juta").removeSuffix("jt").trim()
                        .replace(".", "").replace(",", ".")
                    (numStr.toDouble() * 1_000_000.0).roundToLong()
                }
                clean.endsWith("rb") || clean.endsWith("k") -> {
                    val numStr = clean.removeSuffix("rb").removeSuffix("k").trim()
                        .replace(".", "").replace(",", ".")
                    (numStr.toDouble() * 1_000.0).roundToLong()
                }
                else -> {
                    val digitsOnly = clean.filter { it.isDigit() }
                    digitsOnly.toLongOrNull()
                }
            }
        } catch (_: Exception) {
            clean.filter { it.isDigit() }.toLongOrNull()
        }
    }

    fun roundDownTo50k(amount: Long): Long {
        if (amount <= 0L) return 0L
        return (amount / 50_000L) * 50_000L
    }
}

enum class DealVerdict {
    NO_DATA,
    STRONG_BUY,   // Di bawah atau sama dengan harga beli optimal -> Untung tinggi
    FAIR_NEGOTIATE, // Di antara harga beli optimal dan harga pasar -> Nego tipis
    OVERPRICED    // Di atas harga pasar -> Kemahalan / skip
}

data class PriceStats(
    val minPrice: Long? = null,
    val marketPrice: Long? = null,
    val maxPrice: Long? = null,
    val optimalBuyPrice: Long? = null,
    val computedMarketPrice: Long? = null,
    val computedOptimalBuyPrice: Long? = null,
    val estimatedProfitAtOptimal: Long? = null,
    val sellerCount: Int = 0,
    val commentOfferCount: Int = 0,
    val dealCount: Int = 0,
    val totalCount: Int = 0
)

object PriceCalculator {
    fun computeStats(
        sellerPrices: List<Long>,
        commentPrices: List<Long>,
        dealPrices: List<Long>,
        targetMarginAmount: Long,
        targetMarginPercent: Int,
        usePercentMargin: Boolean,
        extraCostAmount: Long,
        manualMarketOverride: Long?,
        manualOptimalOverride: Long?
    ): PriceStats {
        val all = (sellerPrices + commentPrices + dealPrices).filter { it > 0L }.sorted()
        if (all.isEmpty() && manualMarketOverride == null) {
            return PriceStats(
                optimalBuyPrice = manualOptimalOverride
            )
        }

        val minPrice = (if (commentPrices.isNotEmpty()) commentPrices.filter { it > 0L }.minOrNull() else null)
            ?: all.minOrNull()
        val maxPrice = all.maxOrNull()

        // Hitung harga pasar berbasis median berbobot agar tidak rusak oleh 1 harga ekstrem
        val marketBase = when {
            dealPrices.isNotEmpty() -> median(dealPrices.filter { it > 0L })
            sellerPrices.isNotEmpty() && commentPrices.isNotEmpty() -> {
                val sellerMed = median(sellerPrices.filter { it > 0L })
                val offerMed = median(commentPrices.filter { it > 0L })
                ((sellerMed * 0.55) + (offerMed * 0.45)).roundToLong()
            }
            all.isNotEmpty() -> median(all)
            else -> 0L
        }.takeIf { it > 0L }

        val effectiveMarket = manualMarketOverride?.takeIf { it > 0L } ?: marketBase

        val marginValue = if (effectiveMarket != null) {
            if (usePercentMargin) {
                (effectiveMarket * targetMarginPercent / 100.0).roundToLong()
            } else {
                targetMarginAmount
            }
        } else {
            targetMarginAmount
        }

        val rawOptimal = effectiveMarket?.let {
            val candidate = it - marginValue - extraCostAmount
            if (candidate > 0L) Formatters.roundDownTo50k(candidate).coerceAtLeast(50_000L) else null
        }

        val effectiveOptimal = manualOptimalOverride?.takeIf { it > 0L } ?: rawOptimal
        val profit = if (effectiveMarket != null && effectiveOptimal != null) {
            effectiveMarket - effectiveOptimal - extraCostAmount
        } else null

        return PriceStats(
            minPrice = minPrice,
            marketPrice = effectiveMarket,
            maxPrice = maxPrice,
            optimalBuyPrice = effectiveOptimal,
            computedMarketPrice = marketBase,
            computedOptimalBuyPrice = rawOptimal,
            estimatedProfitAtOptimal = profit,
            sellerCount = sellerPrices.size,
            commentOfferCount = commentPrices.size,
            dealCount = dealPrices.size,
            totalCount = all.size
        )
    }

    fun evaluateOffer(offerPrice: Long, stats: PriceStats, extraCost: Long = 0L): Pair<DealVerdict, Long?> {
        val market = stats.marketPrice ?: return DealVerdict.NO_DATA to null
        val optimal = stats.optimalBuyPrice ?: return DealVerdict.NO_DATA to null
        val estProfit = market - offerPrice - extraCost
        val verdict = when {
            offerPrice <= optimal -> DealVerdict.STRONG_BUY
            offerPrice < market -> DealVerdict.FAIR_NEGOTIATE
            else -> DealVerdict.OVERPRICED
        }
        return verdict to estProfit
    }

    private fun median(values: List<Long>): Long {
        if (values.isEmpty()) return 0L
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[mid - 1] + sorted[mid]) / 2L
        } else {
            sorted[mid]
        }
    }
}
