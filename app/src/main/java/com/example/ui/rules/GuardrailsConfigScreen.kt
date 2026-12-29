package com.example.ui.rules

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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.BrlFormatter
import com.example.ui.theme.BestValueContainer
import com.example.ui.theme.BestValueEmerald
import com.example.ui.theme.DarkTextPrimary
import com.example.ui.theme.DarkTextSecondary
import com.example.ui.theme.HudHairline
import com.example.ui.theme.HudObsidian
import com.example.ui.theme.HudSlateElevated
import com.example.ui.theme.HudSlateSurface
import com.example.ui.theme.ScannerCyan
import com.example.ui.theme.TrapContainer
import com.example.ui.theme.TrapCrimson
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GuardrailsConfigScreen(
    modifier: Modifier = Modifier,
    viewModel: RulesViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val config = uiState.config

    var storeDraft by remember(config.activeStoreName) { mutableStateOf(config.activeStoreName) }
    var keywordDraft by remember { mutableStateOf("") }
    var showPayloadPreview by remember { mutableStateOf(false) }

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
                color = DarkTextPrimary
            )

            // Active Store Section
            Card(
                colors = CardDefaults.cardColors(containerColor = HudSlateSurface),
                border = BorderStroke(0.5.dp, HudHairline),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Estabelecimento",
                        style = MaterialTheme.typography.titleMedium,
                        color = DarkTextPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextField(
                            value = storeDraft,
                            onValueChange = { storeDraft = it },
                            singleLine = true,
                            placeholder = { Text("Nome do mercado", color = DarkTextSecondary) },
                            shape = RoundedCornerShape(14.dp),
                            colors = cleanFieldColors(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("store_name_input")
                        )
                        FilledTonalButton(
                            onClick = { viewModel.setActiveStoreName(storeDraft) },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = BestValueContainer,
                                contentColor = BestValueEmerald
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Salvar")
                        }
                    }
                }
            }

            // Max Budget Section
            Card(
                colors = CardDefaults.cardColors(containerColor = HudSlateSurface),
                border = BorderStroke(0.5.dp, HudHairline),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Orçamento da Compra",
                        style = MaterialTheme.typography.titleMedium,
                        color = DarkTextPrimary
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
                            inactiveTrackColor = HudSlateElevated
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
                                    selectedLabelColor = BestValueEmerald
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = HudHairline
                                ),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            )
                        }
                    }
                }
            }

            // Forbidden Keywords Section
            Card(
                colors = CardDefaults.cardColors(containerColor = HudSlateSurface),
                border = BorderStroke(0.5.dp, HudHairline),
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
                            color = DarkTextPrimary
                        )
                        Text(
                            text = "Destaca no visor quando houver estes termos.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = DarkTextSecondary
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
                            placeholder = { Text("Ex.: lactose, soja, sódio", color = DarkTextSecondary) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = cleanFieldColors(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("keyword_input")
                        )
                        FilledTonalButton(
                            onClick = {
                                viewModel.addForbiddenKeyword(keywordDraft)
                                keywordDraft = ""
                            },
                            enabled = keywordDraft.isNotBlank(),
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
                                    selectedLabelColor = TrapCrimson
                                ),
                                border = null,
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Remover $kw",
                                        tint = TrapCrimson,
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
                colors = CardDefaults.cardColors(containerColor = HudSlateSurface),
                border = BorderStroke(0.5.dp, HudHairline),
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
                                color = DarkTextPrimary
                            )
                            Text(
                                text = "Envia apenas preços validados e geohash (~150m).",
                                style = MaterialTheme.typography.bodyMedium,
                                color = DarkTextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = config.anonymousSyncEnabled,
                            onCheckedChange = viewModel::setAnonymousSyncEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = HudObsidian,
                                checkedTrackColor = BestValueEmerald
                            ),
                            modifier = Modifier.testTag("anonymous_sync_switch")
                        )
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = HudHairline)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${uiState.pendingSyncCount} na fila",
                            style = MaterialTheme.typography.labelMedium,
                            color = ScannerCyan
                        )
                        FilledTonalButton(
                            onClick = viewModel::syncNow,
                            enabled = config.anonymousSyncEnabled && uiState.pendingSyncCount > 0,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = HudSlateElevated,
                                contentColor = ScannerCyan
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
                                color = DarkTextSecondary
                            )
                        }
                        AnimatedVisibility(visible = showPayloadPreview) {
                            Surface(
                                color = HudSlateElevated,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = config.lastSyncPayloadJson.take(900),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BestValueEmerald,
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
private fun cleanFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = HudSlateElevated,
    unfocusedContainerColor = HudSlateElevated,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    focusedTextColor = DarkTextPrimary,
    unfocusedTextColor = DarkTextPrimary
)
