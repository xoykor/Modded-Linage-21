package br.com.a50os.hwcontrol.data

import android.annotation.SuppressLint
import android.content.Context

@SuppressLint("ApplySharedPref")
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("a50_hwcontrol_prefs", Context.MODE_PRIVATE)

    var applyOnBoot: Boolean
        get() = prefs.getBoolean("apply_on_boot", false)
        set(value) {
            prefs.edit().putBoolean("apply_on_boot", value).commit()
        }

    var bootFailsafeTripped: Boolean
        get() = prefs.getBoolean("boot_failsafe_tripped", false)
        set(value) {
            // commit() sincrono garante gravacao imediata em disco antes de mexer nas voltagens
            prefs.edit().putBoolean("boot_failsafe_tripped", value).commit()
        }

    fun getSavedVoltageOffsets(): Map<String, Int> = mapOf(
        "cpu_cl0" to prefs.getInt("uv_cpu_cl0", 0),
        "cpu_cl1" to prefs.getInt("uv_cpu_cl1", 0),
        "gpu" to prefs.getInt("uv_gpu", 0)
    )

    fun saveVoltageOffsets(offsets: Map<String, Int>) {
        prefs.edit().apply {
            offsets.forEach { (domain, mv) ->
                putInt("uv_$domain", mv.coerceIn(-100, 25))
            }
        }.commit()
    }

    fun saveCpuPolicy(policyId: Int, governor: String, minKhz: Int, maxKhz: Int) {
        prefs.edit()
            .putString("cpu_${policyId}_gov", governor)
            .putInt("cpu_${policyId}_min", minKhz)
            .putInt("cpu_${policyId}_max", maxKhz)
            .commit()
    }

    fun getSavedCpuGovernor(policyId: Int): String? = prefs.getString("cpu_${policyId}_gov", null)
    fun getSavedCpuMin(policyId: Int): Int = prefs.getInt("cpu_${policyId}_min", -1)
    fun getSavedCpuMax(policyId: Int): Int = prefs.getInt("cpu_${policyId}_max", -1)
}
