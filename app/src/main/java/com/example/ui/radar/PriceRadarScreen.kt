package com.example.ui.radar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.dao.PriceRecordWithDetails
import com.example.domain.model.BrlFormatter
import com.example.domain.model.NormalizedUnit
import com.example.ui.theme.AverageContainer
import com.example.ui.theme.AverageOnText
import com.example.ui.theme.BestValueContainer
import com.example.ui.theme.BestValueEmerald
import com.example.ui.theme.BestValueOnText
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.LightHairline
import com.example.ui.theme.LightSurface
import com.example.ui.theme.LightSurfaceElevated
import com.example.ui.theme.ScannerCyan
import com.example.ui.theme.ScannerCyanContainer
import com.example.ui.theme.ScannerCyanOnText
import com.example.ui.theme.TrapContainer
import com.example.ui.theme.TrapOnText
import org.koin.androidx.compose.koinViewModel
import kotlin.math.roundToInt

@Composable
fun PriceRadarScreen(
    modifier: Modifier = Modifier,
    viewModel: RadarViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Radar de Preços",
                        style = MaterialTheme.typography.headlineSmall,
                        color = InkPrimary
                    )
                    Text(
                        text = "${uiState.products.size} produto(s) • ${uiState.stores.size} mercado(s)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSecondary
                    )
                }

                FilledTonalButton(
                    onClick = viewModel::triggerSyncNow,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = ScannerCyanContainer,
                        contentColor = ScannerCyanOnText
                    ),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("sync_now_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudSync,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("${uiState.pendingSyncCount}")
                }
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = LightSurface,
                border = BorderStroke(1.dp, LightHairline),
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextField(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::onSearchQueryChanged,
                    placeholder = { Text(stringResource(R.string.radar_search_hint), color = InkSecondary) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = ScannerCyan
                        )
                    },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = InkPrimary,
                        unfocusedTextColor = InkPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("radar_search_input")
                )
            }

            if (uiState.stores.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(uiState.stores, key = { it.id }) { store ->
                        Surface(
                            color = if (store.isAutoMatched) BestValueContainer else LightSurface,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(
                                1.dp,
                                if (store.isAutoMatched) BestValueEmerald.copy(alpha = 0.4f) else LightHairline
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Storefront,
                                    contentDescription = null,
                                    tint = if (store.isAutoMatched) BestValueOnText else InkSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = store.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (store.isAutoMatched) BestValueOnText else InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (store.isAutoMatched) {
                                    Text(
                                        text = "Maps",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BestValueEmerald
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.products.isEmpty()) {
                RadarEmptyState(modifier = Modifier.fillMaxWidth())
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    uiState.selectedProduct?.let { selected ->
                        item(key = "chart_card_${selected.productId}") {
                            SelectedProductChartCard(selected = selected)
                        }
                    }

                    items(uiState.products, key = { it.productId }) { product ->
                        ProductRadarCard(
                            product = product,
                            isSelected = uiState.selectedProduct?.productId == product.productId,
                            onClick = { viewModel.selectProduct(product.productId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedProductChartCard(selected: ProductSummary) {
    val unit = NormalizedUnit.fromRaw(selected.standardUnit)
    val byStore = selected.history
        .groupBy { it.storeId }
        .mapValues { (_, list) -> list.maxByOrNull { it.timestamp } }
        .values
        .filterNotNull()
        .sortedBy { it.unitPrice }

    Card(
        colors = CardDefaults.cardColors(containerColor = LightSurface),
        border = BorderStroke(1.dp, LightHairline),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selected.productName,
                        style = MaterialTheme.typography.titleLarge,
                        color = InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = selected.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = ScannerCyanOnText
                    )
                }
                Surface(
                    color = BestValueContainer,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = BrlFormatter.formatUnitPrice(selected.latestUnitPrice, unit),
                        style = MaterialTheme.typography.labelLarge,
                        color = BestValueOnText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            PriceHistoryLineChart(
                records = selected.history,
                unit = unit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(128.dp)
            )

            if (byStore.isNotEmpty()) {
                HorizontalDivider(thickness = 0.5.dp, color = LightHairline)
                Text(
                    text = "Comércios vinculados",
                    style = MaterialTheme.typography.labelMedium,
                    color = InkSecondary
                )
                byStore.forEachIndexed { idx, rec ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Storefront,
                                contentDescription = null,
                                tint = if (idx == 0) BestValueEmerald else InkSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = rec.storeName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (rec.storeIsAutoMatched) {
                                        Surface(
                                            color = BestValueContainer,
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(
                                                text = "Maps",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = BestValueOnText,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                if (!rec.storeAddress.isNullOrBlank()) {
                                    Text(
                                        text = rec.storeAddress,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${BrlFormatter.formatUnitPrice(rec.unitPrice, unit)} • ${
                                BrlFormatter.formatShortDate(rec.timestamp)
                            }",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (idx == 0) BestValueOnText else InkSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PriceHistoryLineChart(
    records: List<PriceRecordWithDetails>,
    unit: NormalizedUnit,
    modifier: Modifier = Modifier
) {
    val points = records.takeLast(14).map { it.unitPrice }
    val minVal = points.minOrNull() ?: 0.0
    val maxVal = points.maxOrNull() ?: 0.0

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val pad = 12f
                val w = (size.width - pad * 2).coerceAtLeast(1f)
                val h = (size.height - pad * 2).coerceAtLeast(1f)

                for (i in 0..2) {
                    val y = pad + (h / 2f) * i
                    drawLine(
                        color = LightHairline,
                        start = Offset(pad, y),
                        end = Offset(pad + w, y),
                        strokeWidth = 1.5f
                    )
                }

                if (points.size == 1) {
                    drawCircle(
                        color = BestValueEmerald,
                        radius = 8f,
                        center = Offset(size.width / 2f, size.height / 2f)
                    )
                } else if (points.size >= 2) {
                    val range = (maxVal - minVal).takeIf { it > 0.001 } ?: 1.0
                    val stepX = w / (points.size - 1).toFloat()
                    val linePath = Path()
                    val fillPath = Path()
                    points.forEachIndexed { index, value ->
                        val x = pad + index * stepX
                        val normY = ((value - minVal) / range).toFloat()
                        val y = pad + h - (normY * h)
                        if (index == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, pad + h)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                        if (index == points.lastIndex) {
                            fillPath.lineTo(x, pad + h)
                            fillPath.close()
                        }
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(ScannerCyan.copy(alpha = 0.24f), Color.Transparent),
                            startY = pad,
                            endY = pad + h
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = ScannerCyan,
                        style = Stroke(width = 5f, cap = StrokeCap.Round)
                    )
                    points.forEachIndexed { index, value ->
                        val x = pad + index * stepX
                        val normY = ((value - minVal) / range).toFloat()
                        val y = pad + h - (normY * h)
                        drawCircle(
                            color = if (value <= minVal + 0.01) BestValueEmerald else ScannerCyan,
                            radius = 7f,
                            center = Offset(x, y)
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Mín ${BrlFormatter.formatUnitPrice(minVal, unit)}",
                style = MaterialTheme.typography.labelSmall,
                color = BestValueOnText
            )
            Text(
                text = "Máx ${BrlFormatter.formatUnitPrice(maxVal, unit)}",
                style = MaterialTheme.typography.labelSmall,
                color = InkSecondary
            )
        }
    }
}

@Composable
private fun ProductRadarCard(
    product: ProductSummary,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val unit = NormalizedUnit.fromRaw(product.standardUnit)
    val (badgeBg, badgeFg) = when {
        product.deltaPercent == null -> ScannerCyanContainer to ScannerCyanOnText
        product.deltaPercent <= -1.0 -> BestValueContainer to BestValueOnText
        product.deltaPercent >= 5.0 -> TrapContainer to TrapOnText
        else -> AverageContainer to AverageOnText
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) LightSurfaceElevated else LightSurface
        ),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) BestValueEmerald else LightHairline
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 2.dp else 0.dp),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("radar_product_${product.productId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = product.productName,
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${product.latestStoreName} • ${BrlFormatter.formatCurrency(product.latestPrice)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = BrlFormatter.formatUnitPrice(product.latestUnitPrice, unit),
                    style = MaterialTheme.typography.labelLarge,
                    color = InkPrimary
                )
                val deltaText = product.deltaPercent?.let { d ->
                    val sign = if (d >= 0) "+" else ""
                    "$sign${d.roundToInt()}%"
                } ?: "${product.history.size} reg."
                Surface(
                    color = badgeBg,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = deltaText,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RadarEmptyState(modifier: Modifier = Modifier) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_radar_banner)
    } else {
        null
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = LightSurface),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, LightHairline),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AsyncImage(
                model = R.drawable.img_radar_banner,
                contentDescription = "Radar de preços vazio",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp))
            )
            Text(
                text = stringResource(R.string.radar_empty_title),
                style = MaterialTheme.typography.titleLarge,
                color = InkPrimary
            )
            Text(
                text = stringResource(R.string.radar_empty_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary
            )
        }
    }
}
