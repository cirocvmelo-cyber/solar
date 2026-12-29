package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.MeterReading
import com.example.data.model.UnitBill
import com.example.domain.DuplicateGuard
import com.example.domain.Formatters
import com.example.domain.GdiiCalculator
import com.example.ui.components.SolarCard
import com.example.ui.theme.SolarTheme
import com.example.ui.theme.tabular

@Composable
fun ImportBillEditor(
    unitTitle: String,
    bill: UnitBill,
    onUpdate: ((UnitBill) -> UnitBill) -> Unit
) {
    val metrics = GdiiCalculator.computeBillMetrics(bill)

    SolarCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(unitTitle, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Líquida calculada: ${Formatters.brl(metrics.netSavingsBrl)} (Bruta ${Formatters.brl(metrics.grossSavingsBrl)})",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = SolarTheme.colors.economyEmerald,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = bill.provisioned,
                    onCheckedChange = { checked -> onUpdate { it.copy(provisioned = checked) } }
                )
                Text(
                    text = "Fatura provisionada (aguardando PDF final)",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            if (bill.sourceFileName.isNotBlank() || bill.sourceFileHash.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PictureAsPdf,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        val hashTag = bill.sourceFileHash.take(8).takeIf { it.isNotBlank() }?.let { " · #$it" } ?: ""
                        Text(
                            text = "Origem: ${bill.sourceFileName.ifBlank { "PDF" }}$hashTag",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1
                        )
                    }
                }
            }

            // Invoice identification (duplicate control)
            Text("Identificação da Nota (controle de duplicidade)", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextFieldSmall(
                    label = "Nº Nota / Fatura",
                    value = bill.invoiceNumber,
                    onValueChange = { v -> onUpdate { it.copy(invoiceNumber = DuplicateGuard.normalizeInvoiceNumber(v)) } },
                    modifier = Modifier.weight(0.45f)
                )
                TextFieldSmall(
                    label = "Chave NF3-e (44 díg.)",
                    value = bill.invoiceAccessKey,
                    onValueChange = { v -> onUpdate { it.copy(invoiceAccessKey = DuplicateGuard.normalizeAccessKey(v)) } },
                    modifier = Modifier.weight(0.55f)
                )
            }

            // Reading dates
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextFieldSmall(
                    label = "Leit. anterior",
                    value = bill.previousReadingDate,
                    onValueChange = { v -> onUpdate { it.copy(previousReadingDate = v) } },
                    modifier = Modifier.weight(1f)
                )
                TextFieldSmall(
                    label = "Leit. atual",
                    value = bill.currentReadingDate,
                    onValueChange = { v -> onUpdate { it.copy(currentReadingDate = v) } },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextFieldSmall(
                    label = "Próxima leit.",
                    value = bill.nextReadingDate,
                    onValueChange = { v -> onUpdate { it.copy(nextReadingDate = v) } },
                    modifier = Modifier.weight(1f)
                )
                TextFieldSmall(
                    label = "Vencimento",
                    value = bill.dueDate,
                    onValueChange = { v -> onUpdate { it.copy(dueDate = v) } },
                    modifier = Modifier.weight(1f)
                )
            }

            // Meters (supports meter swap with multiple meters!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Medidores (${bill.meters.size})", style = MaterialTheme.typography.titleSmall)
                TextButton(
                    onClick = {
                        onUpdate {
                            it.copy(meters = it.meters + MeterReading(constant = 1.0))
                        }
                    },
                    modifier = Modifier.testTag("add_meter_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Adicionar medidor")
                }
            }

            bill.meters.forEachIndexed { idx, meter ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextFieldSmall(
                            label = "Nº Medidor",
                            value = meter.meterNumber,
                            onValueChange = { v ->
                                onUpdate { b ->
                                    b.copy(meters = b.meters.toMutableList().apply { set(idx, meter.copy(meterNumber = v)) })
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (bill.meters.size > 1) {
                            IconButton(
                                onClick = {
                                    onUpdate { b ->
                                        b.copy(meters = b.meters.toMutableList().apply { removeAt(idx) })
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_remove_meter),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NumberField(
                            label = "Anterior",
                            value = meter.previousReading,
                            decimals = 2,
                            onValueParsed = { v ->
                                onUpdate { b ->
                                    b.copy(meters = b.meters.toMutableList().apply { set(idx, meter.copy(previousReading = v)) })
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        NumberField(
                            label = "Atual",
                            value = meter.currentReading,
                            decimals = 2,
                            onValueParsed = { v ->
                                onUpdate { b ->
                                    b.copy(meters = b.meters.toMutableList().apply { set(idx, meter.copy(currentReading = v)) })
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        NumberField(
                            label = "Const.",
                            value = meter.constant,
                            decimals = 2,
                            onValueParsed = { v ->
                                onUpdate { b ->
                                    b.copy(meters = b.meters.toMutableList().apply { set(idx, meter.copy(constant = if (v <= 0) 1.0 else v)) })
                                }
                            },
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                }
            }

            // Energy values
            Text("Energia (kWh)", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(
                    label = "Consumo Rede",
                    value = bill.networkConsumptionKwh,
                    decimals = 2,
                    onValueParsed = { v -> onUpdate { it.copy(networkConsumptionKwh = v) } },
                    modifier = Modifier.weight(1f)
                )
                NumberField(
                    label = "Compensado CAT",
                    value = bill.compensatedKwh,
                    decimals = 2,
                    onValueParsed = { v -> onUpdate { it.copy(compensatedKwh = v) } },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(
                    label = "Residual fat.",
                    value = bill.residualBilledKwh,
                    decimals = 2,
                    onValueParsed = { v -> onUpdate { it.copy(residualBilledKwh = v) } },
                    modifier = Modifier.weight(1f)
                )
                NumberField(
                    label = if (bill.unitKey == com.example.data.model.UnitKey.CHA_GRANDE.name) "Reserva próx. ciclo" else "Saldo próx. ciclo",
                    value = bill.balanceNextCycleKwh,
                    decimals = 2,
                    onValueParsed = { v -> onUpdate { it.copy(balanceNextCycleKwh = v) } },
                    modifier = Modifier.weight(1f)
                )
            }
            if (bill.unitKey == com.example.data.model.UnitKey.CHA_GRANDE.name) {
                NumberField(
                    label = "Excedente pré-rateio MMGD (kWh na DANFE)",
                    value = bill.generatorSurplusBeforeRateioKwh,
                    decimals = 2,
                    onValueParsed = { v -> onUpdate { it.copy(generatorSurplusBeforeRateioKwh = v) } },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(
                        label = "SCEE Excedente (kWh)",
                        value = bill.sceeSurplusKwh,
                        decimals = 2,
                        onValueParsed = { v -> onUpdate { it.copy(sceeSurplusKwh = v) } },
                        modifier = Modifier.weight(1f)
                    )
                    NumberField(
                        label = "Créditos ant. (kWh)",
                        value = bill.creditsUsedKwh,
                        decimals = 2,
                        onValueParsed = { v -> onUpdate { it.copy(creditsUsedKwh = v) } },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            TextFieldSmall(
                label = "Expiração de créditos (MM/AAAA)",
                value = bill.creditExpirationMonth,
                onValueChange = { v -> onUpdate { it.copy(creditExpirationMonth = v) } },
                modifier = Modifier.fillMaxWidth()
            )

            // Tariffs & GDII
            Text("Tarifas com tributos & Fio B", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(
                    label = "TUSD unit. c/ trib.",
                    value = bill.tusdUnitPriceWithTax,
                    decimals = 8,
                    onValueParsed = { v -> onUpdate { it.copy(tusdUnitPriceWithTax = v) } },
                    modifier = Modifier.weight(1f)
                )
                NumberField(
                    label = "TE unit. c/ trib.",
                    value = bill.teUnitPriceWithTax,
                    decimals = 8,
                    onValueParsed = { v -> onUpdate { it.copy(teUnitPriceWithTax = v) } },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(
                    label = "TUSD GDII / Fio B (R$)",
                    value = bill.tusdGdiiValueBrl,
                    decimals = 2,
                    onValueParsed = { v -> onUpdate { it.copy(tusdGdiiValueBrl = v) } },
                    modifier = Modifier.weight(1f)
                )
                NumberField(
                    label = "Total Boleto (R$)",
                    value = bill.boletoTotalBrl,
                    decimals = 2,
                    onValueParsed = { v -> onUpdate { it.copy(boletoTotalBrl = v) } },
                    modifier = Modifier.weight(1f)
                )
            }

            // Extra items outside solar calc
            Text("Itens fora do cálculo solar (R$)", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(
                    label = "Ilum. Púb.",
                    value = bill.publicLightingBrl,
                    decimals = 2,
                    onValueParsed = { v -> onUpdate { it.copy(publicLightingBrl = v) } },
                    modifier = Modifier.weight(1f)
                )
                NumberField(
                    label = "ICMS-CDE",
                    value = bill.icmsCdeBrl,
                    decimals = 2,
                    onValueParsed = { v -> onUpdate { it.copy(icmsCdeBrl = v) } },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(
                    label = "Multa",
                    value = bill.penaltyBrl,
                    decimals = 2,
                    onValueParsed = { v -> onUpdate { it.copy(penaltyBrl = v) } },
                    modifier = Modifier.weight(1f)
                )
                NumberField(
                    label = "Juros",
                    value = bill.interestBrl,
                    decimals = 2,
                    onValueParsed = { v -> onUpdate { it.copy(interestBrl = v) } },
                    modifier = Modifier.weight(1f)
                )
                NumberField(
                    label = "Ajustes",
                    value = bill.otherAdjustmentsBrl,
                    decimals = 2,
                    onValueParsed = { v -> onUpdate { it.copy(otherAdjustmentsBrl = v) } },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

@Composable
private fun TextFieldSmall(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodySmall.tabular(),
        modifier = modifier
    )
}

@Composable
fun NumberField(
    label: String,
    value: Double,
    decimals: Int,
    onValueParsed: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    var text by remember(value) { mutableStateOf(Formatters.formatEditableNumber(value, decimals)) }
    OutlinedTextField(
        value = text,
        onValueChange = { next ->
            text = next
            onValueParsed(Formatters.parsePtBrDouble(next))
        },
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        textStyle = MaterialTheme.typography.bodySmall.tabular(),
        modifier = modifier
    )
}
