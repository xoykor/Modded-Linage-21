package br.com.a50os.hwcontrol.model

enum class ControlAccessMode(val label: String, val canWrite: Boolean) {
    AIDL_HAL("HAL Nativo (AIDL)", true),
    SYSFS_PRIVILEGED("Sysfs Privilegiado", true),
    ROOT_SU("Root (su)", true),
    READ_ONLY("Somente Leitura (Kernel Stock)", false)
}

data class CpuClusterState(
    val policyId: Int,
    val name: String,
    val subtitle: String,
    val coreIds: List<Int>,
    val currentFreqKhz: Int,
    val perCoreFreqKhz: Map<Int, Int>,
    val minFreqKhz: Int,
    val maxFreqKhz: Int,
    val availableFreqsKhz: List<Int>,
    val currentGovernor: String,
    val availableGovernors: List<String>
) {
    val currentMhz: Int get() = currentFreqKhz / 1000
    val minMhz: Int get() = minFreqKhz / 1000
    val maxMhz: Int get() = maxFreqKhz / 1000
    val hwMaxMhz: Int get() = ((availableFreqsKhz.maxOrNull() ?: maxFreqKhz) / 1000).coerceAtLeast(1)
}

data class GpuState(
    val name: String = "Mali-G72 MP3",
    val currentFreqKhz: Int = 0,
    val utilizationPercent: Int = 0,
    val minLockKhz: Int = 0,
    val maxLockKhz: Int = 0,
    val availableFreqsKhz: List<Int> = emptyList(),
    val currentGovernor: String = "default"
) {
    val currentMhz: Int get() = currentFreqKhz / 1000
    val hwMaxMhz: Int get() = ((availableFreqsKhz.maxOrNull() ?: 1053000) / 1000).coerceAtLeast(1)
}

data class VoltageDomainState(
    val domainId: String,
    val title: String,
    val subtitle: String,
    val offsetMv: Int,
    val minAllowedMv: Int = -100,
    val maxAllowedMv: Int = 25,
    val kernelInterfaceAvailable: Boolean = false
)

enum class BatteryFlowState {
    CHARGING,
    DISCHARGING,
    FULL,
    UNKNOWN
}

data class BatteryTelemetry(
    val levelPercent: Int = 0,
    val flowState: BatteryFlowState = BatteryFlowState.UNKNOWN,
    val statusText: String = "Desconhecido",
    val healthText: String = "Boa",
    val chargeSourceText: String = "Bateria",
    val currentNowMa: Float = 0f,
    val currentAvgMa: Float = 0f,
    val voltageVolts: Float = 0f,
    val powerWatts: Float = 0f,
    val temperatureCelsius: Float = 0f,
    val technology: String = "Li-ion",
    val designCapacityMah: Int = 4000,
    val currentChargeMah: Int = 0,
    val estimatedFullCapacityMah: Int? = null,
    val healthPercent: Int? = null,
    val asocPercent: Int? = null,
    val cycleCount: Int? = null,
    val chargeLimitEnabled: Boolean = false,
    val currentHistoryMa: List<Float> = emptyList()
)

data class ThermalSnapshot(
    val socTempCelsius: Float? = null,
    val kernelVersion: String = ""
)

data class UndervoltTestSession(
    val active: Boolean = false,
    val secondsRemaining: Int = 0,
    val testedOffsetsMv: Map<String, Int> = emptyMap()
)

data class HwControlUiState(
    val accessMode: ControlAccessMode = ControlAccessMode.READ_ONLY,
    val littleCluster: CpuClusterState? = null,
    val bigCluster: CpuClusterState? = null,
    val gpu: GpuState = GpuState(),
    val voltageDomains: List<VoltageDomainState> = emptyList(),
    val battery: BatteryTelemetry = BatteryTelemetry(),
    val thermal: ThermalSnapshot = ThermalSnapshot(),
    val applyOnBoot: Boolean = false,
    val testSession: UndervoltTestSession = UndervoltTestSession(),
    val statusBanner: String? = null
)
