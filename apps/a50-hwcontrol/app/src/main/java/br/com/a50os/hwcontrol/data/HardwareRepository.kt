package br.com.a50os.hwcontrol.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import br.com.a50os.hwcontrol.model.BatteryFlowState
import br.com.a50os.hwcontrol.model.BatteryTelemetry
import br.com.a50os.hwcontrol.model.ControlAccessMode
import br.com.a50os.hwcontrol.model.CpuClusterState
import br.com.a50os.hwcontrol.model.GpuState
import br.com.a50os.hwcontrol.model.ThermalSnapshot
import br.com.a50os.hwcontrol.model.VoltageDomainState
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Camada de acesso ao hardware ajustada para os caminhos reais do Samsung Galaxy A50 (Exynos 9610).
 * Funciona em modo telemetria em tempo real no kernel stock e habilita escrita automaticamente
 * quando rodando com o HAL AIDL da ROM customizada, sysfs privilegiado ou root (su).
 */
class HardwareRepository(private val context: Context) {

    companion object {
        private const val CPUFREQ_BASE = "/sys/devices/system/cpu/cpufreq"
        private const val MALI_BASE = "/sys/devices/platform/11500000.mali"
        private const val BATTERY_BASE = "/sys/class/power_supply/battery"
        private const val EXYNOS_UV_BASE = "/sys/kernel/exynos_uv"
        private const val DESIGN_CAPACITY_MAH = 4000 // EB-BA505 (Galaxy A50)

        // Governors baseados em cpufreq_governor (DBS) causam type-confusion no helper
        // proprietario de schedutil do kernel Samsung Exynos 9610 (policy->governor_data != NULL).
        val UNSAFE_EXYNOS_GOVERNORS = setOf("ondemand", "conservative")
    }

    private var cachedSuAvailable: Boolean? = null

    fun detectAccessMode(): ControlAccessMode {
        val policy0Gov = File("$CPUFREQ_BASE/policy0/scaling_governor")
        if (policy0Gov.exists() && policy0Gov.canWrite()) {
            return ControlAccessMode.SYSFS_PRIVILEGED
        }
        if (isSuAvailable()) {
            return ControlAccessMode.ROOT_SU
        }
        return ControlAccessMode.READ_ONLY
    }

    private fun isSuAvailable(): Boolean {
        cachedSuAvailable?.let { return it }
        val found = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su")
            .any { File(it).exists() }
        cachedSuAvailable = found
        return found
    }

    fun readCpuCluster(policyId: Int, name: String, subtitle: String, fallbackCores: List<Int>): CpuClusterState {
        val policyDir = "$CPUFREQ_BASE/policy$policyId"
        val cores = readIntList("$policyDir/related_cpus").ifEmpty { fallbackCores }
        val availableFreqs = readIntList("$policyDir/scaling_available_frequencies")
            .distinct()
            .sorted()
        val availableGovs = readString("$policyDir/scaling_available_governors")
            ?.trim()
            ?.split(Regex("\\s+"))
            ?.filter { it.isNotBlank() && it !in UNSAFE_EXYNOS_GOVERNORS }
            ?.ifEmpty { listOf("schedutil", "performance") }
            ?: listOf("schedutil", "performance")

        val curFreq = readInt("$policyDir/scaling_cur_freq")
            ?: readInt("/sys/devices/system/cpu/cpu${cores.first()}/cpufreq/scaling_cur_freq")
            ?: 0
        val minFreq = readInt("$policyDir/scaling_min_freq") ?: availableFreqs.firstOrNull() ?: 0
        val maxFreq = readInt("$policyDir/scaling_max_freq") ?: availableFreqs.lastOrNull() ?: 0
        val curGov = readString("$policyDir/scaling_governor")?.trim() ?: "unknown"

        val perCore = cores.associateWith { core ->
            readInt("/sys/devices/system/cpu/cpu$core/cpufreq/scaling_cur_freq") ?: curFreq
        }

        return CpuClusterState(
            policyId = policyId,
            name = name,
            subtitle = subtitle,
            coreIds = cores,
            currentFreqKhz = curFreq,
            perCoreFreqKhz = perCore,
            minFreqKhz = minFreq,
            maxFreqKhz = maxFreq,
            availableFreqsKhz = availableFreqs,
            currentGovernor = curGov,
            availableGovernors = availableGovs
        )
    }

    fun readGpuState(): GpuState {
        val freqs = readIntList("$MALI_BASE/dvfs_table").distinct().sorted()
        val curClock = readInt("$MALI_BASE/clock") ?: 0
        val util = readInt("$MALI_BASE/utilization") ?: 0
        val minLock = readInt("$MALI_BASE/dvfs_min_lock") ?: (freqs.firstOrNull() ?: 260000)
        val maxLock = readInt("$MALI_BASE/dvfs_max_lock") ?: (freqs.lastOrNull() ?: 1053000)
        val govRaw = readString("$MALI_BASE/dvfs_governor")?.trim().orEmpty()
        val currentGov = govRaw.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("[Current Governor]", ignoreCase = true) }
            ?.substringAfter("]")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: govRaw.lineSequence().firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
            ?: "default"

