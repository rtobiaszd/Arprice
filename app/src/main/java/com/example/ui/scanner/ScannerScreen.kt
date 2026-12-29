package com.example.ui.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.model.BrlFormatter
import com.example.domain.model.CartItem
import com.example.domain.model.EvaluatedShelfItem
import com.example.domain.model.HudScanMode
import com.example.domain.model.ShelfVerdict
import com.example.domain.slm.LocalLabelParser
import com.example.ui.theme.AverageAmber
import com.example.ui.theme.AverageContainer
import com.example.ui.theme.AverageOnText
import com.example.ui.theme.BestValueContainer
import com.example.ui.theme.BestValueEmerald
import com.example.ui.theme.BestValueOnText
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.LightCanvas
import com.example.ui.theme.LightHairline
import com.example.ui.theme.LightSurface
import com.example.ui.theme.LightSurfaceElevated
import com.example.ui.theme.ScannerCyan
import com.example.ui.theme.ScannerCyanContainer
import com.example.ui.theme.ScannerCyanOnText
import com.example.ui.theme.TrapContainer
import com.example.ui.theme.TrapCrimson
import com.example.ui.theme.TrapOnText
import com.example.vision.PriceTagAnalyzer
import com.example.vision.StabilizedLabelResult
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import java.util.concurrent.Executors
import kotlin.math.roundToInt

