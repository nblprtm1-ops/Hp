package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DraftReviewPrice
import com.example.data.LedgerRepository
import com.example.data.local.AppDatabase
import com.example.data.local.CaptureSource
import com.example.data.local.ConditionTierEntity
import com.example.data.local.PendingCaptureEntity
import com.example.data.local.PhoneModelFull
import com.example.data.local.PriceEntryType
import com.example.data.storage.ScreenshotVault
import com.example.research.CaptureQueueProcessor
import com.example.research.LockedResearchContext
import com.example.research.ResearchSessionState
import com.example.research.ResearchUiState
import com.example.util.PriceCalculator
import com.example.util.PriceStats
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SortOption(val label: String) {
    UPDATED("Terbaru"),
    NAME("Nama A-Z"),
    OPTIMAL_MARGIN("Margin Tertinggi")
}

enum class MainTab {
    LEDGER,
    REVIEW,
    CHECK
}

data class LedgerUiState(
    val models: List<PhoneModelFull> = emptyList(),
    val filteredModels: List<PhoneModelFull> = emptyList(),
    val availableBrands: List<String> = emptyList(),
    val searchQuery: String = "",
    val selectedBrand: String = "Semua",
    val sortOption: SortOption = SortOption.UPDATED,
    val totalModels: Int = 0,
    val totalScreenshots: Int = 0,
    val totalPriceEntries: Int = 0
)

class BukuHargaViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = LedgerRepository(AppDatabase.getInstance(application).ledgerDao())

    private val _activeTab = MutableStateFlow(MainTab.LEDGER)
    val activeTab: StateFlow<MainTab> = _activeTab.asStateFlow()

    private val _selectedModelId = MutableStateFlow<Long?>(null)
    val selectedModelId: StateFlow<Long?> = _selectedModelId.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    private val _selectedBrand = MutableStateFlow("Semua")
    private val _sortOption = MutableStateFlow(SortOption.UPDATED)

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessage = _snackbarMessage.asSharedFlow()

    val researchState: StateFlow<ResearchUiState> = ResearchSessionState.state

    val pendingCaptures: StateFlow<List<PendingCaptureEntity>> = repository.pendingCaptures
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingCount: StateFlow<Int> = repository.pendingCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val ledgerState: StateFlow<LedgerUiState> = combine(
        repository.allModelsFull,
        _searchQuery,
        _selectedBrand,
        _sortOption
    ) { allModels, query, brand, sort ->
        val brands = listOf("Semua") + allModels.map { it.model.brand.ifBlank { "Lainnya" } }
            .distinct()
            .sorted()

        val filtered = allModels.filter { full ->
            val matchBrand = brand == "Semua" || full.model.brand.equals(brand, ignoreCase = true)
            val q = query.trim().lowercase()
            val matchQuery = q.isEmpty() ||
                full.model.modelName.lowercase().contains(q) ||
                full.model.brand.lowercase().contains(q) ||
                full.variants.any { it.variant.label.lowercase().contains(q) }
            matchBrand && matchQuery
        }.let { list ->
            when (sort) {
                SortOption.UPDATED -> list.sortedByDescending { it.model.updatedAt }
                SortOption.NAME -> list.sortedBy { "${it.model.brand} ${it.model.modelName}".lowercase() }
                SortOption.OPTIMAL_MARGIN -> list.sortedByDescending { modelBestMargin(it) }
            }
        }

        val totalSs = allModels.sumOf { m -> m.variants.sumOf { v -> v.conditions.sumOf { c -> c.screenshots.size } } }
        val totalPrices = allModels.sumOf { m -> m.variants.sumOf { v -> v.conditions.sumOf { c -> c.prices.size } } }

        LedgerUiState(
            models = allModels,
            filteredModels = filtered,
            availableBrands = brands,
            searchQuery = query,
            selectedBrand = if (brand in brands) brand else "Semua",
            sortOption = sort,
            totalModels = allModels.size,
            totalScreenshots = totalSs,
            totalPriceEntries = totalPrices
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LedgerUiState())

    init {
        // Pastikan antrean yang masih berstatus QUEUED langsung dilanjutkan saat aplikasi dibuka
        CaptureQueueProcessor.triggerProcessing(application)
    }

    fun selectTab(tab: MainTab) {
        _activeTab.value = tab
    }

    fun openModelDetail(modelId: Long) {
        _selectedModelId.value = modelId
    }

    fun closeModelDetail() {
        _selectedModelId.value = null
    }

    fun updateSearch(query: String) {
        _searchQuery.value = query
    }

    fun updateBrandFilter(brand: String) {
        _selectedBrand.value = brand
    }

    fun updateSortOption(option: SortOption) {
        _sortOption.value = option
    }

    fun lockResearchContext(
        modelId: Long?,
        variantId: Long?,
        conditionId: Long?,
        label: String
    ) {
        ResearchSessionState.setContext(
            LockedResearchContext(
                modelId = modelId,
                variantId = variantId,
                conditionId = conditionId,
                displayLabel = label,
                isManualLock = true
            )
        )
        emitToast("Konteks riset dikunci ke: $label")
    }

    fun clearResearchContext() {
        ResearchSessionState.setContext(null)
        emitToast("Kunci konteks riset dilepas.")
    }

    fun createModel(
        brand: String,
        modelName: String,
        firstVariant: String,
        firstCondition: String
    ) {
        viewModelScope.launch {
            if (modelName.isBlank()) return@launch
            val (modelId, _, _) = repository.createPhoneModel(
                brand = brand.ifBlank { "Lainnya" },
                modelName = modelName,
                firstVariantLabel = firstVariant.ifBlank { "128 GB" },
                firstConditionLabel = firstCondition.ifBlank { "Fullset Mulus" }
            )
            emitToast("$modelName ditambahkan ke BukuHarga.")
            _selectedModelId.value = modelId
        }
    }

    fun deleteModel(modelFull: PhoneModelFull) {
        viewModelScope.launch {
            repository.deletePhoneModel(modelFull)
            if (_selectedModelId.value == modelFull.model.id) {
                _selectedModelId.value = null
            }
            emitToast("${modelFull.model.modelName} dihapus.")
        }
    }

    fun addVariant(modelId: Long, label: String, onCreated: (Long, Long) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            if (label.isBlank()) return@launch
            val (variantId, condId) = repository.addVariant(modelId, label)
            emitToast("Varian $label ditambahkan.")
            onCreated(variantId, condId)
        }
    }

    fun addCondition(modelId: Long, variantId: Long, label: String, onCreated: (Long) -> Unit = {}) {
        viewModelScope.launch {
            if (label.isBlank()) return@launch
            val condId = repository.addCondition(modelId, variantId, label)
            emitToast("Kondisi $label ditambahkan.")
            onCreated(condId)
        }
    }

    fun updateConditionSettings(modelId: Long, updated: ConditionTierEntity) {
        viewModelScope.launch {
            repository.updateConditionSettings(modelId, updated)
            emitToast("Pengaturan target margin disimpan.")
        }
    }

    fun addManualPrice(
        modelId: Long,
        conditionTierId: Long,
        type: String,
        amount: Long,
        note: String
    ) {
        viewModelScope.launch {
            if (amount <= 0L) return@launch
            repository.addPriceEntry(modelId, conditionTierId, type, amount, note)
            emitToast("Harga berhasil dicatat.")
        }
    }

    fun deletePrice(modelId: Long, entryId: Long) {
        viewModelScope.launch {
            repository.deletePriceEntry(modelId, entryId)
            emitToast("Entri harga dihapus.")
        }
    }

    fun deleteScreenshot(modelId: Long, screenshotId: Long) {
        viewModelScope.launch {
            repository.deleteScreenshot(modelId, screenshotId)
            emitToast("Screenshot dihapus dari brankas.")
        }
    }

    fun importImagesForAi(
        uris: List<Uri>,
        source: String = CaptureSource.PHOTO_PICKER,
        lockedModelId: Long? = null,
        lockedVariantId: Long? = null,
        lockedConditionId: Long? = null,
        lockedContextLabel: String? = null
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val ctx = ResearchSessionState.state.value.activeContext
            val effLabel = lockedContextLabel ?: ctx?.displayLabel?.takeIf { it.isNotBlank() }
            var savedCount = 0
            uris.forEach { uri ->
                val savedPath = ScreenshotVault.importFromUri(getApplication(), uri)
                if (savedPath != null) {
                    repository.enqueuePendingCapture(
                        localPath = savedPath,
                        source = source,
                        lockedModelId = lockedModelId ?: ctx?.modelId,
                        lockedVariantId = lockedVariantId ?: ctx?.variantId,
                        lockedConditionId = lockedConditionId ?: ctx?.conditionId,
                        lockedContextLabel = effLabel
                    )
                    savedCount++
                }
            }
            if (savedCount > 0) {
                _selectedModelId.value = null
                _activeTab.value = MainTab.REVIEW
                emitToast("$savedCount screenshot disalin ke brankas & sedang dibaca AI...")
                CaptureQueueProcessor.triggerProcessing(getApplication())
            } else {
                emitToast("Gagal membaca foto yang dipilih.")
            }
        }
    }

    fun importManualVaultScreenshot(
        modelId: Long,
        conditionTierId: Long,
        uri: Uri,
        caption: String = ""
    ) {
        viewModelScope.launch {
            val path = ScreenshotVault.importFromUri(getApplication(), uri)
            if (path != null) {
                repository.attachScreenshotToCondition(modelId, conditionTierId, path, caption)
                emitToast("Screenshot tersimpan di brankas privat.")
            } else {
                emitToast("Gagal menyimpan screenshot.")
            }
        }
    }

    fun retryCapture(captureId: Long) {
        viewModelScope.launch {
            CaptureQueueProcessor.retrySingle(getApplication(), captureId)
            emitToast("Mencoba analisis AI ulang...")
        }
    }

    fun discardCapture(capture: PendingCaptureEntity) {
        viewModelScope.launch {
            repository.discardPendingCapture(capture)
            emitToast("Tangkapan dibuang.")
        }
    }

    fun commitReview(
        pending: PendingCaptureEntity,
        brand: String,
        modelName: String,
        variantLabel: String,
        conditionLabel: String,
        existingModelId: Long?,
        selectedPrices: List<DraftReviewPrice>,
        keepScreenshotInVault: Boolean
    ) {
        viewModelScope.launch {
            val (modelId, _, _) = repository.commitPendingReview(
                pending = pending,
                brand = brand,
                modelName = modelName,
                variantLabel = variantLabel,
                conditionLabel = conditionLabel,
                existingModelId = existingModelId,
                selectedPrices = selectedPrices,
                keepScreenshotInVault = keepScreenshotInVault
            )
            emitToast("Tersimpan ${selectedPrices.size} harga ke $modelName ($variantLabel).")
            if (pendingCount.value <= 1) {
                _selectedModelId.value = modelId
                _activeTab.value = MainTab.LEDGER
            }
        }
    }

    private fun emitToast(msg: String) {
        _snackbarMessage.tryEmit(msg)
    }

    private fun modelBestMargin(full: PhoneModelFull): Long {
        return full.variants.flatMap { it.conditions }.maxOfOrNull { c ->
            computeConditionStats(c.condition, c.prices.map { it.type to it.amount }).estimatedProfitAtOptimal ?: 0L
        } ?: 0L
    }

    companion object {
        fun computeConditionStats(condition: ConditionTierEntity, typedPrices: List<Pair<String, Long>>): PriceStats {
            val sellers = typedPrices.filter { it.first == PriceEntryType.SELLER_ASK }.map { it.second }
            val offers = typedPrices.filter { it.first == PriceEntryType.COMMENT_OFFER }.map { it.second }
            val deals = typedPrices.filter { it.first == PriceEntryType.SOLD_DEAL }.map { it.second }
            return PriceCalculator.computeStats(
                sellerPrices = sellers,
                commentPrices = offers,
                dealPrices = deals,
                targetMarginAmount = condition.targetMarginAmount,
                targetMarginPercent = condition.targetMarginPercent,
                usePercentMargin = condition.usePercentMargin,
                extraCostAmount = condition.extraCostAmount,
                manualMarketOverride = condition.manualMarketOverride,
                manualOptimalOverride = condition.manualOptimalOverride
            )
        }
    }
}
