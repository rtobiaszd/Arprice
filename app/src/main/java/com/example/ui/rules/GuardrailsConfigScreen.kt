package com.example.ui.rules

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.BrlFormatter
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
import com.example.ui.theme.TrapCrimson
import com.example.ui.theme.TrapOnText
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GuardrailsConfigScreen(
    modifier: Modifier = Modifier,
    viewModel: RulesViewModel = koinViewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val config = uiState.config
    val storeStatus = uiState.storeStatus

    var storeDraft by remember(config.activeStoreName) { mutableStateOf(config.activeStoreName) }
    var keywordDraft by remember { mutableStateOf("") }
    var showPayloadPreview by remember { mutableStateOf(false) }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.detectStoreFromGps()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = stringResource(R.string.rules_title),
                style = MaterialTheme.typography.headlineSmall,
                color = InkPrimary
            )

            // Active Store Section
            Card(
                colors = CardDefaults.cardColors(containerColor = LightSurface),
                border = BorderStroke(1.dp, LightHairline),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Estabelecimento (GPS + Google Maps)",
                        style = MaterialTheme.typography.titleMedium,
                        color = InkPrimary
                    )
                    Surface(
                        color = if (storeStatus.isGoogleMapsMatched) BestValueContainer else LightSurfaceElevated,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = storeStatus.statusMessage,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (storeStatus.isGoogleMapsMatched) BestValueOnText else InkPrimary
                            )
                            if (!storeStatus.address.isNullOrBlank()) {
                                Text(
                                    text = storeStatus.address,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextField(
                            value = storeDraft,
                            onValueChange = { storeDraft = it },
                            singleLine = true,
                            placeholder = { Text("Nome do mercado", color = InkSecondary) },
                            shape = RoundedCornerShape(14.dp),
                            colors = lightCleanFieldColors(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("store_name_input")
                        )
                        Button(
                            onClick = { viewModel.setActiveStoreName(storeDraft) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BestValueEmerald,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Salvar")
                        }
                    }
                    FilledTonalButton(
                        onClick = {
                            val hasPerm = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            ) == PackageManager.PERMISSION_GRANTED ||
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                ) == PackageManager.PERMISSION_GRANTED
                            if (hasPerm) {
                                viewModel.detectStoreFromGps()
                            } else {
                                locationLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        },
                        enabled = !storeStatus.isResolving,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = ScannerCyanContainer,
                            contentColor = ScannerCyanOnText
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("detect_gps_store_button")
                    ) {
                        if (storeStatus.isResolving) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = ScannerCyanOnText,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.MyLocation,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Detectar comércio via GPS + Google Maps")
                    }
                }
            }

            // Max Budget Section
            Card(
                colors = CardDefaults.cardColors(containerColor = LightSurface),
                border = BorderStroke(1.dp, LightHairline),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Orçamento da Compra",
                        style = MaterialTheme.typography.titleMedium,
                        color = InkPrimary
                    )
                    Text(
                        text = BrlFormatter.formatCurrency(config.maxBudgetBrl),
                        style = MaterialTheme.typography.displaySmall,
                        color = BestValueEmerald
                    )

                    Slider(
                        value = config.maxBudgetBrl.toFloat().coerceIn(50f, 1500f),
                        onValueChange = { value ->
                            val rounded = (value / 10f).toInt() * 10.0
                            viewModel.updateMaxBudget(rounded)
                        },
                        valueRange = 50f..1500f,
                        colors = SliderDefaults.colors(
                            thumbColor = BestValueEmerald,
                            activeTrackColor = BestValueEmerald,
                            inactiveTrackColor = LightSurfaceElevated
                        ),
                        modifier = Modifier.testTag("budget_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(150.0, 350.0, 600.0, 1000.0).forEach { preset ->
                            val isSelected = kotlin.math.abs(config.maxBudgetBrl - preset) < 1.0
                            FilterChip(
                                selected = isSelected,
                                onClick = { viewModel.updateMaxBudget(preset) },
                                label = { Text("R$ ${preset.toInt()}") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BestValueContainer,
                                    selectedLabelColor = BestValueOnText,
                                    containerColor = LightSurfaceElevated,
                                    labelColor = InkSecondary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = LightHairline,
                                    selectedBorderColor = BestValueEmerald
                                ),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            )
                        }
                    }
                }
            }

            // Forbidden Keywords Section
            Card(
                colors = CardDefaults.cardColors(containerColor = LightSurface),
                border = BorderStroke(1.dp, LightHairline),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Alertas na Etiqueta",
                            style = MaterialTheme.typography.titleMedium,
                            color = InkPrimary
                        )
                        Text(
                            text = "Destaca no visor quando houver estes termos.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextField(
                            value = keywordDraft,
                            onValueChange = { keywordDraft = it },
                            placeholder = { Text("Ex.: lactose, soja, sódio", color = InkSecondary) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = lightCleanFieldColors(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("keyword_input")
                        )
                        Button(
                            onClick = {
                                viewModel.addForbiddenKeyword(keywordDraft)
                                keywordDraft = ""
                            },
                            enabled = keywordDraft.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ScannerCyan,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("add_keyword_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Adicionar palavra proibida",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        config.forbiddenKeywords.forEach { kw ->
                            InputChip(
                                selected = true,
                                onClick = { viewModel.removeForbiddenKeyword(kw) },
                                label = { Text(kw) },
                                colors = InputChipDefaults.inputChipColors(
                                    selectedContainerColor = TrapContainer,
                                    selectedLabelColor = TrapOnText
                                ),
                                border = InputChipDefaults.inputChipBorder(
                                    enabled = true,
                                    selected = true,
                                    selectedBorderColor = TrapCrimson.copy(alpha = 0.35f)
                                ),
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Remover $kw",
                                        tint = TrapOnText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            )
                        }
                    }
                }
            }

            // Anonymous Collaborative Sync Section
            Card(
                colors = CardDefaults.cardColors(containerColor = LightSurface),
                border = BorderStroke(1.dp, LightHairline),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Colaboração Anônima",
                                style = MaterialTheme.typography.titleMedium,
                                color = InkPrimary
                            )
                            Text(
                                text = "Envia apenas preços validados e geohash (~150m).",
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = config.anonymousSyncEnabled,
                            onCheckedChange = viewModel::setAnonymousSyncEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = BestValueEmerald
                            ),
                            modifier = Modifier.testTag("anonymous_sync_switch")
                        )
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = LightHairline)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${uiState.pendingSyncCount} na fila",
                            style = MaterialTheme.typography.labelMedium,
                            color = ScannerCyanOnText
                        )
                        FilledTonalButton(
                            onClick = viewModel::syncNow,
                            enabled = config.anonymousSyncEnabled && uiState.pendingSyncCount > 0,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = ScannerCyanContainer,
                                contentColor = ScannerCyanOnText
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("rules_sync_now_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudUpload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sincronizar")
                        }
                    }

                    if (config.lastSyncPayloadJson.isNotBlank()) {
                        TextButton(
                            onClick = { showPayloadPreview = !showPayloadPreview },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(
                                text = if (showPayloadPreview) "Ocultar JSON enviado" else "Ver último lote JSON",
                                color = InkSecondary
                            )
                        }
                        AnimatedVisibility(visible = showPayloadPreview) {
                            Surface(
                                color = LightSurfaceElevated,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = config.lastSyncPayloadJson.take(900),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BestValueOnText,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun lightCleanFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = LightSurfaceElevated,
    unfocusedContainerColor = LightSurfaceElevated,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    focusedTextColor = InkPrimary,
    unfocusedTextColor = InkPrimary
)
