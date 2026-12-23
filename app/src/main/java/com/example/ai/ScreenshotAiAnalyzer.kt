package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "ScreenshotAiAnalyzer"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

/**
 * Menganalisis screenshot postingan/komentar Facebook jual-beli HP menggunakan Firebase AI Logic.
 * Menerapkan isolasi ketat antara SESI POSTINGAN UTAMA dan SESI KOMENTAR untuk mencegah
 * kontaminasi model HP lain, nebeng jualan, atau komentar tukar tambah (TT).
 */
class ScreenshotAiAnalyzer {

    private val systemInstructionText = """
        Kamu adalah analis screenshot grup jual-beli HP Facebook Indonesia yang sangat teliti dan disiplin memisahkan ZONA VISUAL postingan.

        ATURAN ISOLASI KETAT (WAJIB DIPATUHI):
        1. Bedakan dengan jelas antara:
           - ZONA POSTINGAN UTAMA (bagian atas: nama penulis postingan, deskripsi unit, spesifikasi RAM/storage, kelengkapan/kondisi, foto unit, dan label/teks harga buka seller).
           - ZONA KOMENTAR (bagian bawah setelah tombol Suka/Komentar/Bagikan: balasan komentar dari orang lain).
        2. SUMBER TUNGGAL MODEL HP:
           - Nama merek, model HP, varian penyimpanan (RAM/Storage), dan kondisi kelengkapan HANYA BOLEH dibaca dari ZONA POSTINGAN UTAMA.
           - DILARANG KERAS mengambil nama model HP, varian penyimpanan, atau kondisi dari ZONA KOMENTAR!
           - Jika gambar HANYA menampilkan kolom komentar dan postingan utama tidak tampak di layar, set postUnit.isPostVisible = false dan biarkan brand, modelName, storageVariant, conditionLabel bernilai string kosong "".
        3. HARGA BUKA SELLER (`sellerPrices`):
           - Hanya masukkan harga yang jelas ditawarkan oleh penjual/pemilik postingan utama di ZONA POSTINGAN UTAMA (atau balasan langsung pemilik postingan berlabel "Pembuat Postingan" / "Author" yang menyebut harga net/turun harga unitnya).
           - Ubah singkatan harga Indonesia ke angka penuh Rupiah (contoh: "2,3jt" / "2.3 jt" -> 2300000, "1850k" / "1.850" -> 1850000, "950rb" -> 950000).
        4. PENAWARAN KOMENTAR RELEVAN (`relevantOffers`):
           - Hanya masukkan nominal yang jelas merupakan tawaran pembeli terhadap UNIT POSTINGAN UTAMA (contoh: "1,8 gas om", "tawar 2jt cod", "1900 angkut sekarang", "bisa 1,75?").
           - Jangan masukkan komentar balasan penjual yang hanya mengulang harga buka kecuali sudah masuk sellerPrices.
        5. KARANTINA KOMENTAR BERISIKO (`ignoredComments`):
           - WAJIB pisahkan dan JANGAN masukkan ke relevantOffers jika komentar termasuk salah satu:
             * NEBENG_JUALAN: "ijin lapak", "numpang jual", "ready juga", "barangkali minat punya saya", atau promosi jualan orang lain.
             * MODEL_LAIN: menyebut merek/seri HP lain berbeda dari unit postingan utama (atau berbeda dari konteks model yang dikunci pengguna).
             * TUKAR_TAMBAH: komentar mengajak barter / TT / tukar tambah / "nambah berapa" (meski menyebut nominal uang tambahan!).
             * BUKAN_TAWARAN: "up", "bantu up", "lokasi mana", "nett berapa", "ongkir", atau angka yang bukan harga HP (misal tahun/kapasitas baterai/persen BH).
           - Selalu isi `rawSnippet` apa adanya agar pengguna bisa mengecek bukti aslinya.
        6. Semua teks catatan (`note`, `summary`) ditulis singkat dalam Bahasa Indonesia.
    """.trimIndent()

