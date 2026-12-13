package br.com.a50os.hwcontrol.data

import android.content.Context
import br.com.a50os.hwcontrol.model.UndervoltTestSession
import br.com.a50os.hwcontrol.service.HwSafetyService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Controlador em nivel de processo para garantir que o teste temporario de 30s de undervolt
 * nunca seja cancelado caso o usuario feche ou minimize a tela do app.
 */
object UndervoltTestController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var timerJob: Job? = null

    private val _session = MutableStateFlow(UndervoltTestSession())
    val session: StateFlow<UndervoltTestSession> = _session.asStateFlow()

    private val _pendingOffsets = MutableStateFlow<Map<String, Int>>(emptyMap())
    val pendingOffsets: StateFlow<Map<String, Int>> = _pendingOffsets.asStateFlow()

    private val _lastEventBanner = MutableStateFlow<String?>(null)
    val lastEventBanner: StateFlow<String?> = _lastEventBanner.asStateFlow()

    fun initIfEmpty(context: Context) {
        if (_pendingOffsets.value.isEmpty()) {
            _pendingOffsets.value = SettingsStore(context.applicationContext).getSavedVoltageOffsets()
        }
    }

    fun setPendingOffset(domainId: String, offsetMv: Int) {
        if (_session.value.active) return // Bloqueia alteracoes durante teste ativo
        val clamped = offsetMv.coerceIn(-100, 25)
        _pendingOffsets.update { cur -> cur.toMutableMap().apply { put(domainId, clamped) } }
    }

    fun clearBanner() {
        _lastEventBanner.value = null
    }

    fun startTest(context: Context) {
        val appCtx = context.applicationContext
        initIfEmpty(appCtx)
        if (_session.value.active) return

        val snapshot = _pendingOffsets.value.toMap()
        timerJob?.cancel()
        timerJob = scope.launch {
            val repo = HardwareRepository(appCtx)
            var anyApplied = false
            snapshot.forEach { (domain, mv) ->
                if (repo.setVoltageOffsetMv(domain, mv)) {
                    anyApplied = true
                }
            }
            if (!anyApplied) {
                _lastEventBanner.value = "Interface /sys/kernel/exynos_uv não encontrada no kernel atual"
                return@launch
            }

            HwSafetyService.start(appCtx)
            _session.value = UndervoltTestSession(
                active = true,
                secondsRemaining = 30,
                testedOffsetsMv = snapshot
            )

            for (sec in 29 downTo 0) {
                delay(1_000L)
                _session.update { it.copy(secondsRemaining = sec) }
                HwSafetyService.updateSeconds(appCtx, sec)
            }

            performRevert(appCtx, "Tempo esgotado — voltagens revertidas por segurança")
        }
    }

    fun confirmTest(context: Context) {
        val appCtx = context.applicationContext
        val current = _session.value
        if (!current.active) return
        timerJob?.cancel()
        SettingsStore(appCtx).saveVoltageOffsets(current.testedOffsetsMv)
        _session.value = UndervoltTestSession()
        HwSafetyService.stop(appCtx)
        _lastEventBanner.value = "Undervolt confirmado e salvo com segurança!"
    }

    fun revertTest(context: Context, message: String = "Teste cancelado — voltagens restauradas") {
        val appCtx = context.applicationContext
        timerJob?.cancel()
        scope.launch {
            performRevert(appCtx, message)
        }
    }

    fun resetAllToZero(context: Context) {
        val appCtx = context.applicationContext
        timerJob?.cancel()
        val zeros = mapOf("cpu_cl0" to 0, "cpu_cl1" to 0, "gpu" to 0)
        _pendingOffsets.value = zeros
        _session.value = UndervoltTestSession()
        HwSafetyService.stop(appCtx)
        scope.launch {
            SettingsStore(appCtx).saveVoltageOffsets(zeros)
            val repo = HardwareRepository(appCtx)
            zeros.keys.forEach { repo.setVoltageOffsetMv(it, 0) }
            _lastEventBanner.value = "Voltagens resetadas para 0 mV (padrão de fábrica)"
        }
    }

    private fun performRevert(appCtx: Context, message: String) {
        val safe = SettingsStore(appCtx).getSavedVoltageOffsets()
        val repo = HardwareRepository(appCtx)
        safe.forEach { (domain, mv) ->
            repo.setVoltageOffsetMv(domain, mv)
        }
        _pendingOffsets.value = safe
        _session.value = UndervoltTestSession()
        HwSafetyService.stop(appCtx)
        _lastEventBanner.value = message
    }
}
