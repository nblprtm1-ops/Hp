package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ai.ScreenshotAiAnalysis
import com.example.data.DraftReviewPrice
import com.example.data.local.CaptureSource
import com.example.data.local.CaptureStatus
import com.example.data.local.PendingCaptureEntity
import com.example.data.local.PhoneModelFull
import com.example.util.Formatters
import java.io.File

@Composable
fun ReviewInboxScreen(
    pendingCaptures: List<PendingCaptureEntity>,
    existingModels: List<PhoneModelFull>,
    onPickScreenshots: () -> Unit,
    onRetryCapture: (Long) -> Unit,
    onDiscardCapture: (PendingCaptureEntity) -> Unit,
    onCommitReview: (
        pending: PendingCaptureEntity,
        brand: String,
        modelName: String,
        variantLabel: String,
        conditionLabel: String,
        existingModelId: Long?,
        selectedPrices: List<DraftReviewPrice>,
        keepScreenshotInVault: Boolean
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeReviewItem by remember { mutableStateOf<PendingCaptureEntity?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tinjauan AI",
                            style = MaterialTheme.typography.headlineLarge
                        )
                        Text(
                            text = "Cek pemisahan postingan vs komentar sebelum masuk buku harga.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = onPickScreenshots,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("inbox_pick_photo_button")
                    ) {
                        Icon(Icons.Outlined.Screenshot, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pilih SS")
                    }
                }
            }

            if (pendingCaptures.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_review),
                                contentDescription = "Ilustrasi kotak masuk tinjauan kosong",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(175.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Semua Tangkapan Sudah Rapi",
                                style = MaterialTheme.typography.titleLarge,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Gunakan Mode Riset ON saat scrolling Facebook, Share screenshot dari pratinjau Android, atau pilih foto lewat tombol di atas.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = onPickScreenshots,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("empty_review_pick_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Pilih Screenshot dari Galeri")
                            }
                        }
                    }
                }
            } else {
                items(pendingCaptures, key = { it.id }) { capture ->
                    PendingCaptureCard(
                        capture = capture,
                        onOpenReview = { activeReviewItem = capture },
                        onRetry = { onRetryCapture(capture.id) },
                        onDiscard = { onDiscardCapture(capture) }
                    )
                }
            }
        }
    }

    activeReviewItem?.let { current ->
        // Pastikan item masih ada di antrean
        val liveItem = pendingCaptures.firstOrNull { it.id == current.id }
        if (liveItem != null) {
            ReviewDetailDialog(
                capture = liveItem,
                existingModels = existingModels,
                onDismiss = { activeReviewItem = null },
                onDiscard = {
                    onDiscardCapture(liveItem)
                    activeReviewItem = null
                },
                onCommit = { brand, model, variant, condition, existingId, selected, keepSs ->
                    onCommitReview(liveItem, brand, model, variant, condition, existingId, selected, keepSs)
                    activeReviewItem = null
                }
            )
        } else {
            activeReviewItem = null
        }
    }
}

@Composable
private fun PendingCaptureCard(
    capture: PendingCaptureEntity,
    onOpenReview: () -> Unit,
    onRetry: () -> Unit,
    onDiscard: () -> Unit
) {
    val parsed = remember(capture.aiResultJson) {
        capture.aiResultJson?.let {
            runCatching { ScreenshotAiAnalysis.fromJsonString(it) }.getOrNull()
        }
    }

    val sourceLabel = when (capture.source) {
        CaptureSource.RESEARCH_CAPTURE -> "Mode Riset"
        CaptureSource.SHARE_INTENT -> "Share"
        else -> "Pilih Foto"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = capture.status == CaptureStatus.READY || capture.status == CaptureStatus.FAILED) {
                onOpenReview()
            }
            .testTag("pending_capture_card_${capture.id}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            when (capture.status) {
                CaptureStatus.READY -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                CaptureStatus.FAILED -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                AsyncImage(
                    model = File(capture.localPath),
                    contentDescription = "Thumbnail screenshot antrean",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 68.dp, height = 96.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusBadge(capture.status)
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = sourceLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    when (capture.status) {
                        CaptureStatus.QUEUED, CaptureStatus.ANALYZING -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (capture.status == CaptureStatus.ANALYZING) {
                                        "Memisahkan postingan & komentar..."
                                    } else {
                                        "Menunggu giliran analisis AI..."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (!capture.lockedContextLabel.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Acuan: ${capture.lockedContextLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        CaptureStatus.READY -> {
                            val unitTitle = when {
                                parsed?.postUnit?.isPostVisible == true && parsed.postUnit.modelName.isNotBlank() ->
                                    listOf(parsed.postUnit.brand, parsed.postUnit.modelName, parsed.postUnit.storageVariant)
                                        .filter { it.isNotBlank() }.joinToString(" ")
                                !capture.lockedContextLabel.isNullOrBlank() -> capture.lockedContextLabel
                                else -> "Postingan tidak tampak — pilih model"
                            }
                            Text(
                                text = unitTitle,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${parsed?.sellerPrices?.size ?: 0} harga seller • ${parsed?.relevantOffers?.size ?: 0} tawaran relevan",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            val ignoredCount = parsed?.ignoredComments?.size ?: 0
                            if (ignoredCount > 0) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.FilterAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "$ignoredCount komentar disaring (nebeng/TT/model lain)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                            }
                        }

                        CaptureStatus.FAILED -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Analisis AI gagal",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = capture.errorMessage ?: "Terjadi kesalahan jaringan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = Formatters.formatDateTime(capture.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onDiscard,
                    modifier = Modifier.testTag("discard_capture_${capture.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "Buang tangkapan ini",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (capture.status == CaptureStatus.READY) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onOpenReview,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("review_capture_button_${capture.id}"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Tinjau & Simpan ke Buku Kas")
                }
            } else if (capture.status == CaptureStatus.FAILED) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onRetry,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Coba Lagi")
                    }
                    TextButton(
                        onClick = onOpenReview,
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Input Manual")
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(status: String) {
    val (label, bg, fg) = when (status) {
        CaptureStatus.READY -> Triple(
            "Siap Ditinjau",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        CaptureStatus.FAILED -> Triple(
            "Perlu Cek",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
        else -> Triple(
            "Memproses",
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer
        )
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.SemiBold
        )
    }
}