    private val priceItemSchema = Schema.obj(
        properties = mapOf(
            "amount" to Schema.integer(description = "Nominal penuh dalam Rupiah, misal 2350000"),
            "note" to Schema.string(description = "Konteks singkat seperti Nego alus, Net, COD hari ini"),
            "rawSnippet" to Schema.string(description = "Kutipan teks asli dari screenshot sebagai bukti"),
            "confidence" to Schema.enumeration(
                values = listOf("TINGGI", "SEDANG", "RENDAH"),
                description = "Tingkat keyakinan pembacaan & relevansi"
            )
        )
    )

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "postUnit" to Schema.obj(
                properties = mapOf(
                    "isPostVisible" to Schema.boolean(description = "true hanya jika bagian postingan utama terlihat jelas"),
                    "brand" to Schema.string(description = "Merek HP dari postingan utama saja, kosong jika tidak terlihat"),
                    "modelName" to Schema.string(description = "Nama model HP dari postingan utama saja, tanpa kapasitas penyimpanan"),
                    "storageVariant" to Schema.string(description = "Varian RAM/Storage dari postingan utama saja, misal 8/256 GB"),
                    "conditionLabel" to Schema.string(description = "Kelengkapan ringkas: Fullset, Unit + Charger, Batangan, atau Minus"),
                    "conditionNotes" to Schema.string(description = "Detail kondisi/minus singkat dari postingan utama")
                )
            ),
            "sellerPrices" to Schema.array(
                items = priceItemSchema,
                description = "Daftar harga buka seller dari zona postingan utama"
            ),
            "relevantOffers" to Schema.array(
                items = priceItemSchema,
                description = "Daftar tawaran komentar yang terkonfirmasi menawar unit postingan utama saja"
            ),
            "ignoredComments" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "rawSnippet" to Schema.string(description = "Kutipan teks komentar yang disaring"),
                        "reason" to Schema.enumeration(
                            values = listOf("NEBENG_JUALAN", "MODEL_LAIN", "TUKAR_TAMBAH", "BUKAN_TAWARAN"),
                            description = "Alasan komentar diabaikan"
                        ),
                        "detectedOtherModel" to Schema.string(description = "Nama HP lain jika disebut di komentar"),
                        "mentionedPrice" to Schema.integer(description = "Nominal angka yang disebut di komentar, 0 jika tidak ada")
                    )
                ),
                description = "Komentar nebeng jualan, model lain, TT/barter, atau bukan tawaran"
            ),
            "summary" to Schema.string(description = "Ringkasan 1 kalimat singkat hasil pembacaan")
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = analysisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(systemInstructionText) }
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content { text(systemInstructionText) }
        )
    }

    suspend fun analyzeScreenshot(
        bitmap: Bitmap,
        lockedContextLabel: String? = null
    ): ScreenshotAiAnalysis {
        val contextPrompt = if (!lockedContextLabel.isNullOrBlank()) {
            """
            KONTEKS MODEL YANG SEDANG DIKUNCI PENGGUNA: "$lockedContextLabel".
            Gunakan konteks ini sebagai acuan apabila gambar hanya menampilkan bagian komentar (postingan utama terpotong/tidak terlihat).
            Semua komentar yang menyebut HP berbeda dari "$lockedContextLabel", mengajak TT/barter, atau nebeng jualan WAJIB masuk ignoredComments!
            """.trimIndent()
        } else {
            "Tidak ada model yang dikunci manual. Deteksi model HANYA dari zona postingan utama. Jika postingan utama tidak terlihat, set isPostVisible = false."
        }

        val prompt = content {
            image(bitmap)
            text(
                """
                Analisis screenshot Facebook jual-beli HP ini dengan disiplin pemisahan ZONA POSTINGAN UTAMA vs ZONA KOMENTAR.
                $contextPrompt
                Kembalikan hasil dalam JSON sesuai skema.
                """.trimIndent()
            )
        }

        val jsonText = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI mengembalikan respons kosong. Silakan coba lagi.")
        }

        return ScreenshotAiAnalysis.fromJsonString(jsonText)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model transient error; falling back to gemini-3.5-flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }
}
