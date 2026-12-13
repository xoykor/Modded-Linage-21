package br.com.a50os.hwcontrol

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.a50os.hwcontrol.ui.HwControlViewModel
import br.com.a50os.hwcontrol.ui.screens.BatteryScreen
import br.com.a50os.hwcontrol.ui.screens.CpuScreen
import br.com.a50os.hwcontrol.ui.screens.UndervoltScreen
import br.com.a50os.hwcontrol.ui.theme.A50HwControlTheme
import br.com.a50os.hwcontrol.ui.theme.AccentAmber
import br.com.a50os.hwcontrol.ui.theme.AccentEmerald
import br.com.a50os.hwcontrol.ui.theme.BgAmoled
import br.com.a50os.hwcontrol.ui.theme.CardDark
import br.com.a50os.hwcontrol.ui.theme.TextPrimary
import br.com.a50os.hwcontrol.ui.theme.TextSecondary
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val requestNotifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
        ) {
            requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        enableEdgeToEdge()
        setContent {
            A50HwControlTheme {
                A50HwControlRoot()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun A50HwControlRoot(vm: HwControlViewModel = viewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    val badgeColor = if (state.accessMode.canWrite) AccentEmerald else AccentAmber

    Scaffold(
        containerColor = BgAmoled,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgAmoled),
                title = {
                    Column {
                        Text(
                            text = "A50 HwControl",
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            fontSize = 18.sp
                        )
                        val socText = state.thermal.socTempCelsius?.let {
                            String.format(Locale.US, "SoC %.1f°C • ", it)
                        } ?: ""
                        Text(
                            text = "${socText}Exynos 9610 • ${state.thermal.kernelVersion}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                },
                actions = {
                    Box(
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(badgeColor.copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = if (state.accessMode.canWrite) "Controle Ativo" else "Telemetria",
                            color = badgeColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = CardDark) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Rounded.Memory, contentDescription = "Processador") },
                    label = { Text("Processador") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Rounded.Bolt, contentDescription = "Undervolt") },
                    label = { Text("Undervolt") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Rounded.BatteryChargingFull, contentDescription = "Bateria") },
                    label = { Text("Bateria") }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> CpuScreen(
                    state = state,
                    onSelectGovernor = vm::selectGovernor,
                    onSetFreqLimits = vm::setCpuFreqLimits,
                    onApplyProfile = vm::applyQuickProfile
                )
                1 -> UndervoltScreen(
                    state = state,
                    onChangeOffset = vm::setPendingVoltageOffset,
                    onStartTest = vm::startUndervoltStabilityTest,
                    onConfirmTest = vm::confirmUndervoltTest,
                    onCancelTest = { vm.revertUndervoltTest() },
                    onResetAll = vm::resetAllVoltages,
                    onToggleApplyOnBoot = vm::setApplyOnBoot
                )
                2 -> BatteryScreen(
                    state = state,
                    onToggleChargeLimit = vm::toggleChargeLimit
                )
            }

            state.statusBanner?.let { banner ->
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Snackbar(
                        action = {
                            TextButton(onClick = vm::dismissBanner) {
                                Text("OK")
                            }
                        }
                    ) {
                        Text(banner)
                    }
                }
            }
        }
    }
}
