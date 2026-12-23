package com.example.data.local

import androidx.room.Embedded
import androidx.room.Relation

data class ConditionWithDetails(
    @Embedded val condition: ConditionTierEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "conditionTierId"
    )
    val prices: List<PriceEntryEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "conditionTierId"
    )
    val screenshots: List<ScreenshotAssetEntity>
)

data class VariantWithConditions(
    @Embedded val variant: StorageVariantEntity,
    @Relation(
        entity = ConditionTierEntity::class,
        parentColumn = "id",
        entityColumn = "variantId"
    )
    val conditions: List<ConditionWithDetails>
)

data class PhoneModelFull(
    @Embedded val model: PhoneModelEntity,
    @Relation(
        entity = StorageVariantEntity::class,
        parentColumn = "id",
        entityColumn = "phoneModelId"
    )
    val variants: List<VariantWithConditions>
)
