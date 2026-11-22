package br.com.a50os.hwcontrol.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import br.com.a50os.hwcontrol.data.HardwareRepository
import br.com.a50os.hwcontrol.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Aplica perfis salvos apenas 30 segundos apos o boot completo.
 * Se o aparelho travar/reiniciar durante a aplicacao, o failsafe desativa o applyOnBoot
 * automaticamente para impedir bootloop por undervolt agressivo.
 */
class BootFailsafeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val store = SettingsStore(context)
        if (!store.applyOnBoot) return

        // Se o boot anterior travou no meio da aplicacao, aborta e desativa applyOnBoot
        if (store.bootFailsafeTripped) {
            store.applyOnBoot = false
            store.bootFailsafeTripped = false
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                delay(30_000L)
                val repo = HardwareRepository(context)
                if (!repo.detectAccessMode().canWrite) return@launch

                store.bootFailsafeTripped = true

                listOf(0, 4).forEach { policyId ->
                    store.getSavedCpuGovernor(policyId)?.let { gov ->
                        repo.setCpuGovernor(policyId, gov)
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

                // Se sobreviveu 10s apos aplicar, considera estavel e limpa a flag
                delay(10_000L)
                store.bootFailsafeTripped = false
            } finally {
                pendingResult.finish()
            }
        }
    }
}
