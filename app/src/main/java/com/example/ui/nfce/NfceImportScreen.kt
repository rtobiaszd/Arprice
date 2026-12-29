package com.example.ui.nfce

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.BrlFormatter
import com.example.domain.model.NormalizedUnit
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

@Composable
fun NfceImportScreen(
    initialUrl: String?,
    onOpenQrCamera: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NfceViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(initialUrl) {
        viewModel.setInitialInputIfEmpty(initialUrl)
    }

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

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.nfce_scan_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = DarkTextPrimary
                )
                Text(
                    text = "Escaneie o QR Code da nota ou cole a URL da SEFAZ / XML.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = DarkTextSecondary
                )
            }

            TextField(
                value = uiState.inputText,
                onValueChange = viewModel::onInputChanged,
                placeholder = { Text(stringResource(R.string.nfce_manual_hint), color = DarkTextSecondary) },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(18.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = HudSlateSurface,
                    unfocusedContainerColor = HudSlateSurface,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = DarkTextPrimary,
                    unfocusedTextColor = DarkTextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("nfce_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onOpenQrCamera,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = HudSlateElevated,
                        contentColor = DarkTextPrimary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("nfce_open_qr_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.QrCodeScanner,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ler QR")
                }

                Button(
                    onClick = { viewModel.parseInput() },
                    enabled = !uiState.isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ScannerCyan,
                        contentColor = HudObsidian
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("nfce_parse_button")
                ) {
                    if (uiState.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = HudObsidian
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.ReceiptLong,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Extrair Itens")
                    }
                }
            }

            uiState.errorMessage?.let { err ->
                Surface(
                    color = TrapContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TrapCrimson,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            uiState.importedCount?.let { count ->
                Surface(
                    color = BestValueContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = BestValueEmerald
                        )
                        Text(
                            text = "$count item(ns) salvos no histórico local.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = BestValueEmerald
                        )
                    }
                }
            }

            uiState.parsedReceipt?.let { receipt ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = HudSlateSurface),
                    border = BorderStroke(0.5.dp, HudHairline),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = receipt.storeName ?: "Nota Fiscal",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DarkTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${receipt.items.size} itens • ${BrlFormatter.formatCurrency(receipt.totalAmount)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ScannerCyan
                                )
                            }
                            Button(
                                onClick = viewModel::saveAllToHistory,
                                enabled = receipt.items.isNotEmpty() && !uiState.isLoading,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BestValueEmerald,
                                    contentColor = HudObsidian
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("nfce_save_all_button")
                            ) {
                                Text("Salvar Tudo")
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(thickness = 0.5.dp, color = HudHairline)

                        LazyColumn(
                            contentPadding = PaddingValues(top = 6.dp, bottom = 4.dp)
                        ) {
                            itemsIndexed(receipt.items) { index, item ->
                                val unit = NormalizedUnit.fromRaw(item.unit)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = DarkTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.quantity} ${item.unit} • ${BrlFormatter.formatUnitPrice(item.unitPrice, unit)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = DarkTextSecondary
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = BrlFormatter.formatCurrency(item.totalPrice),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = BestValueEmerald
                                    )
                                }
                                if (index < receipt.items.lastIndex) {
                                    HorizontalDivider(thickness = 0.5.dp, color = HudHairline)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
