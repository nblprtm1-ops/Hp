package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.PhoneModelFull
import com.example.ui.BukuHargaViewModel
import com.example.ui.theme.PriceDisplayStyle
import com.example.ui.theme.PriceMediumStyle
import com.example.util.DealVerdict
import com.example.util.Formatters
import com.example.util.PriceCalculator

@Composable
fun QuickCheckScreen(
    models: List<PhoneModelFull>,
    modifier: Modifier = Modifier
) {
    var selectedModelId by remember(models) { mutableStateOf(models.firstOrNull()?.model?.id) }
    val selectedModel = models.firstOrNull { it.model.id == selectedModelId } ?: models.firstOrNull()

    var selectedVariantId by remember(selectedModel?.model?.id) {
        mutableStateOf(selectedModel?.variants?.firstOrNull()?.variant?.id)
    }
    val selectedVariant = selectedModel?.variants?.firstOrNull { it.variant.id == selectedVariantId }
        ?: selectedModel?.variants?.firstOrNull()

    var selectedConditionId by remember(selectedVariant?.variant?.id) {
        mutableStateOf(selectedVariant?.conditions?.firstOrNull()?.condition?.id)
    }
    val selectedCondition = selectedVariant?.conditions?.firstOrNull { it.condition.id == selectedConditionId }
        ?: selectedVariant?.conditions?.firstOrNull()

    var askingPriceText by remember { mutableStateOf("") }
    val parsedAsking = Formatters.parseRupiahInput(askingPriceText)

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Cek Tawar Cepat",
                        style = MaterialTheme.typography.headlineLarge
                    )
                    Text(
                        text = "Masukkan harga penjual sekarang untuk cek langsung apakah masih masuk untung.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (models.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Calculate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Belum ada catatan harga patokan",
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Tambahkan minimal satu model HP di Buku Harga terlebih dahulu agar bisa membandingkan harga penjual.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "PILIH PATOKAN HP",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                models.forEach { m ->
                                    FilterChip(
                                        selected = m.model.id == selectedModel?.model?.id,
                                        onClick = {
                                            selectedModelId = m.model.id
                                            selectedVariantId = m.variants.firstOrNull()?.variant?.id
                                            selectedConditionId = m.variants.firstOrNull()?.conditions?.firstOrNull()?.condition?.id
                                        },
                                        label = { Text(m.model.modelName) }
                                    )
                                }
                            }

                            if (selectedModel != null) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    selectedModel.variants.forEach { v ->
                                        FilterChip(
                                            selected = v.variant.id == selectedVariant?.variant?.id,
                                            onClick = {
                                                selectedVariantId = v.variant.id
                                                selectedConditionId = v.conditions.firstOrNull()?.condition?.id
                                            },
                                            label = { Text(v.variant.label) }
                                        )
                                    }
                                }
                            }

                            if (selectedVariant != null) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    selectedVariant.conditions.forEach { c ->
                                        FilterChip(
                                            selected = c.condition.id == selectedCondition?.condition?.id,
                                            onClick = { selectedConditionId = c.condition.id },
                                            label = { Text(c.condition.label) }
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            OutlinedTextField(
                                value = askingPriceText,
                                onValueChange = { askingPriceText = it },
                                label = { Text("Harga ditawarkan penjual (Rp / jt / rb)") },
                                placeholder = { Text("Misal: 2,1jt atau 2100000") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quick_check_price_input")
                            )
                        }
                    }
                }

                if (selectedCondition != null) {
                    val stats = BukuHargaViewModel.computeConditionStats(
                        selectedCondition.condition,
                        selectedCondition.prices.map { it.type to it.amount }
                    )

                    item {
                        if (parsedAsking != null && parsedAsking > 0L) {
                            val (verdict, estProfit) = PriceCalculator.evaluateOffer(
                                offerPrice = parsedAsking,
                                stats = stats,
                                extraCost = selectedCondition.condition.extraCostAmount
                            )
                            val (title, subtitle, bg, fg, icon) = when (verdict) {
                                DealVerdict.STRONG_BUY -> Quintuple(
                                    "UNTUNG TINGGI — AMBIL",
                                    "Di bawah batas beli optimal (${Formatters.rupiah(stats.optimalBuyPrice)}).",
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.onPrimaryContainer,
                                    Icons.Outlined.CheckCircle
                                )
                                DealVerdict.FAIR_NEGOTIATE -> Quintuple(
                                    "HARGA WAJAR — NEGO TIPIS",
                                    "Masih di bawah harga pasar, coba tawar mendekati ${Formatters.rupiah(stats.optimalBuyPrice)}.",
                                    MaterialTheme.colorScheme.tertiaryContainer,
                                    MaterialTheme.colorScheme.onTertiaryContainer,
                                    Icons.Outlined.Handshake
                                )
                                DealVerdict.OVERPRICED -> Quintuple(
                                    "KEMAHALAN — SKIP",
                                    "Sudah menyamai/melewati harga pasar (${Formatters.rupiah(stats.marketPrice)}).",
                                    MaterialTheme.colorScheme.errorContainer,
                                    MaterialTheme.colorScheme.onErrorContainer,
                                    Icons.Outlined.DoNotDisturbOn
                                )
                                DealVerdict.NO_DATA -> Quintuple(
                                    "DATA BELUM CUKUP",
                                    "Catat minimal satu harga pasar untuk varian & kondisi ini.",
                                    MaterialTheme.colorScheme.surfaceVariant,
                                    MaterialTheme.colorScheme.onSurfaceVariant,
                                    Icons.Outlined.Calculate
                                )
                            }

                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                color = bg,
                                border = BorderStroke(1.5.dp, fg.copy(alpha = 0.25f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(icon, contentDescription = null, tint = fg)
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = fg
                                        )
                                    }
                                    if (estProfit != null) {
                                        Text(
                                            text = if (estProfit >= 0) {
                                                "Proyeksi Untung: ${Formatters.rupiahSigned(estProfit)}"
                                            } else {
                                                "Proyeksi Selisih: ${Formatters.rupiahSigned(estProfit)}"
                                            },
                                            style = PriceDisplayStyle,
                                            color = fg
                                        )
                                    }
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = fg.copy(alpha = 0.9f)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "POSISI HARGA DI RENTANG PASAR",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (stats.optimalBuyPrice != null && stats.marketPrice != null) {
                                    val barMin = (stats.minPrice ?: stats.optimalBuyPrice).coerceAtMost(stats.optimalBuyPrice)
                                    val barMax = (stats.maxPrice ?: stats.marketPrice).coerceAtLeast(stats.marketPrice)
                                    PriceGaugeBar(
                                        minValue = barMin,
                                        optimalValue = stats.optimalBuyPrice,
                                        marketValue = stats.marketPrice,
                                        maxValue = barMax,
                                        currentOffer = parsedAsking
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text("Beli Optimal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        Text(Formatters.rupiah(stats.optimalBuyPrice), style = PriceMediumStyle, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("Harga Pasar", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(Formatters.rupiah(stats.marketPrice), style = PriceMediumStyle, color = MaterialTheme.colorScheme.onSurface)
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

@Composable
private fun PriceGaugeBar(
    minValue: Long,
    optimalValue: Long,
    marketValue: Long,
    maxValue: Long,
    currentOffer: Long?
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val amberColor = MaterialTheme.colorScheme.tertiary
    val redColor = MaterialTheme.colorScheme.error
    val markerColor = MaterialTheme.colorScheme.onBackground

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
    ) {
        val low = (minValue.toDouble() * 0.9).coerceAtMost(optimalValue * 0.9)
        val high = (maxValue.toDouble() * 1.08).coerceAtLeast(marketValue * 1.1)
        val span = (high - low).coerceAtLeast(1.0)
        fun xOf(v: Long): Float = (((v - low) / span).coerceIn(0.0, 1.0) * size.width).toFloat()

        val barY = size.height / 2f - 6.dp.toPx()
        val barH = 12.dp.toPx()
        val optX = xOf(optimalValue)
        val mktX = xOf(marketValue).coerceAtLeast(optX + 4f)

        drawRoundRect(
            color = primaryColor.copy(alpha = 0.25f),
            topLeft = Offset(0f, barY),
            size = Size(optX.coerceAtLeast(8f), barH),
            cornerRadius = CornerRadius(6.dp.toPx())
        )
        drawRect(
            color = amberColor.copy(alpha = 0.3f),
            topLeft = Offset(optX, barY),
            size = Size((mktX - optX).coerceAtLeast(4f), barH)
        )
        drawRoundRect(
            color = redColor.copy(alpha = 0.25f),
            topLeft = Offset(mktX, barY),
            size = Size((size.width - mktX).coerceAtLeast(8f), barH),
            cornerRadius = CornerRadius(6.dp.toPx())
        )

        if (currentOffer != null && currentOffer > 0L) {
            val offerX = xOf(currentOffer)
            drawCircle(
                color = Color.White,
                radius = 9.dp.toPx(),
                center = Offset(offerX, size.height / 2f)
            )
            drawCircle(
                color = markerColor,
                radius = 6.dp.toPx(),
                center = Offset(offerX, size.height / 2f)
            )
        }
    }
}

private data class Quintuple<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)
