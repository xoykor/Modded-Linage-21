package br.com.a50os.hwcontrol.ui.screens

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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.a50os.hwcontrol.model.HwControlUiState
import br.com.a50os.hwcontrol.model.VoltageDomainState
import br.com.a50os.hwcontrol.ui.theme.AccentAmber
import br.com.a50os.hwcontrol.ui.theme.AccentCoral
import br.com.a50os.hwcontrol.ui.theme.AccentCyan
import br.com.a50os.hwcontrol.ui.theme.AccentEmerald
import br.com.a50os.hwcontrol.ui.theme.CardDark
import br.com.a50os.hwcontrol.ui.theme.CardElevated
import br.com.a50os.hwcontrol.ui.theme.TextPrimary
import br.com.a50os.hwcontrol.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun UndervoltScreen(
    state: HwControlUiState,
    onChangeOffset: (domainId: String, offsetMv: Int) -> Unit,
    onStartTest: () -> Unit,
    onConfirmTest: () -> Unit,
    onCancelTest: () -> Unit,
    onResetAll: () -> Unit,
    onToggleApplyOnBoot: (Boolean) -> Unit
) {
    val anyKernelUv = state.voltageDomains.any { it.kernelInterfaceAvailable }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Banner explicativo do status do kernel
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (anyKernelUv) AccentEmerald.copy(alpha = 0.14f) else CardElevated
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = if (anyKernelUv) {
                        "Interface /sys/kernel/exynos_uv ativa"
                    } else {
                        "Aguardando Kernel Customizado (/sys/kernel/exynos_uv)"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (anyKernelUv) AccentEmerald else AccentAmber
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (anyKernelUv) {
                        "Use o teste de 30s antes de salvar. Se o aparelho travar, ele reinicia nas voltagens de fábrica."
                    } else {
                        "O kernel stock não expõe controle de voltagem. Você já pode ajustar os valores de referência aqui; eles serão ativados assim que o kernel customizado for instalado."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // Card de sessao de teste ativo (30 segundos)
        if (state.testSession.active) {
            Card(
                colors = CardDefaults.cardColors(containerColor = AccentAmber.copy(alpha = 0.18f)),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Teste de Estabilidade Ativo (${state.testSession.secondsRemaining}s)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AccentAmber
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Voltagens aplicadas temporariamente. Confirme se o aparelho estiver estável ou aguarde a reversão automática.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onConfirmTest,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentEmerald)
                        ) {
                            Text("Confirmar e Salvar")
                        }
                        OutlinedButton(
                            onClick = onCancelTest,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Reverter Agora")
                        }
                    }
                }
            }
        }

        // Presets rapidos de Undervolt (1 toque)
        Card(
            colors = CardDefaults.cardColors(containerColor = CardDark),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "Perfis Rápidos Recomendados (Exynos 9610)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onChangeOffset("cpu_cl0", -25)
                            onChangeOffset("cpu_cl1", -25)
                            onChangeOffset("gpu", -20)
                        },
                        enabled = !state.testSession.active,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Seguro\n-25 mV", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onChangeOffset("cpu_cl0", -35)
                            onChangeOffset("cpu_cl1", -35)
                            onChangeOffset("gpu", -25)
                        },
                        enabled = !state.testSession.active,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Frio\n-35 mV", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onChangeOffset("cpu_cl0", -45)
                            onChangeOffset("cpu_cl1", -50)
                            onChangeOffset("gpu", -35)
                        },
                        enabled = !state.testSession.active,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Forte\n-50 mV", fontSize = 11.sp)
                    }
                }
            }
        }

        // Sliders por dominio (Cluster Little, Cluster Big, GPU)
        state.voltageDomains.forEach { domain ->
            VoltageDomainCard(
                domain = domain,
                enabled = !state.testSession.active,
                onChangeOffset = { mv -> onChangeOffset(domain.domainId, mv) }
            )
        }

        // Acoes principais
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onStartTest,
                modifier = Modifier.weight(1f),
                enabled = !state.testSession.active,
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Testar por 30s")
            }
            OutlinedButton(
                onClick = onResetAll,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Resetar (0 mV)")
            }
        }

        // Apply on Boot com Failsafe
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
                        text = "Aplicar no Boot (Failsafe 30s)",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "Aguarda 30s após o Android iniciar e desativa automaticamente se detectar reinício inesperado.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = state.applyOnBoot,
                    onCheckedChange = onToggleApplyOnBoot
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun VoltageDomainCard(
    domain: VoltageDomainState,
    enabled: Boolean,
    onChangeOffset: (Int) -> Unit
) {
    val valueColor = when {
        domain.offsetMv < 0 -> AccentEmerald
        domain.offsetMv > 0 -> AccentCoral
        else -> AccentCyan
    }
    val sign = if (domain.offsetMv > 0) "+" else ""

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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = domain.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Text(
                        text = domain.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Text(
                    text = "$sign${domain.offsetMv} mV",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = valueColor
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Slider(
                value = domain.offsetMv.toFloat(),
                onValueChange = { raw ->
                    // Passos de 5 mV (compativel com multiplos limpos do PMIC)
                    val stepped = (raw / 5f).roundToInt() * 5
                    onChangeOffset(stepped)
                },
                enabled = enabled,
                valueRange = domain.minAllowedMv.toFloat()..domain.maxAllowedMv.toFloat(),
                steps = ((domain.maxAllowedMv - domain.minAllowedMv) / 5) - 1,
                colors = SliderDefaults.colors(
                    thumbColor = valueColor,
                    activeTrackColor = valueColor
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("${domain.minAllowedMv} mV (UV máx)", fontSize = 11.sp, color = TextSecondary)
                Text("0 mV", fontSize = 11.sp, color = TextSecondary)
                Text("+${domain.maxAllowedMv} mV", fontSize = 11.sp, color = TextSecondary)
            }
        }
    }
}
