package com.example.data

import com.example.data.local.ConditionTierEntity
import com.example.data.local.LedgerDao
import com.example.data.local.PendingCaptureEntity
import com.example.data.local.PhoneModelEntity
import com.example.data.local.PhoneModelFull
import com.example.data.local.PriceEntryEntity
import com.example.data.local.ScreenshotAssetEntity
import com.example.data.local.StorageVariantEntity
import com.example.data.storage.ScreenshotVault
import kotlinx.coroutines.flow.Flow

data class DraftReviewPrice(
    val type: String, // SELLER_ASK | COMMENT_OFFER
    val amount: Long,
    val note: String,
    val rawSnippet: String
)

class LedgerRepository(private val dao: LedgerDao) {
    val allModelsFull: Flow<List<PhoneModelFull>> = dao.observeAllModelsFull()
    val pendingCaptures: Flow<List<PendingCaptureEntity>> = dao.observePendingCaptures()
    val pendingCount: Flow<Int> = dao.observePendingCount()

    fun observeModelFull(modelId: Long): Flow<PhoneModelFull?> = dao.observeModelFull(modelId)

    suspend fun getModelFullOnce(modelId: Long): PhoneModelFull? = dao.getModelFullOnce(modelId)

    suspend fun createPhoneModel(
        brand: String,
        modelName: String,
        firstVariantLabel: String,
        firstConditionLabel: String = "Fullset Mulus",
        notes: String = ""
    ): Triple<Long, Long, Long> {
        val now = System.currentTimeMillis()
        val modelId = dao.insertPhoneModel(
            PhoneModelEntity(
                brand = brand.trim(),
                modelName = modelName.trim(),
                notes = notes.trim(),
                createdAt = now,
                updatedAt = now
            )
        )
        val variantId = dao.insertVariant(
            StorageVariantEntity(
                phoneModelId = modelId,
                label = firstVariantLabel.trim().ifEmpty { "Standar" },
                sortOrder = 0
            )
        )
        val conditionId = dao.insertCondition(
            ConditionTierEntity(
                variantId = variantId,
                label = firstConditionLabel.trim().ifEmpty { "Fullset Mulus" }
            )
        )
        return Triple(modelId, variantId, conditionId)
    }

    suspend fun deletePhoneModel(modelFull: PhoneModelFull) {
        modelFull.variants.forEach { v ->
            v.conditions.forEach { c ->
                c.screenshots.forEach { ScreenshotVault.deleteFile(it.localPath) }
            }
        }
        dao.deletePhoneModel(modelFull.model)
    }

    suspend fun addVariant(modelId: Long, label: String, defaultCondition: String = "Fullset Mulus"): Pair<Long, Long> {
        val existing = dao.getVariantsForModel(modelId)
        val variantId = dao.insertVariant(
            StorageVariantEntity(
                phoneModelId = modelId,
                label = label.trim(),
                sortOrder = existing.size
            )
        )
        val conditionId = dao.insertCondition(
            ConditionTierEntity(
                variantId = variantId,
                label = defaultCondition.trim().ifEmpty { "Fullset Mulus" }
            )
        )
        dao.touchPhoneModel(modelId)
        return variantId to conditionId
    }

    suspend fun addCondition(modelId: Long, variantId: Long, label: String): Long {
        val id = dao.insertCondition(
            ConditionTierEntity(
                variantId = variantId,
                label = label.trim()
            )
        )
        dao.touchPhoneModel(modelId)
        return id
    }

    suspend fun updateConditionSettings(
        modelId: Long,
        condition: ConditionTierEntity
    ) {
        dao.updateCondition(condition)
        dao.touchPhoneModel(modelId)
    }

    suspend fun addPriceEntry(
        modelId: Long,
        conditionTierId: Long,
        type: String,
        amount: Long,
        note: String = "",
        rawSnippet: String = "",
        screenshotId: Long? = null
    ) {
        dao.insertPriceEntry(
            PriceEntryEntity(
                conditionTierId = conditionTierId,
                type = type,
                amount = amount,
                note = note.trim(),
                rawSnippet = rawSnippet.trim(),
                screenshotId = screenshotId,
                createdAt = System.currentTimeMillis()
            )
        )
        dao.touchPhoneModel(modelId)
    }

    suspend fun deletePriceEntry(modelId: Long, entryId: Long) {
        dao.deletePriceEntryById(entryId)
        dao.touchPhoneModel(modelId)
    }

    suspend fun attachScreenshotToCondition(modelId: Long, conditionTierId: Long, localPath: String, caption: String = ""): Long {
        val id = dao.insertScreenshot(
            ScreenshotAssetEntity(
                conditionTierId = conditionTierId,
                localPath = localPath,
                caption = caption.trim()
            )
        )
        dao.touchPhoneModel(modelId)
        return id
    }

    suspend fun deleteScreenshot(modelId: Long, screenshotId: Long) {
        val asset = dao.getScreenshotById(screenshotId)
        if (asset != null) {
            ScreenshotVault.deleteFile(asset.localPath)
        }
        dao.deleteScreenshotById(screenshotId)
        dao.touchPhoneModel(modelId)
    }

