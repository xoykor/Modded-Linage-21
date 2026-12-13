package br.com.a50os.hwcontrol.receiver

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import br.com.a50os.hwcontrol.data.HardwareRepository
import br.com.a50os.hwcontrol.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Aplica perfis salvos 30 segundos apos o boot via AlarmManager (sem bloquear goAsync por 40s).
 * Se o aparelho travar/reiniciar durante a aplicacao, o failsafe desativa o applyOnBoot
 * automaticamente no proximo boot para impedir bootloop por undervolt agressivo.
 */
class BootFailsafeReceiver : BroadcastReceiver() {

    companion object {
        private const val ACTION_BOOT_APPLY_STEP = "br.com.a50os.hwcontrol.action.BOOT_APPLY_STEP"
        private const val ACTION_BOOT_CLEAR_FAILSAFE = "br.com.a50os.hwcontrol.action.BOOT_CLEAR_FAILSAFE"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val store = SettingsStore(context)
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> {
                if (!store.applyOnBoot) return

                // Se o boot anterior travou antes de limpar a flag, aborta e desativa applyOnBoot
                if (store.bootFailsafeTripped) {
                    store.applyOnBoot = false
                    store.bootFailsafeTripped = false
                    return
                }

                // Agenda passo de aplicacao para +30s (executa em <20ms, sem timeout de goAsync)
                scheduleStep(context, ACTION_BOOT_APPLY_STEP, 30_000L, requestCode = 101)
            }

            ACTION_BOOT_APPLY_STEP -> {
                if (!store.applyOnBoot || store.bootFailsafeTripped) return

                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val repo = HardwareRepository(context)
                        if (!repo.detectAccessMode().canWrite) return@launch

                        // Marca failsafe em disco antes de escrever no kernel
                        store.bootFailsafeTripped = true

                        listOf(0, 4).forEach { policyId ->
                            store.getSavedCpuGovernor(policyId)?.let { gov ->
                                val safeGov = if (gov in HardwareRepository.UNSAFE_EXYNOS_GOVERNORS) "schedutil" else gov
                                repo.setCpuGovernor(policyId, safeGov)
                            }
                            val min = store.getSavedCpuMin(policyId)
                            val max = store.getSavedCpuMax(policyId)
                            if (min > 0 && max >= min) {
                                repo.setCpuFreqLimits(policyId, min, max)
                            }
                        }

                        store.getSavedVoltageOffsets().forEach { (domain, mv) ->
                            if (mv != 0) {
                                repo.setVoltageOffsetMv(domain, mv)
                            }
                        }

                        // Agenda limpeza da flag 10s depois; se sobreviver, perfil esta estavel
                        scheduleStep(context, ACTION_BOOT_CLEAR_FAILSAFE, 10_000L, requestCode = 102)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            ACTION_BOOT_CLEAR_FAILSAFE -> {
                store.bootFailsafeTripped = false
            }
        }
    }

    private fun scheduleStep(context: Context, action: String, delayMs: Long, requestCode: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val stepIntent = Intent(context, BootFailsafeReceiver::class.java).apply {
            this.action = action
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            stepIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + delayMs,
            pi
        )
    }
}
