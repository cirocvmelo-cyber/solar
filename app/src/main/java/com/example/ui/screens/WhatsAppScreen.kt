package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.export.ReportExporter
import com.example.domain.WhatsAppMessageBuilder
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.SectionHeader
import com.example.ui.components.SolarCard
import com.example.ui.theme.SolarTheme
import com.example.ui.viewmodel.SolarUiState

@Composable
fun WhatsAppScreen(
    state: SolarUiState.Ready,
    onSelectCycle: (String) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val selected = state.selectedSummary
    val summaries = state.summariesDesc
    val currentIdx = summaries.indexOfFirst { it.cycle.sortKey == selected?.cycle?.sortKey }

    val message = remember(selected, state.workspace, state.amortization) {
        selected?.let {
            WhatsAppMessageBuilder.buildClosingMessage(it, state.workspace, state.amortization)
        }.orEmpty()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Resumo WhatsApp",
                subtitle = "Mensagem pronta com negritos (*...*) e emojis no padrão de fechamento"
            )
        }

        if (selected == null) {
            item {
                SolarCard {
                    Text(
                        text = "Nenhum mês disponível ainda. Lance ou restaure 12/2026 para gerar o fechamento.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
            return@LazyColumn
        }

        item {
            MonthSelectorBar(
                referenceMonth = selected.cycle.referenceMonth,
                status = selected.cycle.statusEnum(),
                canGoOlder = currentIdx in 0 until summaries.lastIndex,
                canGoNewer = currentIdx > 0,
                onOlder = {
                    if (currentIdx in 0 until summaries.lastIndex) {
                        onSelectCycle(summaries[currentIdx + 1].cycle.sortKey)
                    }
                },
                onNewer = {
                    if (currentIdx > 0) {
                        onSelectCycle(summaries[currentIdx - 1].cycle.sortKey)
                    }
                }
            )
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("Fechamento SolarControl", message))
                        onNotify("Mensagem copiada para a área de transferência!")
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("copy_whatsapp_button")
                ) {
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = stringResource(R.string.cd_copy_whatsapp),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Copiar")
                }
                Button(
                    onClick = { ReportExporter.openWhatsApp(context, message) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SolarTheme.colors.whatsappGreen,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(50.dp)
                        .testTag("open_whatsapp_button")
                ) {
                    Icon(
                        Icons.Rounded.Chat,
                        contentDescription = stringResource(R.string.cd_open_whatsapp),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Abrir WhatsApp")
                }
            }
        }

        item {
            SolarCard(containerColor = SolarTheme.colors.economyEmeraldContainer.copy(alpha = 0.35f)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.SansSerif),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        item {
            OutlinedButton(
                onClick = { ReportExporter.shareText(context, message, "Compartilhar fechamento") },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("share_whatsapp_text_button")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Compartilhar em outro aplicativo")
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
