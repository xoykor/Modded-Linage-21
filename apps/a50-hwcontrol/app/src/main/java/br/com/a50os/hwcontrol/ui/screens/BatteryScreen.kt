package br.com.a50os.hwcontrol.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.a50os.hwcontrol.model.BatteryFlowState
import br.com.a50os.hwcontrol.model.BatteryTelemetry
import br.com.a50os.hwcontrol.model.HwControlUiState
import br.com.a50os.hwcontrol.ui.theme.AccentAmber
import br.com.a50os.hwcontrol.ui.theme.AccentCoral
import br.com.a50os.hwcontrol.ui.theme.AccentCyan
import br.com.a50os.hwcontrol.ui.theme.AccentEmerald
import br.com.a50os.hwcontrol.ui.theme.CardDark
import br.com.a50os.hwcontrol.ui.theme.CardElevated
import br.com.a50os.hwcontrol.ui.theme.TextPrimary
import br.com.a50os.hwcontrol.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

@Composable
fun BatteryScreen(
    state: HwControlUiState,
    onToggleChargeLimit: (Boolean) -> Unit
) {
    val bat = state.battery
    val isEntering = bat.currentNowMa >= 0f
    val flowColor = when {
        bat.flowState == BatteryFlowState.FULL -> AccentCyan
        isEntering -> AccentEmerald
        else -> AccentCoral
    }
    val flowHeadline = when {
        bat.flowState == BatteryFlowState.FULL && bat.currentNowMa >= 0f -> "Carga Completa (manutenção)"
        isEntering -> "Entrando na bateria"
        else -> "Drenando da bateria"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Card principal: Fluxo de Energia em Tempo Real (mA e Watts)
        Card(
            colors = CardDefaults.cardColors(containerColor = CardDark),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = flowHeadline,
                            style = MaterialTheme.typography.titleSmall,
                            color = flowColor,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${bat.statusText} • ${bat.chargeSourceText}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Text(
                        text = "${bat.levelPercent}%",
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        val sign = if (bat.currentNowMa >= 0f) "+" else ""
                        Text(
                            text = String.format(Locale.US, "%s%.0f mA", sign, bat.currentNowMa),
                            fontSize = 34.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = flowColor
                        )
                        val avgSign = if (bat.currentAvgMa >= 0f) "+" else ""
                        Text(
                            text = String.format(Locale.US, "Média: %s%.0f mA", avgSign, bat.currentAvgMa),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        val wSign = if (bat.powerWatts >= 0f) "+" else ""
                        Text(
                            text = String.format(Locale.US, "%s%.2f W", wSign, bat.powerWatts),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = String.format(Locale.US, "%.3f V • %.1f °C", bat.voltageVolts, bat.temperatureCelsius),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Grafico em tempo real (ultimos 60 segundos)
                Text(
                    text = "Fluxo de corrente (últimos 60s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                CurrentHistoryChart(
                    samples = bat.currentHistoryMa,
                    lineColor = flowColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                )
            }
        }

        // Card de Saude da Bateria
        BatteryHealthCard(bat = bat)

        // Card de Protecao de Carga (store_mode Samsung)
        Card(
            colors = CardDefaults.cardColors(containerColor = CardDark),
            shape = RoundedCornerShape(18.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Proteção de Bateria (Modo Loja / Limite)",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "Limita a carga via driver Samsung (store_mode) para reduzir desgaste químico quando conectado na tomada.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = bat.chargeLimitEnabled,
                    onCheckedChange = onToggleChargeLimit,
                    enabled = state.accessMode.canWrite
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun BatteryHealthCard(bat: BatteryTelemetry) {
    val healthPct = bat.healthPercent
    val healthColor = when {
        healthPct == null -> AccentCyan
        healthPct >= 85 -> AccentEmerald
        healthPct >= 75 -> AccentAmber
        else -> AccentCoral
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Saúde da Bateria",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Estado reportado: ${bat.healthText} (${bat.technology})",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Text(
                    text = healthPct?.let { "$it%" } ?: "—",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = healthColor
                )
            }

            if (healthPct != null) {
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { (healthPct / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = healthColor,
                    trackColor = CardElevated
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            MetricRow("Capacidade nominal (EB-BA505)", "${bat.designCapacityMah} mAh")
            MetricRow(
                "Carga armazenada agora",
                if (bat.currentChargeMah > 0) "${bat.currentChargeMah} mAh" else "Indisponível"
            )
            MetricRow(
                "Capacidade real estimada (100%)",
                bat.estimatedFullCapacityMah?.let { "$it mAh" } ?: "Carregue >20% para estimar"
            )
            MetricRow(
                "ASOC do Fuel Gauge (Samsung)",
                bat.asocPercent?.let { "$it%" } ?: "Requer HAL/Root (fg_asoc)"
            )
            MetricRow(
                "Ciclos de carga",
                bat.cycleCount?.toString() ?: "Indisponível"
            )
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary
        )
    }
}

@Composable
private fun CurrentHistoryChart(
    samples: List<Float>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Linha central de referencia (0 mA)
        drawLine(
            color = TextSecondary.copy(alpha = 0.25f),
            start = Offset(0f, h / 2f),
            end = Offset(w, h / 2f),
            strokeWidth = 2f
        )

        if (samples.size < 2) return@Canvas

        val maxAbs = max(500f, samples.maxOf { abs(it) } * 1.15f)
        val stepX = w / (samples.size - 1).coerceAtLeast(1)

        val path = Path()
        samples.forEachIndexed { idx, value ->
            val x = idx * stepX
            val normalized = (value / maxAbs).coerceIn(-1f, 1f)
            val y = (h / 2f) - (normalized * (h * 0.44f))
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 4.5f, cap = StrokeCap.Round)
        )
    }
}
