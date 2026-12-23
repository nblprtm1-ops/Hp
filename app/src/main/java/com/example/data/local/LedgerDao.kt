package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {
    @Transaction
    @Query("SELECT * FROM phone_models ORDER BY updatedAt DESC")
    fun observeAllModelsFull(): Flow<List<PhoneModelFull>>

    @Transaction
    @Query("SELECT * FROM phone_models WHERE id = :modelId")
    fun observeModelFull(modelId: Long): Flow<PhoneModelFull?>

    @Transaction
    @Query("SELECT * FROM phone_models WHERE id = :modelId")
    suspend fun getModelFullOnce(modelId: Long): PhoneModelFull?

    @Query("SELECT * FROM phone_models ORDER BY updatedAt DESC")
    suspend fun getAllModelsOnce(): List<PhoneModelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPhoneModel(model: PhoneModelEntity): Long

    @Update
    suspend fun updatePhoneModel(model: PhoneModelEntity)

    @Query("UPDATE phone_models SET updatedAt = :timestamp WHERE id = :modelId")
    suspend fun touchPhoneModel(modelId: Long, timestamp: Long = System.currentTimeMillis())

    @Delete
    suspend fun deletePhoneModel(model: PhoneModelEntity)

    @Query("SELECT * FROM storage_variants WHERE phoneModelId = :modelId ORDER BY sortOrder ASC, id ASC")
    suspend fun getVariantsForModel(modelId: Long): List<StorageVariantEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVariant(variant: StorageVariantEntity): Long

    @Update
    suspend fun updateVariant(variant: StorageVariantEntity)

    @Delete
    suspend fun deleteVariant(variant: StorageVariantEntity)

    @Query("SELECT * FROM condition_tiers WHERE variantId = :variantId ORDER BY id ASC")
    suspend fun getConditionsForVariant(variantId: Long): List<ConditionTierEntity>

    @Query("SELECT * FROM condition_tiers WHERE id = :conditionId")
    suspend fun getConditionById(conditionId: Long): ConditionTierEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCondition(condition: ConditionTierEntity): Long

    @Update
    suspend fun updateCondition(condition: ConditionTierEntity)

    @Delete
    suspend fun deleteCondition(condition: ConditionTierEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPriceEntry(entry: PriceEntryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPriceEntries(entries: List<PriceEntryEntity>)

    @Update
    suspend fun updatePriceEntry(entry: PriceEntryEntity)

    @Query("DELETE FROM price_entries WHERE id = :id")
    suspend fun deletePriceEntryById(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScreenshot(asset: ScreenshotAssetEntity): Long

    @Query("SELECT * FROM screenshot_assets WHERE id = :id")
    suspend fun getScreenshotById(id: Long): ScreenshotAssetEntity?

    @Query("DELETE FROM screenshot_assets WHERE id = :id")
    suspend fun deleteScreenshotById(id: Long)

    @Query("SELECT * FROM pending_captures ORDER BY createdAt DESC")
    fun observePendingCaptures(): Flow<List<PendingCaptureEntity>>

    @Query("SELECT COUNT(*) FROM pending_captures")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM pending_captures WHERE id = :id")
    suspend fun getPendingCaptureById(id: Long): PendingCaptureEntity?

    @Query("SELECT * FROM pending_captures WHERE status = :status ORDER BY createdAt ASC LIMIT 1")
    suspend fun getNextPendingByStatus(status: String): PendingCaptureEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPendingCapture(capture: PendingCaptureEntity): Long

    @Update
    suspend fun updatePendingCapture(capture: PendingCaptureEntity)

    @Query("DELETE FROM pending_captures WHERE id = :id")
    suspend fun deletePendingCaptureById(id: Long)
}
