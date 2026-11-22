package br.com.a50os.hwcontrol.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.a50os.hwcontrol.data.HardwareRepository
import br.com.a50os.hwcontrol.data.SettingsStore
import br.com.a50os.hwcontrol.model.HwControlUiState
import br.com.a50os.hwcontrol.model.UndervoltTestSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class HwControlViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = HardwareRepository(application)
    private val store = SettingsStore(application)

    private val _uiState = MutableStateFlow(
        HwControlUiState(
            applyOnBoot = store.applyOnBoot
        )
    )
    val uiState: StateFlow<HwControlUiState> = _uiState.asStateFlow()

    private val pendingVoltageOffsets = store.getSavedVoltageOffsets().toMutableMap()
    private var testJob: Job? = null

    init {
        startTelemetryLoop()
    }

    private fun startTelemetryLoop() {
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                refreshNow()
                delay(1_000L)
            }
        }
    }

    private fun refreshNow() {
        val accessMode = repo.detectAccessMode()
        val little = repo.readCpuCluster(
            policyId = 0,
            name = "Cluster Little (A53)",
            subtitle = "4× Cortex-A53 • Eficiência",
            fallbackCores = listOf(0, 1, 2, 3)
        )
        val big = repo.readCpuCluster(
            policyId = 4,
            name = "Cluster Big (A73)",
            subtitle = "4× Cortex-A73 • Desempenho",
            fallbackCores = listOf(4, 5, 6, 7)
        )
        val gpu = repo.readGpuState()
        val voltages = repo.readVoltageDomains(pendingVoltageOffsets)
        val battery = repo.readBatteryTelemetry(_uiState.value.battery.currentHistoryMa)
        val thermal = repo.readThermalSnapshot()

        _uiState.update { state ->
            state.copy(
                accessMode = accessMode,
                littleCluster = little,
                bigCluster = big,
                gpu = gpu,
                voltageDomains = voltages,
                battery = battery,
                thermal = thermal
            )
        }
    }

    fun selectGovernor(policyId: Int, governor: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = repo.setCpuGovernor(policyId, governor)
            if (ok) {
                val cluster = if (policyId == 0) _uiState.value.littleCluster else _uiState.value.bigCluster
                if (cluster != null) {
                    store.saveCpuPolicy(policyId, governor, cluster.minFreqKhz, cluster.maxFreqKhz)
                }
                showBanner("Governor do policy$policyId alterado para $governor")
                refreshNow()
            } else {
                showBanner("Sem permissão de escrita (requer Kernel/HAL customizado)")
            }
        }
    }

    fun setCpuFreqLimits(policyId: Int, minKhz: Int, maxKhz: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val safeMin = minKhz.coerceAtMost(maxKhz)
            val safeMax = maxKhz.coerceAtLeast(minKhz)
            val ok = repo.setCpuFreqLimits(policyId, safeMin, safeMax)
            if (ok) {
                val cluster = if (policyId == 0) _uiState.value.littleCluster else _uiState.value.bigCluster
                store.saveCpuPolicy(policyId, cluster?.currentGovernor ?: "schedutil", safeMin, safeMax)
                showBanner("Clock policy$policyId: ${safeMin / 1000}–${safeMax / 1000} MHz")
                refreshNow()
            } else {
                showBanner("Somente leitura no kernel atual — controle será liberado no kernel custom")
            }
        }
    }

    fun applyQuickProfile(profile: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val little = _uiState.value.littleCluster ?: return@launch
            val big = _uiState.value.bigCluster ?: return@launch
            val lFreqs = little.availableFreqsKhz
            val bFreqs = big.availableFreqsKhz
            if (lFreqs.isEmpty() || bFreqs.isEmpty()) return@launch

            val ok = when (profile) {
                "economia" -> {
                    val lMax = lFreqs.firstOrNull { it >= 1222000 } ?: lFreqs.last()
                    val bMax = bFreqs.firstOrNull { it >= 1508000 } ?: bFreqs.last()
                    repo.setCpuGovernor(0, "schedutil") &&
                        repo.setCpuGovernor(4, "schedutil") &&
                        repo.setCpuFreqLimits(0, lFreqs.first(), lMax) &&
                        repo.setCpuFreqLimits(4, bFreqs.first(), bMax)
                }
                "equilibrado" -> {
                    repo.setCpuGovernor(0, "schedutil") &&
                        repo.setCpuGovernor(4, "schedutil") &&
                        repo.setCpuFreqLimits(0, lFreqs.first(), lFreqs.last()) &&
                        repo.setCpuFreqLimits(4, bFreqs.first(), bFreqs.last())
                }
                else -> { // desempenho
                    val gov0 = if ("performance" in little.availableGovernors) "performance" else "schedutil"
                    val gov4 = if ("performance" in big.availableGovernors) "performance" else "schedutil"
                    repo.setCpuGovernor(0, gov0) &&
                        repo.setCpuGovernor(4, gov4) &&
                        repo.setCpuFreqLimits(0, lFreqs.first(), lFreqs.last()) &&
                        repo.setCpuFreqLimits(4, bFreqs.first(), bFreqs.last())
                }
            }

            if (ok) {
                showBanner("Perfil \"$profile\" aplicado")
                refreshNow()
            } else {
                showBanner("Modo somente leitura: perfil exige Kernel/HAL customizado")
            }
        }
    }

    fun setPendingVoltageOffset(domainId: String, offsetMv: Int) {
        val clamped = offsetMv.coerceIn(-100, 25)
        pendingVoltageOffsets[domainId] = clamped
        _uiState.update { state ->
            state.copy(
                voltageDomains = state.voltageDomains.map {
                    if (it.domainId == domainId) it.copy(offsetMv = clamped) else it
                }
            )
        }
    }

    fun startUndervoltStabilityTest() {
        testJob?.cancel()
        val snapshot = pendingVoltageOffsets.toMap()

        testJob = viewModelScope.launch(Dispatchers.IO) {
            var anyApplied = false
            snapshot.forEach { (domain, mv) ->
                if (repo.setVoltageOffsetMv(domain, mv)) {
                    anyApplied = true
                }
            }

            if (!anyApplied) {
                showBanner("Interface /sys/kernel/exynos_uv não encontrada no kernel atual")
                return@launch
            }

            _uiState.update {
                it.copy(
                    testSession = UndervoltTestSession(
                        active = true,
                        secondsRemaining = 30,
                        testedOffsetsMv = snapshot
                    )
                )
            }

            for (sec in 29 downTo 0) {
                delay(1_000L)
                _uiState.update {
                    it.copy(testSession = it.testSession.copy(secondsRemaining = sec))
                }
            }

            // Tempo esgotado sem confirmacao -> reverte para valores salvos seguros
            revertUndervoltTest("Tempo esgotado — voltagens revertidas por segurança")
        }
    }

    fun confirmUndervoltTest() {
        testJob?.cancel()
        val tested = _uiState.value.testSession.testedOffsetsMv
        store.saveVoltageOffsets(tested)
        _uiState.update { it.copy(testSession = UndervoltTestSession()) }
        showBanner("Undervolt confirmado e salvo com segurança!")
    }

    fun revertUndervoltTest(message: String = "Teste cancelado — voltagens restauradas") {
        testJob?.cancel()
        viewModelScope.launch(Dispatchers.IO) {
            val safe = store.getSavedVoltageOffsets()
            safe.forEach { (domain, mv) ->
                pendingVoltageOffsets[domain] = mv
                repo.setVoltageOffsetMv(domain, mv)
            }
            _uiState.update { it.copy(testSession = UndervoltTestSession()) }
            showBanner(message)
            refreshNow()
        }
    }

    fun resetAllVoltages() {
        listOf("cpu_cl0", "cpu_cl1", "gpu").forEach { setPendingVoltageOffset(it, 0) }
        viewModelScope.launch(Dispatchers.IO) {
            store.saveVoltageOffsets(mapOf("cpu_cl0" to 0, "cpu_cl1" to 0, "gpu" to 0))
            listOf("cpu_cl0", "cpu_cl1", "gpu").forEach { repo.setVoltageOffsetMv(it, 0) }
            showBanner("Voltagens resetadas para 0 mV (padrão de fábrica)")
        }
    }

    fun setApplyOnBoot(enabled: Boolean) {
        store.applyOnBoot = enabled
        _uiState.update { it.copy(applyOnBoot = enabled) }
    }

    fun toggleChargeLimit(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = repo.setChargeLimitEnabled(enabled)
            if (ok) {
                showBanner(if (enabled) "Limite de carga ativado" else "Limite de carga desativado")
                refreshNow()
            } else {
                showBanner("Controle de limite de carga exige HAL/Kernel customizado")
            }
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    private fun showBanner(text: String) {
        _uiState.update { it.copy(statusBanner = text) }
    }
}
