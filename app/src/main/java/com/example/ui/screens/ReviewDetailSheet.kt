package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.ai.IgnoreReason
import com.example.ai.ScreenshotAiAnalysis
import com.example.data.DraftReviewPrice
import com.example.data.local.PendingCaptureEntity
import com.example.data.local.PhoneModelFull
import com.example.data.local.PriceEntryType
import com.example.ui.theme.PriceMediumStyle
import com.example.util.Formatters
import java.io.File

private data class ReviewPriceRowState(
    val type: String,
    val amountText: String,
    val note: String,
    val rawSnippet: String,
    val confidence: String,
    val checked: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewDetailDialog(
    capture: PendingCaptureEntity,
    existingModels: List<PhoneModelFull>,
    onDismiss: () -> Unit,
    onDiscard: () -> Unit,
    onCommit: (
        brand: String,
        modelName: String,
        variantLabel: String,
        conditionLabel: String,
        existingModelId: Long?,
        selectedPrices: List<DraftReviewPrice>,
        keepScreenshotInVault: Boolean
    ) -> Unit
) {
    val analysis = remember(capture.aiResultJson) {
        capture.aiResultJson?.let {
            runCatching { ScreenshotAiAnalysis.fromJsonString(it) }.getOrNull()
        }
    }

    val matchedLockedModel = remember(capture.lockedModelId, existingModels) {
        existingModels.firstOrNull { it.model.id == capture.lockedModelId }
    }

    var selectedExistingModelId by remember {
        mutableStateOf(
            matchedLockedModel?.model?.id ?: if (analysis?.postUnit?.isPostVisible == true) {
                existingModels.firstOrNull {
                    it.model.modelName.equals(analysis.postUnit.modelName, ignoreCase = true)
                }?.model?.id
            } else null
        )
    }

    var brand by remember {
        mutableStateOf(
            when {
                analysis?.postUnit?.isPostVisible == true && analysis.postUnit.brand.isNotBlank() -> analysis.postUnit.brand
                matchedLockedModel != null -> matchedLockedModel.model.brand
                else -> ""
            }
        )
    }
    var modelName by remember {
        mutableStateOf(
            when {
                analysis?.postUnit?.isPostVisible == true && analysis.postUnit.modelName.isNotBlank() -> analysis.postUnit.modelName
                matchedLockedModel != null -> matchedLockedModel.model.modelName
                !capture.lockedContextLabel.isNullOrBlank() -> capture.lockedContextLabel
                else -> ""
            }
        )
    }
    var variantLabel by remember {
        mutableStateOf(
            when {
                analysis?.postUnit?.isPostVisible == true && analysis.postUnit.storageVariant.isNotBlank() -> analysis.postUnit.storageVariant
                matchedLockedModel != null -> matchedLockedModel.variants.firstOrNull { it.variant.id == capture.lockedVariantId }?.variant?.label
                    ?: matchedLockedModel.variants.firstOrNull()?.variant?.label.orEmpty()
                else -> "Standar"
            }
        )
    }
    var conditionLabel by remember {
        mutableStateOf(
            when {
                analysis?.postUnit?.isPostVisible == true && analysis.postUnit.conditionLabel.isNotBlank() -> analysis.postUnit.conditionLabel
                matchedLockedModel != null -> matchedLockedModel.variants.flatMap { it.conditions }
                    .firstOrNull { it.condition.id == capture.lockedConditionId }?.condition?.label
                    ?: "Fullset Mulus"
                else -> "Fullset Mulus"
            }
        )
    }

    var keepScreenshot by remember { mutableStateOf(true) }
    var showIgnoredExpanded by remember { mutableStateOf(false) }
    var showFullImage by remember { mutableStateOf(false) }

    val draftPrices = remember(analysis) {
        mutableStateListOf<ReviewPriceRowState>().apply {
            analysis?.sellerPrices?.forEach { p ->
                add(
                    ReviewPriceRowState(
                        type = PriceEntryType.SELLER_ASK,
                        amountText = p.amount.toString(),
                        note = p.note,
                        rawSnippet = p.rawSnippet,
                        confidence = p.confidence,
                        checked = p.confidence != "RENDAH"
                    )
                )
            }
            analysis?.relevantOffers?.forEach { p ->
                add(
                    ReviewPriceRowState(
                        type = PriceEntryType.COMMENT_OFFER,
                        amountText = p.amount.toString(),
                        note = p.note,
                        rawSnippet = p.rawSnippet,
                        confidence = p.confidence,
                        checked = p.confidence != "RENDAH"
                    )
                )
            }
        }
    }

    val rescuedIndices = remember { mutableStateListOf<Int>() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = { Text("Verifikasi Hasil AI", style = MaterialTheme.typography.titleLarge) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Tutup layar tinjauan")
                        }
                    },
                    actions = {
                        TextButton(onClick = onDiscard) {
                            Text("Buang", color = MaterialTheme.colorScheme.error)
                        }
                    }
                )
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    val readyCount = draftPrices.count { it.checked && (Formatters.parseRupiahInput(it.amountText) ?: 0L) > 0L }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                val selected = draftPrices.mapNotNull { row ->
                                    val amt = Formatters.parseRupiahInput(row.amountText)
                                    if (row.checked && amt != null && amt > 0L) {
                                        DraftReviewPrice(
                                            type = row.type,
                                            amount = amt,
                                            note = row.note,
                                            rawSnippet = row.rawSnippet
                                        )
                                    } else null
                                }
                                onCommit(
                                    brand,
                                    modelName,
                                    variantLabel,
                                    conditionLabel,
                                    selectedExistingModelId,
                                    selected,
                                    keepScreenshot
                                )
                            },
                            enabled = modelName.isNotBlank() && (readyCount > 0 || keepScreenshot),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("commit_review_button")
                        ) {
                            Text("Simpan $readyCount Harga ke Buku Kas")
                        }
                    }
                }
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Pratinjau Screenshot
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showFullImage = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = File(capture.localPath),
                                contentDescription = "Screenshot yang sedang ditinjau",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 64.dp, height = 88.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Bukti Screenshot Privat",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = analysis?.summary?.takeIf { it.isNotBlank() }
                                        ?: "Ketuk untuk perbesar & cocokkan teks asli.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // BLOK 1: INFO UNIT UTAMA (HANYA DARI POSTINGAN)
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "1. INFO UNIT UTAMA (POSTINGAN)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )

                            val postVisible = analysis?.postUnit?.isPostVisible == true
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (postVisible) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (postVisible) Icons.Outlined.Info else Icons.Outlined.WarningAmber,
                                        contentDescription = null,
                                        tint = if (postVisible) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            postVisible -> "Terbaca khusus dari zona postingan utama"
                                            !capture.lockedContextLabel.isNullOrBlank() -> "Hanya komentar terlihat — memakai konteks sesi: ${capture.lockedContextLabel}"
                                            else -> "Postingan utama tidak terlihat — pilih atau ketik model HP manual"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (postVisible) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }

                            if (existingModels.isNotEmpty()) {
                                Text(
                                    text = "Simpan ke model yang sudah ada:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = selectedExistingModelId == null,
                                        onClick = { selectedExistingModelId = null },
                                        label = { Text("+ Model Baru") }
                                    )
                                    existingModels.forEach { m ->
                                        FilterChip(
                                            selected = selectedExistingModelId == m.model.id,
                                            onClick = {
                                                selectedExistingModelId = m.model.id
                                                brand = m.model.brand
                                                modelName = m.model.modelName
                                            },
                                            label = { Text(m.model.modelName, maxLines = 1) }
                                        )
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = brand,
                                    onValueChange = { brand = it },
                                    label = { Text("Merek") },
                                    singleLine = true,
                                    modifier = Modifier.weight(0.4f)
                                )
                                OutlinedTextField(
                                    value = modelName,
                                    onValueChange = { modelName = it },
                                    label = { Text("Model HP") },
                                    singleLine = true,
                                    modifier = Modifier.weight(0.6f).testTag("review_model_name_input")
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = variantLabel,
                                    onValueChange = { variantLabel = it },
                                    label = { Text("Varian RAM/Storage") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = conditionLabel,
                                    onValueChange = { conditionLabel = it },
                                    label = { Text("Kondisi") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Simpan foto ke brankas screenshot model ini",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = keepScreenshot,
                                    onCheckedChange = { keepScreenshot = it }
                                )
                            }
                        }
                    }
                }

                // BLOK 2: HARGA YANG AKAN DIMASUKKAN (SELLER vs KOMENTAR RELEVAN)
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "2. HARGA TERPILIH (${draftPrices.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(
                                    onClick = {
                                        draftPrices.add(
                                            ReviewPriceRowState(
                                                type = PriceEntryType.SELLER_ASK,
                                                amountText = "",
                                                note = "Input manual",
                                                rawSnippet = "",
                                                confidence = "TINGGI",
                                                checked = true
                                            )
                                        )
                                    }
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Tambah")
                                }
                            }

                            if (draftPrices.isEmpty()) {
                                Text(
                                    text = "Tidak ada harga seller/tawaran relevan yang terdeteksi otomatis. Ketuk \"+ Tambah\" untuk input manual.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                draftPrices.forEachIndexed { index, row ->
                                    val isSeller = row.type == PriceEntryType.SELLER_ASK
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (row.checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                            else MaterialTheme.colorScheme.outlineVariant
                                        )
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Checkbox(
                                                    checked = row.checked,
                                                    onCheckedChange = { checked ->
                                                        draftPrices[index] = row.copy(checked = checked)
                                                    }
                                                )
                                                FilterChip(
                                                    selected = isSeller,
                                                    onClick = {
                                                        draftPrices[index] = row.copy(
                                                            type = if (isSeller) PriceEntryType.COMMENT_OFFER else PriceEntryType.SELLER_ASK
                                                        )
                                                    },
                                                    label = { Text(if (isSeller) "Seller Buka" else "Tawaran") }
                                                )
                                                Spacer(modifier = Modifier.weight(1f))
                                                Text(
                                                    text = "Yakin: ${row.confidence.lowercase()}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            OutlinedTextField(
                                                value = row.amountText,
                                                onValueChange = { txt ->
                                                    draftPrices[index] = row.copy(amountText = txt)
                                                },
                                                label = { Text("Nominal (Rp)") },
                                                supportingText = {
                                                    val parsedVal = Formatters.parseRupiahInput(row.amountText)
                                                    if (parsedVal != null && parsedVal > 0L) {
                                                        Text(Formatters.rupiah(parsedVal), style = PriceMediumStyle)
                                                    }
                                                },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            if (row.rawSnippet.isNotBlank()) {
                                                Text(
                                                    text = "Bukti: \"${row.rawSnippet}\"",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // BLOK 3: KOMENTAR YANG DISARING (DEFAULT DILIPAT & TIDAK DICENTANG)
                val ignoredList = analysis?.ignoredComments.orEmpty()
                if (ignoredList.isNotEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showIgnoredExpanded = !showIgnoredExpanded }
                                        .testTag("toggle_ignored_comments_row"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FilterAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "3. KOMENTAR DISARING (${ignoredList.size})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Nebeng jualan, model lain, atau TT — tidak dimasukkan otomatis.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                        )
                                    }
                                    Icon(
                                        imageVector = if (showIgnoredExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = if (showIgnoredExpanded) "Tutup daftar disaring" else "Buka daftar disaring",
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }

                                AnimatedVisibility(visible = showIgnoredExpanded) {
                                    Column(
                                        modifier = Modifier.padding(top = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f))
                                        ignoredList.forEachIndexed { idx, ignored ->
                                            val rescued = idx in rescuedIndices
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surface
                                            ) {
                                                Column(modifier = Modifier.padding(10.dp)) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(MaterialTheme.colorScheme.errorContainer)
                                                                .padding(horizontal = 7.dp, vertical = 2.dp)
                                                        ) {
                                                            Text(
                                                                text = IgnoreReason.label(ignored.reason),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                                fontWeight = FontWeight.SemiBold
                                                            )
                                                        }
                                                        if (ignored.mentionedPrice > 0L && !rescued) {
                                                            OutlinedButton(
                                                                onClick = {
                                                                    rescuedIndices.add(idx)
                                                                    draftPrices.add(
                                                                        ReviewPriceRowState(
                                                                            type = PriceEntryType.COMMENT_OFFER,
                                                                            amountText = ignored.mentionedPrice.toString(),
                                                                            note = "Dipulihkan manual",
                                                                            rawSnippet = ignored.rawSnippet,
                                                                            confidence = "SEDANG",
                                                                            checked = true
                                                                        )
                                                                    )
                                                                }
                                                            ) {
                                                                Text("Masukkan", style = MaterialTheme.typography.labelSmall)
                                                            }
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text(
                                                        text = "\"${ignored.rawSnippet}\"",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    if (ignored.detectedOtherModel.isNotBlank()) {
                                                        Text(
                                                            text = "Menyebut HP lain: ${ignored.detectedOtherModel}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.error
                                                        )
                                                    }
                                                    if (ignored.mentionedPrice > 0L) {
                                                        Text(
                                                            text = "Angka disebut: ${Formatters.rupiah(ignored.mentionedPrice)}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFullImage) {
        FullScreenScreenshotViewer(
            localPath = capture.localPath,
            caption = "Bukti screenshot sumber analisis AI",
            onDismiss = { showFullImage = false }
        )
    }
}
