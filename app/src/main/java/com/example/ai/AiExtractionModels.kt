package com.example.ai

import org.json.JSONArray
import org.json.JSONObject

object IgnoreReason {
    const val NEBENG_JUALAN = "NEBENG_JUALAN"
    const val MODEL_LAIN = "MODEL_LAIN"
    const val TUKAR_TAMBAH = "TUKAR_TAMBAH"
    const val BUKAN_TAWARAN = "BUKAN_TAWARAN"

    fun label(code: String): String = when (code) {
        NEBENG_JUALAN -> "Nebeng Jualan"
        MODEL_LAIN -> "Model HP Lain"
        TUKAR_TAMBAH -> "Tukar Tambah / TT"
        else -> "Bukan Tawaran"
    }
}

data class PostUnitInfo(
    val isPostVisible: Boolean = false,
    val brand: String = "",
    val modelName: String = "",
    val storageVariant: String = "",
    val conditionLabel: String = "",
    val conditionNotes: String = ""
)

data class ExtractedPriceItem(
    val amount: Long,
    val note: String = "",
    val rawSnippet: String = "",
    val confidence: String = "TINGGI" // TINGGI | SEDANG | RENDAH
)

data class IgnoredCommentItem(
    val rawSnippet: String,
    val reason: String, // NEBENG_JUALAN | MODEL_LAIN | TUKAR_TAMBAH | BUKAN_TAWARAN
    val detectedOtherModel: String = "",
    val mentionedPrice: Long = 0L
)

data class ScreenshotAiAnalysis(
    val postUnit: PostUnitInfo,
    val sellerPrices: List<ExtractedPriceItem>,
    val relevantOffers: List<ExtractedPriceItem>,
    val ignoredComments: List<IgnoredCommentItem>,
    val summary: String = ""
) {
    fun toJsonString(): String {
        val root = JSONObject()
        val unit = JSONObject().apply {
            put("isPostVisible", postUnit.isPostVisible)
            put("brand", postUnit.brand)
            put("modelName", postUnit.modelName)
            put("storageVariant", postUnit.storageVariant)
            put("conditionLabel", postUnit.conditionLabel)
            put("conditionNotes", postUnit.conditionNotes)
        }
        root.put("postUnit", unit)

        val sellersArr = JSONArray()
        sellerPrices.forEach { item ->
            sellersArr.put(
                JSONObject().apply {
                    put("amount", item.amount)
                    put("note", item.note)
                    put("rawSnippet", item.rawSnippet)
                    put("confidence", item.confidence)
                }
            )
        }
        root.put("sellerPrices", sellersArr)

        val offersArr = JSONArray()
        relevantOffers.forEach { item ->
            offersArr.put(
                JSONObject().apply {
                    put("amount", item.amount)
                    put("note", item.note)
                    put("rawSnippet", item.rawSnippet)
                    put("confidence", item.confidence)
                }
            )
        }
        root.put("relevantOffers", offersArr)

        val ignoredArr = JSONArray()
        ignoredComments.forEach { item ->
            ignoredArr.put(
                JSONObject().apply {
                    put("rawSnippet", item.rawSnippet)
                    put("reason", item.reason)
                    put("detectedOtherModel", item.detectedOtherModel)
                    put("mentionedPrice", item.mentionedPrice)
                }
            )
        }
        root.put("ignoredComments", ignoredArr)
        root.put("summary", summary)
        return root.toString()
    }

    companion object {
        fun fromJsonString(jsonString: String): ScreenshotAiAnalysis {
            val root = JSONObject(jsonString)
            val unitObj = root.optJSONObject("postUnit") ?: JSONObject()
            val postUnit = PostUnitInfo(
                isPostVisible = unitObj.optBoolean("isPostVisible", false),
                brand = unitObj.optString("brand", "").trim(),
                modelName = unitObj.optString("modelName", "").trim(),
                storageVariant = unitObj.optString("storageVariant", "").trim(),
                conditionLabel = unitObj.optString("conditionLabel", "").trim(),
                conditionNotes = unitObj.optString("conditionNotes", "").trim()
            )

            fun parsePrices(array: JSONArray?): List<ExtractedPriceItem> {
                if (array == null) return emptyList()
                return (0 until array.length()).mapNotNull { idx ->
                    val o = array.optJSONObject(idx) ?: return@mapNotNull null
                    val amount = o.optLong("amount", 0L)
                    if (amount <= 0L) return@mapNotNull null
                    ExtractedPriceItem(
                        amount = amount,
                        note = o.optString("note", "").trim(),
                        rawSnippet = o.optString("rawSnippet", "").trim(),
                        confidence = o.optString("confidence", "SEDANG").trim()
                    )
                }
            }

            val ignoredArr = root.optJSONArray("ignoredComments")
            val ignored = if (ignoredArr != null) {
                (0 until ignoredArr.length()).mapNotNull { idx ->
                    val o = ignoredArr.optJSONObject(idx) ?: return@mapNotNull null
                    val snippet = o.optString("rawSnippet", "").trim()
                    if (snippet.isEmpty()) return@mapNotNull null
                    IgnoredCommentItem(
                        rawSnippet = snippet,
                        reason = o.optString("reason", IgnoreReason.BUKAN_TAWARAN).trim(),
                        detectedOtherModel = o.optString("detectedOtherModel", "").trim(),
                        mentionedPrice = o.optLong("mentionedPrice", 0L)
                    )
                }
            } else emptyList()

            return ScreenshotAiAnalysis(
                postUnit = postUnit,
                sellerPrices = parsePrices(root.optJSONArray("sellerPrices")),
                relevantOffers = parsePrices(root.optJSONArray("relevantOffers")),
                ignoredComments = ignored,
                summary = root.optString("summary", "").trim()
            )
        }
    }
}