        return GpuState(
            name = "Mali-G72 MP3",
            currentFreqKhz = curClock,
            utilizationPercent = util.coerceIn(0, 100),
            minLockKhz = if (minLock <= 0) (freqs.firstOrNull() ?: 260000) else minLock,
            maxLockKhz = if (maxLock <= 0) (freqs.lastOrNull() ?: 1053000) else maxLock,
            availableFreqsKhz = freqs,
            currentGovernor = currentGov
        )
    }

    fun readVoltageDomains(pendingOffsets: Map<String, Int>): List<VoltageDomainState> {
        val domains = listOf(
            Triple("cpu_cl0", "Cluster Little (A53)", "CPUs 0-3 • Eficiência (403–1742 MHz)"),
            Triple("cpu_cl1", "Cluster Big (A73)", "CPUs 4-7 • Desempenho (936–2314 MHz)"),
            Triple("gpu", "GPU Mali-G72 MP3", "Gráficos (260–1053 MHz)")
        )

        return domains.map { (id, title, baseSubtitle) ->
            val node = File("$EXYNOS_UV_BASE/$id")
            val available = node.exists()
            val kernelRawUv = if (available) readInt(node.absolutePath) else null
            val kernelMvRounded = kernelRawUv?.let { raw ->
                if (abs(raw) > 500) (raw / 1000.0).roundToInt() else raw
            }
            val selectedMv = pendingOffsets[id] ?: kernelMvRounded ?: 0
            val activeTag = kernelRawUv?.let { raw ->
                val exactMv = if (abs(raw) > 500) raw / 1000.0 else raw.toDouble()
                val formatted = when {
                    abs(exactMv - exactMv.roundToInt()) < 0.01 -> "${exactMv.roundToInt()}"
                    abs(exactMv * 10 - (exactMv * 10).roundToInt()) < 0.01 -> String.format(java.util.Locale.US, "%.1f", exactMv)
                    else -> String.format(java.util.Locale.US, "%.2f", exactMv)
                }
                val prefix = if (exactMv > 0.0) "+" else ""
                " • Ativo no kernel: $prefix$formatted mV"
            } ?: ""
            VoltageDomainState(
                domainId = id,
                title = title,
                subtitle = baseSubtitle + activeTag,
                offsetMv = selectedMv,
                kernelInterfaceAvailable = available
            )
        }
    }

    fun readBatteryTelemetry(previousHistory: List<Float>): BatteryTelemetry {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager

        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val levelPct = if (level >= 0 && scale > 0) (level * 100) / scale else (readInt("$BATTERY_BASE/capacity") ?: 0)

        val statusInt = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val healthInt = batteryIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
            ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val pluggedInt = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val voltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tech = batteryIntent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "Li-ion"

        val voltageV = when {
            voltageMv > 0 -> voltageMv / 1000f
            else -> (readInt("$BATTERY_BASE/voltage_now") ?: 0) / 1_000_000f
        }
        val tempC = if (tempTenths > 0) tempTenths / 10f else (readInt("$BATTERY_BASE/temp") ?: 0) / 10f

        // Corrente instantanea e media: prioriza sysfs uA da Samsung (mais preciso no A50), fallback BatteryManager
        val sysfsCurrentNowMa = readInt("$BATTERY_BASE/batt_current_ua_now")?.let { it / 1000f }
            ?: readInt("$BATTERY_BASE/current_now")?.let { normalizeCurrentToMa(it) }
        val sysfsCurrentAvgMa = readInt("$BATTERY_BASE/batt_current_ua_avg")?.let { it / 1000f }
            ?: readInt("$BATTERY_BASE/current_avg")?.let { normalizeCurrentToMa(it) }

        val bmNowRaw = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val bmAvgRaw = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)

        var currentNowMa = sysfsCurrentNowMa ?: normalizeCurrentToMa(bmNowRaw)
        var currentAvgMa = sysfsCurrentAvgMa ?: normalizeCurrentToMa(bmAvgRaw)

        val flowState = when (statusInt) {
            BatteryManager.BATTERY_STATUS_CHARGING -> BatteryFlowState.CHARGING
            BatteryManager.BATTERY_STATUS_DISCHARGING,
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> BatteryFlowState.DISCHARGING
            BatteryManager.BATTERY_STATUS_FULL -> BatteryFlowState.FULL
            else -> BatteryFlowState.UNKNOWN
        }

        // Garante sinal consistente: positivo (+) entrando na bateria, negativo (-) drenando
        if (flowState == BatteryFlowState.DISCHARGING && currentNowMa > 0f) {
            currentNowMa = -currentNowMa
        }
        if (flowState == BatteryFlowState.DISCHARGING && currentAvgMa > 0f) {
            currentAvgMa = -currentAvgMa
        }
        if (flowState == BatteryFlowState.CHARGING && currentNowMa < 0f && pluggedInt != 0) {
            // Mantem negativo se realmente estiver drenando mesmo no cabo (ex: USB lento + jogo)
        }

        val powerWatts = (currentNowMa / 1000f) * voltageV

        // Carga atual (uAh -> mAh)
        val chargeCounterUah = readInt("$BATTERY_BASE/charge_counter")
            ?: bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val currentChargeMah = if (chargeCounterUah > 0) chargeCounterUah / 1000 else 0

        val designMah = readInt("$BATTERY_BASE/charge_full")?.let { if (it > 100_000) it / 1000 else it }
            ?: DESIGN_CAPACITY_MAH

        // ASOC real do fuel gauge Samsung (requer permissao elevada/HAL) e ciclos
        val asoc = readInt("$BATTERY_BASE/fg_asoc")?.takeIf { it in 1..100 }
        val cycles = readInt("$BATTERY_BASE/fg_cycle")?.takeIf { it >= 0 }

        val estimatedFullMah = if (currentChargeMah > 0 && levelPct >= 20) {
            ((currentChargeMah.toFloat() / levelPct.toFloat()) * 100f).roundToInt()
                .coerceIn(1000, designMah + 300)
        } else {
            null
        }

        val healthPct = asoc ?: estimatedFullMah?.let {
            ((it.toFloat() / designMah.toFloat()) * 100f).roundToInt().coerceIn(1, 100)
        }

        val chargeLimitEnabled = (readInt("$BATTERY_BASE/store_mode") ?: 0) == 1 ||
            (readInt("$BATTERY_BASE/batt_slate_mode") ?: 0) == 1

        val statusText = when (flowState) {
            BatteryFlowState.CHARGING -> "Carregando"
            BatteryFlowState.DISCHARGING -> "Descarregando"
            BatteryFlowState.FULL -> "Carga Completa"
            BatteryFlowState.UNKNOWN -> "Desconhecido"
        }

        val healthText = when (healthInt) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Boa"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Superaquecida"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Degradada"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Sobretensão"
            BatteryManager.BATTERY_HEALTH_COLD -> "Fria"
            else -> "Desconhecida"
        }

        val sourceText = when {
            pluggedInt and BatteryManager.BATTERY_PLUGGED_AC != 0 -> "Tomada (AC)"
            pluggedInt and BatteryManager.BATTERY_PLUGGED_USB != 0 -> "USB (PC)"
            pluggedInt and BatteryManager.BATTERY_PLUGGED_WIRELESS != 0 -> "Sem fio"
            else -> "Bateria"
        }

        val updatedHistory = (previousHistory + currentNowMa).takeLast(60)

        return BatteryTelemetry(
            levelPercent = levelPct,
            flowState = flowState,
            statusText = statusText,
            healthText = healthText,
            chargeSourceText = sourceText,
            currentNowMa = currentNowMa,
            currentAvgMa = currentAvgMa,
            voltageVolts = voltageV,
            powerWatts = powerWatts,
            temperatureCelsius = tempC,
            technology = tech,
            designCapacityMah = designMah,
            currentChargeMah = currentChargeMah,
            estimatedFullCapacityMah = estimatedFullMah,
            healthPercent = healthPct,
            asocPercent = asoc,
            cycleCount = cycles,
            chargeLimitEnabled = chargeLimitEnabled,
            currentHistoryMa = updatedHistory
        )
    }

    fun readThermalSnapshot(): ThermalSnapshot {
        val kernelVer = readString("/proc/version")
            ?.split(" ")
            ?.take(3)
            ?.joinToString(" ")
            ?: "Linux 4.14"

        // Procura zona termica do SoC (BIG/LITTLE/G3D)
        var socTemp: Float? = null
        val thermalDir = File("/sys/class/thermal")
        thermalDir.listFiles { f -> f.name.startsWith("thermal_zone") }?.forEach { zone ->
            if (socTemp != null) return@forEach
            val type = readString("${zone.absolutePath}/type")?.lowercase() ?: ""
            if (type.contains("big") || type.contains("cpu") || type.contains("soc") || type.contains("ap")) {
                val raw = readInt("${zone.absolutePath}/temp")
                if (raw != null && raw > 0) {
                    socTemp = if (raw > 1000) raw / 1000f else raw / 10f
                }
            }
        }
        return ThermalSnapshot(socTempCelsius = socTemp, kernelVersion = kernelVer)
    }

    // --- Operacoes de Escrita ---

    fun setCpuGovernor(policyId: Int, governor: String): Boolean {
        if (governor.trim() in UNSAFE_EXYNOS_GOVERNORS) return false
        return writeSysfs("$CPUFREQ_BASE/policy$policyId/scaling_governor", governor.trim())
    }

    fun setCpuFreqLimits(policyId: Int, minKhz: Int, maxKhz: Int): Boolean {
        val safeMin = minKhz.coerceAtMost(maxKhz)
        val safeMax = maxKhz.coerceAtLeast(minKhz)
        val curMin = readInt("$CPUFREQ_BASE/policy$policyId/scaling_min_freq") ?: 0
        // No cpufreq do Linux, se o novo maximo for menor que o minimo atual, reduz min antes de reduzir max
        return if (safeMax < curMin) {
            val okMin = writeSysfs("$CPUFREQ_BASE/policy$policyId/scaling_min_freq", safeMin.toString())
            val okMax = writeSysfs("$CPUFREQ_BASE/policy$policyId/scaling_max_freq", safeMax.toString())
            okMin && okMax
        } else {
            val okMax = writeSysfs("$CPUFREQ_BASE/policy$policyId/scaling_max_freq", safeMax.toString())
            val okMin = writeSysfs("$CPUFREQ_BASE/policy$policyId/scaling_min_freq", safeMin.toString())
            okMax && okMin
        }
    }

    fun setGpuFreqLimits(minKhz: Int, maxKhz: Int): Boolean {
        val safeMin = minKhz.coerceAtMost(maxKhz)
        val safeMax = maxKhz.coerceAtLeast(minKhz)
        val curMin = readInt("$MALI_BASE/dvfs_min_lock") ?: 0
        return if (safeMax < curMin) {
            val okMin = writeSysfs("$MALI_BASE/dvfs_min_lock", safeMin.toString())
            val okMax = writeSysfs("$MALI_BASE/dvfs_max_lock", safeMax.toString())
            okMin && okMax
        } else {
            val okMax = writeSysfs("$MALI_BASE/dvfs_max_lock", safeMax.toString())
            val okMin = writeSysfs("$MALI_BASE/dvfs_min_lock", safeMin.toString())
            okMax && okMin
        }
    }

    fun setVoltageOffsetMv(domainId: String, offsetMv: Int): Boolean {
        val clamped = offsetMv.coerceIn(-100, 25)
        // Arredonda para o degrau fisico mais proximo do PMIC Exynos 9610 (6250 uV = 6.25 mV)
        val pmicSteps = ((clamped * 1000.0) / 6250.0).roundToInt()
        val alignedUv = pmicSteps * 6250
        return writeSysfs("$EXYNOS_UV_BASE/$domainId", alignedUv.toString())
    }

    fun setChargeLimitEnabled(enabled: Boolean): Boolean {
        val v = if (enabled) "1" else "0"
        val okStore = writeSysfs("$BATTERY_BASE/store_mode", v)
        if (!enabled) {
            val slate = readInt("$BATTERY_BASE/batt_slate_mode") ?: 0
            if (slate == 1) {
                val okSlate = writeSysfs("$BATTERY_BASE/batt_slate_mode", "0")
                return okStore || okSlate
            }
        }
        return okStore
    }

    private fun writeSysfs(path: String, value: String): Boolean {
        val file = File(path)
        if (file.exists() && file.canWrite()) {
            return runCatching {
                file.writeText(value)
                true
            }.getOrDefault(false)
        }

        if (isSuAvailable()) {
            return runCatching {
                val safeValue = value.replace(Regex("[^a-zA-Z0-9_\\- ]"), "")
                val proc = ProcessBuilder("su", "-c", "printf '%s' '$safeValue' > '$path'")
                    .redirectErrorStream(true)
                    .start()
                proc.waitFor() == 0
            }.getOrDefault(false)
        }

        return false
    }

    private fun normalizeCurrentToMa(raw: Int): Float {
        if (raw == Int.MIN_VALUE) return 0f
        // Se magnitude > 10000, o valor esta em microamperes (uA)
        return if (abs(raw) > 10_000) raw / 1000f else raw.toFloat()
    }

    private fun readString(path: String): String? =
        runCatching { File(path).takeIf { it.canRead() }?.readText() }.getOrNull()

    private fun readInt(path: String): Int? =
        readString(path)?.trim()?.lineSequence()?.firstOrNull()?.trim()?.toIntOrNull()

    private fun readIntList(path: String): List<Int> =
        readString(path)
            ?.trim()
            ?.split(Regex("\\s+"))
            ?.mapNotNull { it.toIntOrNull() }
            ?: emptyList()
}