    suspend fun enqueuePendingCapture(
        localPath: String,
        source: String,
        lockedModelId: Long? = null,
        lockedVariantId: Long? = null,
        lockedConditionId: Long? = null,
        lockedContextLabel: String? = null
    ): Long {
        return dao.insertPendingCapture(
            PendingCaptureEntity(
                localPath = localPath,
                source = source,
                lockedModelId = lockedModelId,
                lockedVariantId = lockedVariantId,
                lockedConditionId = lockedConditionId,
                lockedContextLabel = lockedContextLabel
            )
        )
    }

    suspend fun getPendingCapture(id: Long): PendingCaptureEntity? = dao.getPendingCaptureById(id)

    suspend fun getNextQueuedCapture(): PendingCaptureEntity? = dao.getNextPendingByStatus("QUEUED")

    suspend fun updatePendingCapture(capture: PendingCaptureEntity) = dao.updatePendingCapture(capture)

    suspend fun discardPendingCapture(capture: PendingCaptureEntity) {
        ScreenshotVault.deleteFile(capture.localPath)
        dao.deletePendingCaptureById(capture.id)
    }

    /**
     * Menyimpan hasil tinjauan AI: memastikan hierarki Model → Varian → Kondisi tersedia,
     * menautkan screenshot privat ke kondisi tujuan, menyimpan entri harga terpilih,
     * dan menghapus item dari antrean PendingCapture.
     */
    suspend fun commitPendingReview(
        pending: PendingCaptureEntity,
        brand: String,
        modelName: String,
        variantLabel: String,
        conditionLabel: String,
        existingModelId: Long?,
        selectedPrices: List<DraftReviewPrice>,
        keepScreenshotInVault: Boolean
    ): Triple<Long, Long, Long> {
        val modelId = existingModelId ?: run {
            val all = dao.getAllModelsOnce()
            val match = all.firstOrNull {
                it.modelName.equals(modelName.trim(), ignoreCase = true) &&
                    (brand.isBlank() || it.brand.equals(brand.trim(), ignoreCase = true))
            }
            match?.id ?: dao.insertPhoneModel(
                PhoneModelEntity(
                    brand = brand.trim().ifEmpty { guessBrand(modelName) },
                    modelName = modelName.trim().ifEmpty { "HP Tanpa Nama" }
                )
            )
        }

        val normVariant = variantLabel.trim().ifEmpty { "Standar" }
        val existingVariants = dao.getVariantsForModel(modelId)
        val variantId = existingVariants.firstOrNull {
            it.label.equals(normVariant, ignoreCase = true)
        }?.id ?: dao.insertVariant(
            StorageVariantEntity(
                phoneModelId = modelId,
                label = normVariant,
                sortOrder = existingVariants.size
            )
        )

        val normCondition = conditionLabel.trim().ifEmpty { "Fullset Mulus" }
        val existingConditions = dao.getConditionsForVariant(variantId)
        val conditionId = existingConditions.firstOrNull {
            it.label.equals(normCondition, ignoreCase = true)
        }?.id ?: dao.insertCondition(
            ConditionTierEntity(
                variantId = variantId,
                label = normCondition
            )
        )

        val screenshotId = if (keepScreenshotInVault) {
            dao.insertScreenshot(
                ScreenshotAssetEntity(
                    conditionTierId = conditionId,
                    localPath = pending.localPath,
                    caption = "Bukti ${selectedPrices.size} harga (${pending.source.lowercase().replace('_', ' ')})"
                )
            )
        } else {
            ScreenshotVault.deleteFile(pending.localPath)
            null
        }

        val now = System.currentTimeMillis()
        if (selectedPrices.isNotEmpty()) {
            dao.insertPriceEntries(
                selectedPrices.map { draft ->
                    PriceEntryEntity(
                        conditionTierId = conditionId,
                        type = draft.type,
                        amount = draft.amount,
                        note = draft.note.trim(),
                        rawSnippet = draft.rawSnippet.trim(),
                        screenshotId = screenshotId,
                        createdAt = now
                    )
                }
            )
        }

        dao.touchPhoneModel(modelId, now)
        dao.deletePendingCaptureById(pending.id)
        return Triple(modelId, variantId, conditionId)
    }

    private fun guessBrand(modelName: String): String {
        val lower = modelName.lowercase()
        return when {
            "iphone" in lower -> "Apple"
            "samsung" in lower || "galaxy" in lower -> "Samsung"
            "redmi" in lower || "poco" in lower || "xiaomi" in lower -> "Xiaomi"
            "oppo" in lower || "reno" in lower -> "OPPO"
            "vivo" in lower || "iqoo" in lower -> "vivo"
            "realme" in lower -> "realme"
            "infinix" in lower -> "Infinix"
            "tecno" in lower -> "TECNO"
            "pixel" in lower -> "Google"
            else -> "Lainnya"
        }
    }
}
