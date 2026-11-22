package br.com.a50os.hwcontrol;

/**
 * Contrato AIDL para o servico privilegiado (hwcontrol-hal) na ROM customizada do Galaxy A50.
 * Permite controlar CPU, GPU, Undervolt e protecao de carga sem expor root (su) no sistema.
 */
interface IHwControlService {
    int getApiVersion();

    boolean setCpuGovernor(int policyId, String governor);
    boolean setCpuFreqLimits(int policyId, int minKhz, int maxKhz);

    boolean setGpuFreqLimits(int minKhz, int maxKhz);
    boolean setGpuGovernor(String governor);

    /**
     * Aplica offset de undervolt (em microvolts, ex: -50000 para -50 mV)
     * em um dominio do Exynos 9610: "cpu_cl0", "cpu_cl1", "gpu".
     */
    boolean setVoltageOffsetUv(String domain, int offsetUv);

    /**
     * Aplica tabela individual de voltagens (em uV) para um dominio.
     */
    boolean setVoltageTableUv(String domain, in int[] freqsKhz, in int[] voltagesUv);

    /**
     * Limite de carga (store_mode / batt_slate_mode) para preservar saude da bateria.
     */
    boolean setChargeLimitEnabled(boolean enabled);

    /**
     * Retorna leitura de nos protegidos como fg_asoc (saude real do fuel gauge Samsung) e fg_cycle.
     */
    int getBatteryAsocPercent();
    int getBatteryCycleCount();
}