@Composable
fun ScannerScreen(
    onOpenNfceWithUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ScannerViewModel = koinViewModel(),
    localLabelParser: LocalLabelParser = koinInject()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        if (granted) {
            viewModel.refreshGpsStore(forceRefresh = true)
        }
    }

    var showManualDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LightCanvas)
    ) {
        if (hasCameraPermission) {
            CameraHudViewport(
                scanMode = uiState.scanMode,
                localLabelParser = localLabelParser,
                onTagsReady = viewModel::onStabilizedLabels,
                onQrDetected = viewModel::onQrScanned,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CameraPermissionPrompt(
                onRequestCamera = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                onManualLabel = { showManualDialog = true },
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 72.dp)
            )
        }

        if (uiState.scanMode != HudScanMode.NFCE_QR) {
            ShelfOverlayLayer(
                items = uiState.visibleTags,
                onItemClick = viewModel::onTagTapped,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            QrReticleOverlay(modifier = Modifier.fillMaxSize())
        }

        // Clean Bright Frosted Top Pill
        TopHudPill(
            storeName = uiState.activeStoreName,
            storeCategory = uiState.storeStatus.category,
            isGoogleMapsMatched = uiState.storeStatus.isGoogleMapsMatched,
            isResolvingStore = uiState.storeStatus.isResolving,
            hasLocationPermission = hasLocationPermission,
            visibleCount = uiState.visibleTags.size,
            onRequestOrRefreshLocation = {
                if (!hasLocationPermission) {
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                } else {
                    viewModel.refreshGpsStore(forceRefresh = true)
                }
            },
            onManualTestClick = { showManualDialog = true },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        )

        // Bottom Floating Controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedVisibility(visible = uiState.statusBanner != null) {
                Surface(
                    color = LightSurface.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, LightHairline),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 520.dp)
                            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = uiState.statusBanner.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = viewModel::dismissBanner) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Fechar aviso",
                                tint = InkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = uiState.detectedQrUrl != null && uiState.scanMode == HudScanMode.NFCE_QR) {
                val qr = uiState.detectedQrUrl.orEmpty()
                Surface(
                    color = LightSurface.copy(alpha = 0.97f),
                    border = BorderStroke(1.5.dp, ScannerCyan),
                    shape = RoundedCornerShape(20.dp),
                    shadowElevation = 8.dp,
                    modifier = Modifier.widthIn(max = 520.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = ScannerCyanContainer,
                            shape = CircleShape,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.QrCodeScanner,
                                    contentDescription = null,
                                    tint = ScannerCyan
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "NFC-e Detectada",
                                style = MaterialTheme.typography.titleMedium,
                                color = InkPrimary
                            )
                            Text(
                                text = qr,
                                style = MaterialTheme.typography.labelSmall,
                                color = ScannerCyanOnText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = {
                                viewModel.clearDetectedQr()
                                onOpenNfceWithUrl(qr)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ScannerCyan,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("open_scanned_nfce_button")
                        ) {
                            Text("Importar")
                        }
                    }
                }
            }

            AnimatedVisibility(visible = uiState.scanMode == HudScanMode.QUICK_CART) {
                QuickCartPanel(
                    items = uiState.cartItems,
                    totalBrl = uiState.cartTotalBrl,
                    maxBudgetBrl = uiState.maxBudgetBrl,
                    isOverBudget = uiState.isOverBudget,
                    onIncrement = { viewModel.updateCartItemQuantity(it, +1) },
                    onDecrement = { viewModel.updateCartItemQuantity(it, -1) },
                    onClear = viewModel::clearCart,
                    modifier = Modifier.widthIn(max = 520.dp)
                )
            }

            FloatingModeSwitcher(
                currentMode = uiState.scanMode,
                cartCount = uiState.cartItems.sumOf { it.quantity },
                cartTotalBrl = uiState.cartTotalBrl,
                onModeSelected = viewModel::setScanMode,
                modifier = Modifier.widthIn(max = 520.dp)
            )
        }
    }

    val pendingTag = uiState.pendingConfirmationTag
    if (pendingTag != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissConfirmationDialog,
            containerColor = LightSurface,
            icon = {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = AverageAmber
                )
            },
            title = { Text("Confirmar Preço Atípico", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${pendingTag.parsed.productName} • ${
                            BrlFormatter.formatUnitPrice(
                                pendingTag.unitPriceResult.effectiveUnitPrice,
                                pendingTag.unitPriceResult.standardUnit
                            )
                        }",
                        style = MaterialTheme.typography.titleMedium,
                        color = AverageOnText
                    )
                    Text(
                        text = pendingTag.verdictReason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkPrimary
                    )
                    Text(
                        text = "Desvios acima de ±60% da mediana de 30 dias precisam de confirmação antes de entrar no histórico.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmOutlierTag,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AverageAmber,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_outlier_button")
                ) {
                    Text("Confirmar")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissConfirmationDialog) {
                    Text("Descartar", color = InkSecondary)
                }
            }
        )
    }

    if (showManualDialog) {
        ManualLabelInputDialog(
            onDismiss = { showManualDialog = false },
            onEvaluate = { text ->
                showManualDialog = false
                viewModel.evaluateManualLabel(text)
            }
        )
    }
}

@Composable
private fun CameraHudViewport(
    scanMode: HudScanMode,
    localLabelParser: LocalLabelParser,
    onTagsReady: (List<StabilizedLabelResult>) -> Unit,
    onQrDetected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    val analyzer = remember(localLabelParser) {
        PriceTagAnalyzer(
            localLabelParser = localLabelParser,
            onTagsReady = onTagsReady,
            onQrDetected = onQrDetected
        )
    }

    LaunchedEffect(scanMode) {
        analyzer.scanMode = scanMode
    }

    DisposableEffect(Unit) {
        onDispose {
            analyzer.close()
            analysisExecutor.shutdown()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val previewView = PreviewView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                scaleType = PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            }

            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener({
                runCatching {
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also {
                            it.setAnalyzer(analysisExecutor, analyzer)
                        }

                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageAnalysis
                    )
                }
            }, ContextCompat.getMainExecutor(ctx))

            previewView
        }
    )
}

