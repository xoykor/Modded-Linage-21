package br.com.a50os.hwcontrol.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.a50os.hwcontrol.data.HardwareRepository
import br.com.a50os.hwcontrol.data.SettingsStore
import br.com.a50os.hwcontrol.data.UndervoltTestController
import br.com.a50os.hwcontrol.model.HwControlUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class HwControlViewModel(application: Application) : AndroidViewModel(application) {
    private val appCtx = application.applicationContext
    private val repo = HardwareRepository(appCtx)
    private val store = SettingsStore(appCtx)

    private val _uiState = MutableStateFlow(
        HwControlUiState(
            applyOnBoot = store.applyOnBoot
        )
    )
    val uiState: StateFlow<HwControlUiState> = _uiState.asStateFlow()

    init {
        UndervoltTestController.initIfEmpty(appCtx)
        observeUndervoltController()
        startTelemetryLoop()
    }

    private fun observeUndervoltController() {
        viewModelScope.launch {
            UndervoltTestController.session.collect { session ->
                _uiState.update { it.copy(testSession = session) }
            }
        }
        viewModelScope.launch {
            UndervoltTestController.pendingOffsets.collect { offsets ->
                _uiState.update { state ->
                    state.copy(
                        voltageDomains = state.voltageDomains.map { dom ->
                            val mv = offsets[dom.domainId] ?: dom.offsetMv
                            dom.copy(offsetMv = mv)
                        }
                    )
                }
            }
        }
        viewModelScope.launch {
            UndervoltTestController.lastEventBanner.collect { msg ->
                if (msg != null) {
                    showBanner(msg)
                    UndervoltTestController.clearBanner()
                    launch(Dispatchers.IO) { refreshNow() }
                }
            }
        }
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
        val voltages = repo.readVoltageDomains(UndervoltTestController.pendingOffsets.value)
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
                thermal = thermal,
                applyOnBoot = store.applyOnBoot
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
        val safeMin = minKhz.coerceAtMost(maxKhz)
        val safeMax = maxKhz.coerceAtLeast(minKhz)
        // Atualizacao otimista na UI para evitar pulos no slider
        _uiState.update { state ->
            state.copy(
                littleCluster = if (policyId == 0) {
                    state.littleCluster?.copy(minFreqKhz = safeMin, maxFreqKhz = safeMax)
                } else {
                    state.littleCluster
                },
                bigCluster = if (policyId == 4) {
                    state.bigCluster?.copy(minFreqKhz = safeMin, maxFreqKhz = safeMax)
                } else {
                    state.bigCluster
                }
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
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

            val (gov0, min0, max0, gov4, min4, max4) = when (profile) {
                "economia" -> {
                    val lMax = lFreqs.firstOrNull { it >= 1222000 } ?: lFreqs.last()
                    val bMax = bFreqs.firstOrNull { it >= 1508000 } ?: bFreqs.last()
                    ProfileTarget("schedutil", lFreqs.first(), lMax, "schedutil", bFreqs.first(), bMax)
                }
                "equilibrado" -> {
                    ProfileTarget("schedutil", lFreqs.first(), lFreqs.last(), "schedutil", bFreqs.first(), bFreqs.last())
                }
                else -> {
                    val g0 = if ("performance" in little.availableGovernors) "performance" else "schedutil"
                    val g4 = if ("performance" in big.availableGovernors) "performance" else "schedutil"
                    ProfileTarget(g0, lFreqs.first(), lFreqs.last(), g4, bFreqs.first(), bFreqs.last())
                }
            }

            val ok0 = repo.setCpuGovernor(0, gov0) and repo.setCpuFreqLimits(0, min0, max0)
            val ok4 = repo.setCpuGovernor(4, gov4) and repo.setCpuFreqLimits(4, min4, max4)

            if (ok0) store.saveCpuPolicy(0, gov0, min0, max0)
            if (ok4) store.saveCpuPolicy(4, gov4, min4, max4)

            if (ok0 && ok4) {
                showBanner("Perfil \"$profile\" aplicado e salvo para o boot")
                refreshNow()
            } else {
                showBanner("Modo somente leitura: perfil exige Kernel/HAL customizado")
            }
        }
    }

    private data class ProfileTarget(
        val gov0: String,
        val min0: Int,
        val max0: Int,
        val gov4: String,
        val min4: Int,
        val max4: Int
    )

    fun setPendingVoltageOffset(domainId: String, offsetMv: Int) {
        UndervoltTestController.setPendingOffset(domainId, offsetMv)
    }

    fun startUndervoltStabilityTest() {
        UndervoltTestController.startTest(appCtx)
    }

    fun confirmUndervoltTest() {
        UndervoltTestController.confirmTest(appCtx)
        viewModelScope.launch(Dispatchers.IO) { refreshNow() }
    }

    fun revertUndervoltTest() {
        UndervoltTestController.revertTest(appCtx)
    }

    fun resetAllVoltages() {
        UndervoltTestController.resetAllToZero(appCtx)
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
