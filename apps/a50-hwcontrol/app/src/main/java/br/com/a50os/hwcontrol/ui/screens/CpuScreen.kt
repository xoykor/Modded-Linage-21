package br.com.a50os.hwcontrol.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.a50os.hwcontrol.model.CpuClusterState
import br.com.a50os.hwcontrol.model.GpuState
import br.com.a50os.hwcontrol.model.HwControlUiState
import br.com.a50os.hwcontrol.ui.theme.AccentAmber
import br.com.a50os.hwcontrol.ui.theme.AccentCyan
import br.com.a50os.hwcontrol.ui.theme.AccentEmerald
import br.com.a50os.hwcontrol.ui.theme.AccentPurple
import br.com.a50os.hwcontrol.ui.theme.CardDark
import br.com.a50os.hwcontrol.ui.theme.CardElevated
import br.com.a50os.hwcontrol.ui.theme.TextPrimary
import br.com.a50os.hwcontrol.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun CpuScreen(
    state: HwControlUiState,
    onSelectGovernor: (policyId: Int, governor: String) -> Unit,
    onSetFreqLimits: (policyId: Int, minKhz: Int, maxKhz: Int) -> Unit,
    onApplyProfile: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Perfis rapidos
        Card(
            colors = CardDefaults.cardColors(containerColor = CardDark),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Perfis Rápidos",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProfileButton("Economia", Modifier.weight(1f)) { onApplyProfile("economia") }
                    ProfileButton("Equilibrado", Modifier.weight(1f)) { onApplyProfile("equilibrado") }
                    ProfileButton("Desempenho", Modifier.weight(1f)) { onApplyProfile("desempenho") }
                }
            }
        }

        state.bigCluster?.let { big ->
            CpuClusterCard(
                cluster = big,
                accent = AccentAmber,
                canWrite = state.accessMode.canWrite,
                onSelectGovernor = { onSelectGovernor(big.policyId, it) },
                onSetFreqLimits = { min, max -> onSetFreqLimits(big.policyId, min, max) }
            )
        }

        state.littleCluster?.let { little ->
            CpuClusterCard(
                cluster = little,
                accent = AccentCyan,
                canWrite = state.accessMode.canWrite,
                onSelectGovernor = { onSelectGovernor(little.policyId, it) },
                onSetFreqLimits = { min, max -> onSetFreqLimits(little.policyId, min, max) }
            )
        }

        GpuCard(gpu = state.gpu)

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ProfileButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp)
    ) {
        Text(text = label, maxLines = 1, fontSize = 12.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CpuClusterCard(
    cluster: CpuClusterState,
    accent: Color,
    canWrite: Boolean,
    onSelectGovernor: (String) -> Unit,
    onSetFreqLimits: (Int, Int) -> Unit
) {
    val progress = (cluster.currentMhz.toFloat() / cluster.hwMaxMhz.toFloat()).coerceIn(0f, 1f)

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
                        text = cluster.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Text(
                        text = cluster.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${cluster.currentMhz} MHz",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    Text(
                        text = "máx ${cluster.maxMhz} MHz",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = accent,
                trackColor = CardElevated
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Clocks por nucleo
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                cluster.coreIds.forEach { core ->
                    val mhz = (cluster.perCoreFreqKhz[core] ?: cluster.currentFreqKhz) / 1000
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(CardElevated)
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("CPU$core", fontSize = 10.sp, color = TextSecondary)
                            Text(
                                text = "$mhz",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Seletor de Governor
            Text(
                text = "Governor (${cluster.currentGovernor})",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                cluster.availableGovernors.forEach { gov ->
                    val selected = gov == cluster.currentGovernor
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectGovernor(gov) },
                        label = { Text(gov, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.22f),
                            selectedLabelColor = accent
                        )
                    )
                }
            }

            // Sliders de frequencia minima e maxima (com estado local suave ao arrastar)
            if (cluster.availableFreqsKhz.size >= 2) {
                val freqs = cluster.availableFreqsKhz
                val maxIdx = (freqs.size - 1).toFloat()
                val curMinIdx = freqs.indexOfFirst { it >= cluster.minFreqKhz }.coerceAtLeast(0)
                val curMaxIdx = freqs.indexOfLast { it <= cluster.maxFreqKhz }.let {
                    if (it < 0) freqs.lastIndex else it
                }

                var draggingMin by remember { mutableStateOf(false) }
                var minSliderVal by remember(curMinIdx) { mutableFloatStateOf(curMinIdx.toFloat()) }
                val activeMinIdx = (if (draggingMin) minSliderVal else curMinIdx.toFloat())
                    .roundToInt().coerceIn(0, freqs.lastIndex)

                var draggingMax by remember { mutableStateOf(false) }
                var maxSliderVal by remember(curMaxIdx) { mutableFloatStateOf(curMaxIdx.toFloat()) }
                val activeMaxIdx = (if (draggingMax) maxSliderVal else curMaxIdx.toFloat())
                    .roundToInt().coerceIn(0, freqs.lastIndex)

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Clock Mínimo", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text("${freqs[activeMinIdx] / 1000} MHz", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                }
                Slider(
                    value = if (draggingMin) minSliderVal else curMinIdx.toFloat(),
                    onValueChange = { idx ->
                        draggingMin = true
                        minSliderVal = idx
                    },
                    onValueChangeFinished = {
                        draggingMin = false
                        val chosen = freqs[minSliderVal.roundToInt().coerceIn(0, freqs.lastIndex)]
                        onSetFreqLimits(chosen, cluster.maxFreqKhz.coerceAtLeast(chosen))
                    },
                    valueRange = 0f..maxIdx,
                    steps = (freqs.size - 2).coerceAtLeast(0),
                    enabled = canWrite,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Clock Máximo", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text("${freqs[activeMaxIdx] / 1000} MHz", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                }
                Slider(
                    value = if (draggingMax) maxSliderVal else curMaxIdx.toFloat(),
                    onValueChange = { idx ->
                        draggingMax = true
                        maxSliderVal = idx
                    },
                    onValueChangeFinished = {
                        draggingMax = false
                        val chosen = freqs[maxSliderVal.roundToInt().coerceIn(0, freqs.lastIndex)]
                        onSetFreqLimits(cluster.minFreqKhz.coerceAtMost(chosen), chosen)
                    },
                    valueRange = 0f..maxIdx,
                    steps = (freqs.size - 2).coerceAtLeast(0),
                    enabled = canWrite,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )
            }
        }
    }
}

@Composable
private fun GpuCard(gpu: GpuState) {
    val freqRatio = (gpu.currentMhz.toFloat() / gpu.hwMaxMhz.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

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
                        text = gpu.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Text(
                        text = "GPU Exynos 9610 • Uso ${gpu.utilizationPercent}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${gpu.currentMhz} MHz",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentPurple
                    )
                    Text(
                        text = "faixa ${gpu.minLockKhz / 1000}–${gpu.maxLockKhz / 1000} MHz",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { freqRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = AccentPurple,
                trackColor = CardElevated
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Governor GPU: ${gpu.currentGovernor}",
                style = MaterialTheme.typography.labelSmall,
                color = AccentEmerald
            )
        }
    }
}