@Composable
private fun ShelfOverlayLayer(
    items: List<EvaluatedShelfItem>,
    onItemClick: (EvaluatedShelfItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 10f), 0f)
            for (item in items) {
                val left = item.bounds.left * size.width
                val top = item.bounds.top * size.height
                val boxW = (item.bounds.width() * size.width).coerceAtLeast(110f)
                val boxH = (item.bounds.height() * size.height).coerceAtLeast(64f)

                val strokeColor = verdictVividColor(item.verdict)

                drawRoundRect(
                    color = strokeColor.copy(alpha = 0.14f),
                    topLeft = Offset(left, top),
                    size = Size(boxW, boxH),
                    cornerRadius = CornerRadius(20f, 20f)
                )

                drawRoundRect(
                    color = strokeColor,
                    topLeft = Offset(left, top),
                    size = Size(boxW, boxH),
                    cornerRadius = CornerRadius(20f, 20f),
                    style = Stroke(
                        width = if (item.verdict == ShelfVerdict.BEST_VALUE) 5f else 3.5f,
                        pathEffect = if (item.needsConfirmation) dashEffect else null
                    )
                )
            }
        }

        items.forEach { item ->
            val pillX = (item.bounds.left * widthPx).roundToInt()
                .coerceIn(20, (widthPx - 250).roundToInt().coerceAtLeast(20))
            val pillY = ((item.bounds.top * heightPx) - 120f).roundToInt()
                .coerceIn(110, (heightPx - 240).roundToInt().coerceAtLeast(110))

            val accent = verdictVividColor(item.verdict)
            val textAccent = verdictOnTextColor(item.verdict)
            val unitFormatted = BrlFormatter.formatUnitPrice(
                item.unitPriceResult.effectiveUnitPrice,
                item.unitPriceResult.standardUnit
            )
            val suffix = item.historicalDelta?.deltaLabel ?: item.verdictReason

            Surface(
                color = LightSurface.copy(alpha = 0.96f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, accent),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .offset { IntOffset(pillX, pillY) }
                    .defaultMinSize(minHeight = 48.dp)
                    .widthIn(max = 264.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onItemClick(item) }
                    .testTag("hud_pill_${item.trackingId}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = item.parsed.productName,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$unitFormatted • $suffix",
                            style = MaterialTheme.typography.labelMedium,
                            color = textAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.forbiddenHits.isNotEmpty()) {
                            Text(
                                text = "Contém ${item.forbiddenHits.joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TrapOnText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QrReticleOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val boxSize = size.minDimension * 0.58f
        val left = (size.width - boxSize) / 2f
        val top = (size.height - boxSize) / 2.2f
        val cornerLen = 44f
        val strokeWidth = 6f

        drawRoundRect(
            color = ScannerCyan.copy(alpha = 0.08f),
            topLeft = Offset(left, top),
            size = Size(boxSize, boxSize),
            cornerRadius = CornerRadius(24f, 24f)
        )
        val corners = listOf(
            Offset(left, top + cornerLen) to Offset(left, top),
            Offset(left, top) to Offset(left + cornerLen, top),
            Offset(left + boxSize - cornerLen, top) to Offset(left + boxSize, top),
            Offset(left + boxSize, top) to Offset(left + boxSize, top + cornerLen),
            Offset(left, top + boxSize - cornerLen) to Offset(left, top + boxSize),
            Offset(left, top + boxSize) to Offset(left + cornerLen, top + boxSize),
            Offset(left + boxSize - cornerLen, top + boxSize) to Offset(left + boxSize, top + boxSize),
            Offset(left + boxSize, top + boxSize - cornerLen) to Offset(left + boxSize, top + boxSize)
        )
        corners.forEach { (start, end) ->
            drawLine(
                color = ScannerCyan,
                start = start,
                end = end,
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun TopHudPill(
    storeName: String,
    storeCategory: String?,
    isGoogleMapsMatched: Boolean,
    isResolvingStore: Boolean,
    hasLocationPermission: Boolean,
    visibleCount: Int,
    onRequestOrRefreshLocation: () -> Unit,
    onManualTestClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dotColor = when {
        isGoogleMapsMatched -> BestValueEmerald
        hasLocationPermission -> ScannerCyan
        else -> AverageAmber
    }
    Surface(
        color = LightSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, LightHairline),
        shadowElevation = 4.dp,
        modifier = modifier.widthIn(max = 520.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = storeName,
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = when {
                    isGoogleMapsMatched && !storeCategory.isNullOrBlank() -> "Google Maps • $storeCategory"
                    isGoogleMapsMatched -> "Google Maps • GPS"
                    hasLocationPermission -> "GPS ativo • toque para identificar"
                    else -> "Ative o GPS para cruzar comércio"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isGoogleMapsMatched) BestValueOnText else InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (visibleCount > 0) {
                Surface(
                    color = BestValueContainer,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = "$visibleCount",
                        style = MaterialTheme.typography.labelMedium,
                        color = BestValueOnText,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            IconButton(
                onClick = onRequestOrRefreshLocation,
                modifier = Modifier.testTag("grant_location_button")
            ) {
                if (isResolvingStore) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = ScannerCyan,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (hasLocationPermission) Icons.Filled.MyLocation else Icons.Filled.LocationOn,
                        contentDescription = if (hasLocationPermission) {
                            "Atualizar comércio via GPS e Google Maps"
                        } else {
                            "Ativar GPS para cruzar comércio no Google Maps"
                        },
                        tint = if (isGoogleMapsMatched) BestValueEmerald else if (hasLocationPermission) ScannerCyan else AverageAmber,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            IconButton(
                onClick = onManualTestClick,
                modifier = Modifier.testTag("manual_label_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.EditNote,
                    contentDescription = "Avaliar etiqueta manualmente",
                    tint = ScannerCyan,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun FloatingModeSwitcher(
    currentMode: HudScanMode,
    cartCount: Int,
    cartTotalBrl: Double,
    onModeSelected: (HudScanMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = LightSurface.copy(alpha = 0.96f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, LightHairline),
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ModePillButton(
                selected = currentMode == HudScanMode.SHELF_HUD,
                label = "Prateleira",
                icon = Icons.Filled.CenterFocusStrong,
                selectedContainer = BestValueContainer,
                selectedContent = BestValueOnText,
                onClick = { onModeSelected(HudScanMode.SHELF_HUD) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("mode_shelf_button")
            )
            ModePillButton(
                selected = currentMode == HudScanMode.NFCE_QR,
                label = "QR NFC-e",
                icon = Icons.Filled.QrCodeScanner,
                selectedContainer = ScannerCyanContainer,
                selectedContent = ScannerCyanOnText,
                onClick = { onModeSelected(HudScanMode.NFCE_QR) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("mode_qr_button")
            )
            ModePillButton(
                selected = currentMode == HudScanMode.QUICK_CART,
                label = if (cartCount > 0) BrlFormatter.formatCurrency(cartTotalBrl) else "Carrinho",
                icon = Icons.Filled.ShoppingCart,
                selectedContainer = AverageContainer,
                selectedContent = AverageOnText,
                onClick = { onModeSelected(HudScanMode.QUICK_CART) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("mode_cart_button")
            )
        }
    }
}

@Composable
private fun ModePillButton(
    selected: Boolean,
    label: String,
    icon: ImageVector,
    selectedContainer: Color,
    selectedContent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(
        targetValue = if (selected) selectedContainer else Color.Transparent,
        label = "mode_pill_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) selectedContent else InkSecondary,
        label = "mode_pill_fg"
    )
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(17.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuickCartPanel(
    items: List<CartItem>,
    totalBrl: Double,
    maxBudgetBrl: Double,
    isOverBudget: Boolean,
    onIncrement: (String) -> Unit,
    onDecrement: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = LightSurface.copy(alpha = 0.97f),
        border = BorderStroke(1.dp, if (isOverBudget) TrapCrimson else LightHairline),
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = BrlFormatter.formatCurrency(totalBrl),
                        style = MaterialTheme.typography.titleLarge,
                        color = if (isOverBudget) TrapOnText else InkPrimary
                    )
                    Text(
                        text = "Limite ${BrlFormatter.formatCurrency(maxBudgetBrl)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkSecondary
                    )
                }
                if (items.isNotEmpty()) {
                    IconButton(onClick = onClear) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Limpar carrinho",
                            tint = InkSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            val progress = if (maxBudgetBrl > 0.0) (totalBrl / maxBudgetBrl).toFloat().coerceIn(0f, 1f) else 0f
            LinearProgressIndicator(
                progress = { progress },
                color = if (isOverBudget) TrapCrimson else BestValueEmerald,
                trackColor = LightSurfaceElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (items.isEmpty()) {
                Text(
                    text = "Toque nas etiquetas na tela para somar itens.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 176.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(items, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.productName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${BrlFormatter.formatCurrency(item.effectivePrice)} • ${item.unitPriceFormatted}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary
                                )
                            }
                            IconButton(onClick = { onDecrement(item.id) }) {
                                Icon(
                                    imageVector = Icons.Filled.Remove,
                                    contentDescription = "Diminuir quantidade",
                                    tint = InkPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = "${item.quantity}",
                                style = MaterialTheme.typography.labelLarge,
                                color = InkPrimary
                            )
                            IconButton(onClick = { onIncrement(item.id) }) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Aumentar quantidade",
                                    tint = BestValueOnText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = LightHairline)
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraPermissionPrompt(
    onRequestCamera: () -> Unit,
    onManualLabel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_radar_banner)
    } else {
        null
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = LightSurface),
            shape = RoundedCornerShape(26.dp),
            border = BorderStroke(1.dp, LightHairline),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.widthIn(max = 440.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AsyncImage(
                    model = R.drawable.img_radar_banner,
                    contentDescription = "Ilustração do visor HUD de gôndola",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(16.dp))
                )
                Text(
                    text = stringResource(R.string.camera_permission_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = InkPrimary
                )
                Text(
                    text = stringResource(R.string.camera_permission_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary
                )
                Button(
                    onClick = onRequestCamera,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BestValueEmerald,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp)
                        .testTag("grant_camera_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.camera_permission_cta))
                }
                TextButton(
                    onClick = onManualLabel,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Avaliar etiqueta por texto", color = ScannerCyanOnText)
                }
            }
        }
    }
}

@Composable
private fun ManualLabelInputDialog(
    onDismiss: () -> Unit,
    onEvaluate: (String) -> Unit
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LightSurface,
        title = { Text("Avaliar Etiqueta", color = InkPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Cole ou digite o texto da etiqueta da gôndola:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("Café Pilão 500g De R$ 21,90 Por R$ 16,50") },
                    singleLine = false,
                    minLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_label_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onEvaluate(text) },
                enabled = text.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BestValueEmerald,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("manual_label_submit")
            ) {
                Text("Processar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = InkSecondary)
            }
        }
    )
}

private fun verdictVividColor(verdict: ShelfVerdict): Color = when (verdict) {
    ShelfVerdict.BEST_VALUE -> BestValueEmerald
    ShelfVerdict.AVERAGE, ShelfVerdict.NEEDS_CONFIRMATION -> AverageAmber
    ShelfVerdict.TRAP_OR_EXPENSIVE -> TrapCrimson
}

private fun verdictOnTextColor(verdict: ShelfVerdict): Color = when (verdict) {
    ShelfVerdict.BEST_VALUE -> BestValueOnText
    ShelfVerdict.AVERAGE, ShelfVerdict.NEEDS_CONFIRMATION -> AverageOnText
    ShelfVerdict.TRAP_OR_EXPENSIVE -> TrapOnText
}
