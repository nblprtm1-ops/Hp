package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.ConditionTierEntity
import com.example.data.local.PhoneModelFull
import com.example.data.local.PriceEntryEntity
import com.example.data.local.PriceEntryType
import com.example.data.local.ScreenshotAssetEntity
import com.example.research.LockedResearchContext
import com.example.ui.BukuHargaViewModel
import com.example.ui.theme.PriceDisplayStyle
import com.example.ui.theme.PriceMediumStyle
import com.example.util.Formatters
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelDetailScreen(
    modelFull: PhoneModelFull,
    activeContext: LockedResearchContext?,
    snackbarHostState: androidx.compose.material3.SnackbarHostState,
    onBack: () -> Unit,
    onDeleteModel: (PhoneModelFull) -> Unit,
    onAddVariant: (Long, String, (Long, Long) -> Unit) -> Unit,
    onAddCondition: (Long, Long, String, (Long) -> Unit) -> Unit,
    onUpdateConditionSettings: (Long, ConditionTierEntity) -> Unit,
    onAddManualPrice: (Long, Long, String, Long, String) -> Unit,
    onDeletePrice: (Long, Long) -> Unit,
    onDeleteScreenshot: (Long, Long) -> Unit,
    onLockResearchContext: (Long, Long, Long, String) -> Unit,
    onScanForContext: (Long, Long, Long, String) -> Unit,
    onAddVaultScreenshotOnly: (Long, Long) -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedVariantId by remember(modelFull.model.id) {
        mutableStateOf(modelFull.variants.firstOrNull()?.variant?.id)
    }
    val selectedVariant = modelFull.variants.firstOrNull { it.variant.id == selectedVariantId }
        ?: modelFull.variants.firstOrNull()

    var selectedConditionId by remember(selectedVariant?.variant?.id) {
        mutableStateOf(selectedVariant?.conditions?.firstOrNull()?.condition?.id)
    }
    val selectedConditionFull = selectedVariant?.conditions?.firstOrNull { it.condition.id == selectedConditionId }
        ?: selectedVariant?.conditions?.firstOrNull()

    LaunchedEffect(modelFull.variants) {
        if (selectedVariant == null && modelFull.variants.isNotEmpty()) {
            selectedVariantId = modelFull.variants.first().variant.id
        }
    }

    var showAddVariantDialog by remember { mutableStateOf(false) }
    var showAddConditionDialog by remember { mutableStateOf(false) }
    var showAddPriceDialog by remember { mutableStateOf(false) }
    var showMarginDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var viewerScreenshot by remember { mutableStateOf<ScreenshotAssetEntity?>(null) }
    var priceFilterTab by remember { mutableIntStateOf(0) } // 0 = Semua, 1 = Seller, 2 = Komentar, 3 = Deal

    val contextLabel = remember(modelFull.model, selectedVariant, selectedConditionFull) {
        listOfNotNull(
            modelFull.model.brand,
            modelFull.model.modelName,
            selectedVariant?.variant?.label,
            selectedConditionFull?.condition?.label
        ).filter { it.isNotBlank() }.joinToString(" ")
    }
    val isThisLocked = activeContext?.isManualLock == true &&
        activeContext.conditionId == selectedConditionFull?.condition?.id

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { androidx.compose.material3.SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = modelFull.model.brand.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = modelFull.model.modelName,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    if (selectedVariant != null && selectedConditionFull != null) {
                        IconButton(
                            onClick = {
                                onLockResearchContext(
                                    modelFull.model.id,
                                    selectedVariant.variant.id,
                                    selectedConditionFull.condition.id,
                                    contextLabel
                                )
                            },
                            modifier = Modifier.testTag("lock_context_button")
                        ) {
                            Icon(
                                imageVector = if (isThisLocked) Icons.Filled.Lock else Icons.Outlined.LockOpen,
                                contentDescription = "Kunci model ini untuk Mode Riset",
                                tint = if (isThisLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.testTag("delete_model_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Hapus model HP",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Baris Varian Penyimpanan
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "VARIAN PENYIMPANAN",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            modelFull.variants.forEach { v ->
                                FilterChip(
                                    selected = v.variant.id == selectedVariant?.variant?.id,
                                    onClick = {
                                        selectedVariantId = v.variant.id
                                        selectedConditionId = v.conditions.firstOrNull()?.condition?.id
                                    },
                                    label = { Text(v.variant.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                                    ),
                                    modifier = Modifier.testTag("variant_chip_${v.variant.id}")
                                )
                            }
                            OutlinedButton(
                                onClick = { showAddVariantDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("add_variant_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Varian", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                // Baris Kondisi Kelengkapan
                if (selectedVariant != null) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "KONDISI & KELENGKAPAN",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                selectedVariant.conditions.forEach { c ->
                                    FilterChip(
                                        selected = c.condition.id == selectedConditionFull?.condition?.id,
                                        onClick = { selectedConditionId = c.condition.id },
                                        label = { Text(c.condition.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        modifier = Modifier.testTag("condition_chip_${c.condition.id}")
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showAddConditionDialog = true },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("add_condition_button")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Kondisi", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                // Kartu Ringkasan Buku Kas Harga
                if (selectedVariant != null && selectedConditionFull != null) {
                    val cond = selectedConditionFull.condition
                    val stats = BukuHargaViewModel.computeConditionStats(
                        cond,
                        selectedConditionFull.prices.map { it.type to it.amount }
                    )

                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "HARGA BELI OPTIMAL",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = Formatters.rupiah(stats.optimalBuyPrice),
                                            style = PriceDisplayStyle,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(
                                        onClick = { showMarginDialog = true },
                                        modifier = Modifier.testTag("edit_margin_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Tune,
                                            contentDescription = "Atur target margin & biaya",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                if (stats.estimatedProfitAtOptimal != null && stats.estimatedProfitAtOptimal > 0) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = "Est. Untung ${Formatters.rupiah(stats.estimatedProfitAtOptimal)} jika terjual di harga pasar",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LedgerMetricChip(
                                        label = "MINIMAL",
                                        value = Formatters.rupiahCompact(stats.minPrice),
                                        accentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    LedgerMetricChip(
                                        label = "HARGA PASAR",
                                        value = Formatters.rupiahCompact(stats.marketPrice),
                                        accentColor = MaterialTheme.colorScheme.onSurface,
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    LedgerMetricChip(
                                        label = "MAKSIMAL",
                                        value = Formatters.rupiahCompact(stats.maxPrice),
                                        accentColor = MaterialTheme.colorScheme.onErrorContainer,
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Spacer(modifier = Modifier.height(10.dp))

                                val marginDesc = if (cond.usePercentMargin) "${cond.targetMarginPercent}%" else Formatters.rupiah(cond.targetMarginAmount)
                                val costDesc = if (cond.extraCostAmount > 0) " • Biaya ${Formatters.rupiahCompact(cond.extraCostAmount)}" else ""
                                Text(
                                    text = "Target margin: $marginDesc$costDesc • ${stats.sellerCount} seller, ${stats.commentOfferCount} tawaran, ${stats.dealCount} deal",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            onScanForContext(
                                                modelFull.model.id,
                                                selectedVariant.variant.id,
                                                cond.id,
                                                contextLabel
                                            )
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("scan_for_model_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Pindai AI", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { showAddPriceDialog = true },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("add_manual_price_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Catat Harga", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }

                    // Brankas Screenshot Khusus Kombinasi Ini
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.Collections,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Brankas Screenshot (${selectedConditionFull.screenshots.size})",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                    }
                                    TextButton(
                                        onClick = { onAddVaultScreenshotOnly(modelFull.model.id, cond.id) },
                                        modifier = Modifier.testTag("add_vault_screenshot_button")
                                    ) {
                                        Text("+ Simpan SS")
                                    }
                                }

                                if (selectedConditionFull.screenshots.isEmpty()) {
                                    Text(
                                        text = "Belum ada screenshot tersimpan untuk ${selectedVariant.variant.label} (${cond.label}). Semua foto disimpan privat di aplikasi.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        selectedConditionFull.screenshots.sortedByDescending { it.createdAt }.forEach { asset ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                modifier = Modifier
                                                    .width(96.dp)
                                                    .aspectRatio(0.62f)
                                                    .clickable { viewerScreenshot = asset }
                                                    .testTag("vault_thumb_${asset.id}")
                                            ) {
                                                AsyncImage(
                                                    model = File(asset.localPath),
                                                    contentDescription = asset.caption.ifBlank { "Bukti screenshot" },
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Daftar Entri Harga
                    val allPrices = selectedConditionFull.prices.sortedByDescending { it.createdAt }
                    val filteredPrices = when (priceFilterTab) {
                        1 -> allPrices.filter { it.type == PriceEntryType.SELLER_ASK }
                        2 -> allPrices.filter { it.type == PriceEntryType.COMMENT_OFFER }
                        3 -> allPrices.filter { it.type == PriceEntryType.SOLD_DEAL }
                        else -> allPrices
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("Semua", "Seller Buka", "Tawaran Komentar", "Deal").forEachIndexed { idx, label ->
                                FilterChip(
                                    selected = priceFilterTab == idx,
                                    onClick = { priceFilterTab = idx },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    if (filteredPrices.isEmpty()) {
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Text(
                                    text = "Belum ada entri harga pada filter ini.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(18.dp)
                                )
                            }
                        }
                    } else {
                        items(filteredPrices, key = { it.id }) { entry ->
                            PriceEntryRow(
                                entry = entry,
                                onDelete = { onDeletePrice(modelFull.model.id, entry.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddVariantDialog) {
        SimpleTextInputDialog(
            title = "Tambah Varian Penyimpanan",
            label = "RAM / Storage",
            placeholder = "Misal: 8/256 GB",
            suggestions = listOf("128 GB", "256 GB", "512 GB"),
            onDismiss = { showAddVariantDialog = false },
            onConfirm = { label ->
                onAddVariant(modelFull.model.id, label) { newVarId, newCondId ->
                    selectedVariantId = newVarId
                    selectedConditionId = newCondId
                }
                showAddVariantDialog = false
            }
        )
    }

    if (showAddConditionDialog && selectedVariant != null) {
        SimpleTextInputDialog(
            title = "Tambah Kondisi Kelengkapan",
            label = "Label Kondisi",
            placeholder = "Misal: Batangan Mulus",
            suggestions = listOf("Fullset", "Unit + Charger", "Batangan"),
            onDismiss = { showAddConditionDialog = false },
            onConfirm = { label ->
                onAddCondition(modelFull.model.id, selectedVariant.variant.id, label) { newCondId ->
                    selectedConditionId = newCondId
                }
                showAddConditionDialog = false
            }
        )
    }

    if (showAddPriceDialog && selectedConditionFull != null) {
        AddPriceEntryDialog(
            onDismiss = { showAddPriceDialog = false },
            onConfirm = { type, amount, note ->
                onAddManualPrice(modelFull.model.id, selectedConditionFull.condition.id, type, amount, note)
                showAddPriceDialog = false
            }
        )
    }

    if (showMarginDialog && selectedConditionFull != null) {
        MarginSettingsDialog(
            condition = selectedConditionFull.condition,
            onDismiss = { showMarginDialog = false },
            onConfirm = { updated ->
                onUpdateConditionSettings(modelFull.model.id, updated)
                showMarginDialog = false
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Hapus ${modelFull.model.modelName}?") },
            text = { Text("Semua varian, catatan harga, dan bukti screenshot untuk model ini akan dihapus permanen dari HP.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteModel(modelFull)
                    },
                    modifier = Modifier.testTag("confirm_delete_model_button")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Batal") }
            }
        )
    }

    viewerScreenshot?.let { asset ->
        FullScreenScreenshotViewer(
            localPath = asset.localPath,
            caption = asset.caption,
            onDismiss = { viewerScreenshot = null },
            onDelete = { onDeleteScreenshot(modelFull.model.id, asset.id) }
        )
    }
}

@Composable
private fun PriceEntryRow(
    entry: PriceEntryEntity,
    onDelete: () -> Unit
) {
    val (badgeLabel, badgeBg, badgeFg) = when (entry.type) {
        PriceEntryType.SELLER_ASK -> Triple(
            "Seller Buka",
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
        PriceEntryType.COMMENT_OFFER -> Triple(
            "Tawaran",
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer
        )
        else -> Triple(
            "Deal Terjual",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(badgeBg)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeFg,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = Formatters.formatDate(entry.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = Formatters.rupiah(entry.amount),
                    style = PriceMediumStyle,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (entry.note.isNotBlank()) {
                    Text(
                        text = entry.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (entry.rawSnippet.isNotBlank()) {
                    Text(
                        text = "\"${entry.rawSnippet}\"",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_price_${entry.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Hapus entri harga",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AddPriceEntryDialog(
    onDismiss: () -> Unit,
    onConfirm: (type: String, amount: Long, note: String) -> Unit
) {
    var selectedType by remember { mutableStateOf(PriceEntryType.SELLER_ASK) }
    var rawAmount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val parsed = Formatters.parseRupiahInput(rawAmount)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat Harga Manual") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        PriceEntryType.SELLER_ASK to "Seller Buka",
                        PriceEntryType.COMMENT_OFFER to "Tawaran",
                        PriceEntryType.SOLD_DEAL to "Deal"
                    ).forEach { (type, label) ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = rawAmount,
                    onValueChange = { rawAmount = it },
                    label = { Text("Nominal (misal 2350000 atau 2,35jt)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("manual_price_amount_input")
                )
                if (parsed != null && parsed > 0L) {
                    Text(
                        text = "Terbaca: ${Formatters.rupiah(parsed)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Catatan singkat (opsional)") },
                    placeholder = { Text("Nego alus / COD / mulus") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { parsed?.let { onConfirm(selectedType, it, note) } },
                enabled = parsed != null && parsed > 0L,
                modifier = Modifier.testTag("confirm_manual_price_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun MarginSettingsDialog(
    condition: ConditionTierEntity,
    onDismiss: () -> Unit,
    onConfirm: (ConditionTierEntity) -> Unit
) {
    var usePercent by remember { mutableStateOf(condition.usePercentMargin) }
    var marginText by remember {
        mutableStateOf(
            if (condition.usePercentMargin) condition.targetMarginPercent.toString()
            else condition.targetMarginAmount.toString()
        )
    }
    var extraCostText by remember { mutableStateOf(if (condition.extraCostAmount > 0) condition.extraCostAmount.toString() else "") }
    var marketOverrideText by remember { mutableStateOf(condition.manualMarketOverride?.toString() ?: "") }
    var optimalOverrideText by remember { mutableStateOf(condition.manualOptimalOverride?.toString() ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Target Margin & Patokan") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pakai persentase (%) margin", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = usePercent,
                        onCheckedChange = {
                            usePercent = it
                            marginText = if (it) condition.targetMarginPercent.toString() else condition.targetMarginAmount.toString()
                        }
                    )
                }
                OutlinedTextField(
                    value = marginText,
                    onValueChange = { marginText = it },
                    label = { Text(if (usePercent) "Target Margin (%)" else "Target Margin (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = extraCostText,
                    onValueChange = { extraCostText = it },
                    label = { Text("Estimasi Biaya Perbaikan / Ongkir (Rp)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = marketOverrideText,
                    onValueChange = { marketOverrideText = it },
                    label = { Text("Override Harga Pasar Manual (opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = optimalOverrideText,
                    onValueChange = { optimalOverrideText = it },
                    label = { Text("Override Beli Optimal Manual (opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val marginVal = if (usePercent) {
                        condition.copy(
                            usePercentMargin = true,
                            targetMarginPercent = marginText.filter { it.isDigit() }.toIntOrNull()?.coerceIn(1, 70) ?: 12
                        )
                    } else {
                        condition.copy(
                            usePercentMargin = false,
                            targetMarginAmount = Formatters.parseRupiahInput(marginText) ?: condition.targetMarginAmount
                        )
                    }
                    onConfirm(
                        marginVal.copy(
                            extraCostAmount = Formatters.parseRupiahInput(extraCostText) ?: 0L,
                            manualMarketOverride = Formatters.parseRupiahInput(marketOverrideText)?.takeIf { it > 0L },
                            manualOptimalOverride = Formatters.parseRupiahInput(optimalOverrideText)?.takeIf { it > 0L }
                        )
                    )
                },
                modifier = Modifier.testTag("save_margin_settings_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
