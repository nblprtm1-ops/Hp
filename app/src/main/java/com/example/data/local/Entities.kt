package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object PriceEntryType {
    const val SELLER_ASK = "SELLER_ASK"
    const val COMMENT_OFFER = "COMMENT_OFFER"
    const val SOLD_DEAL = "SOLD_DEAL"
}

object CaptureSource {
    const val RESEARCH_CAPTURE = "RESEARCH_CAPTURE"
    const val SHARE_INTENT = "SHARE_INTENT"
    const val PHOTO_PICKER = "PHOTO_PICKER"
}

object CaptureStatus {
    const val QUEUED = "QUEUED"
    const val ANALYZING = "ANALYZING"
    const val READY = "READY"
    const val FAILED = "FAILED"
}

@Entity(tableName = "phone_models")
data class PhoneModelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val brand: String,
    val modelName: String,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "storage_variants",
    foreignKeys = [
        ForeignKey(
            entity = PhoneModelEntity::class,
            parentColumns = ["id"],
            childColumns = ["phoneModelId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("phoneModelId")]
)
data class StorageVariantEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val phoneModelId: Long,
    val label: String,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "condition_tiers",
    foreignKeys = [
        ForeignKey(
            entity = StorageVariantEntity::class,
            parentColumns = ["id"],
            childColumns = ["variantId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("variantId")]
)
data class ConditionTierEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val variantId: Long,
    val label: String,
    val targetMarginAmount: Long = 300_000L,
    val targetMarginPercent: Int = 12,
    val usePercentMargin: Boolean = false,
    val extraCostAmount: Long = 0L,
    val manualMarketOverride: Long? = null,
    val manualOptimalOverride: Long? = null
)

@Entity(
    tableName = "screenshot_assets",
    foreignKeys = [
        ForeignKey(
            entity = ConditionTierEntity::class,
            parentColumns = ["id"],
            childColumns = ["conditionTierId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conditionTierId")]
)
data class ScreenshotAssetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conditionTierId: Long,
    val localPath: String,
    val caption: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "price_entries",
    foreignKeys = [
        ForeignKey(
            entity = ConditionTierEntity::class,
            parentColumns = ["id"],
            childColumns = ["conditionTierId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ScreenshotAssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["screenshotId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("conditionTierId"), Index("screenshotId")]
)
data class PriceEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conditionTierId: Long,
    val type: String, // SELLER_ASK | COMMENT_OFFER | SOLD_DEAL
    val amount: Long,
    val note: String = "",
    val rawSnippet: String = "",
    val screenshotId: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "pending_captures")
data class PendingCaptureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val localPath: String,
    val source: String, // RESEARCH_CAPTURE | SHARE_INTENT | PHOTO_PICKER
    val lockedModelId: Long? = null,
    val lockedVariantId: Long? = null,
    val lockedConditionId: Long? = null,
    val lockedContextLabel: String? = null,
    val status: String = CaptureStatus.QUEUED,
    val aiResultJson: String? = null,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val analyzedAt: Long? = null
)
