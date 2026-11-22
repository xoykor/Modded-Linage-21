# A50OS — Modded LineageOS 21 (Android 14) + Custom Kernel 4.14.113-UV+ + Camera2 RAW

Sistema operacional customizado, enxuto e otimizado para o **Samsung Galaxy A50 (`SM-A505GT`, Exynos 9610, Binário U9 `A505GTUBS9CWA1`)**, compilado do código-fonte com controle nativo de hardware (Undervolt CPU/GPU via ACPM IPC), Camera2 RAW (`.DNG`) desbloqueado no HAL e câmera inteligente dedicata.

---

## 📦 O que está incluído neste projeto

### 1. Sistema Operacional (`A50OS-Lineage21-system.tar.zst`)
- **Base:** LineageOS 21.0 (Android 14, 64-bit Binder) compilado do zero (`lineage_arm64_bgN`).
- **Google Play Services & Play Store:** MindTheGapps 14.0 (`arm64`) integrado nativamente.
- **Debloat:** Sem aplicativos desnecessários pré-instalados.
- **`A50 HwControl` Embutido (`priv-app`):** Aplicativo de sistema assinado com a chave de plataforma da ROM.

### 2. Kernel Customizado (`A50OS-Kernel-4.14.113-StockBase-UV.tar`)
- **Versão:** `Linux 4.14.113-A50OS-UV+` (baseado na árvore oficial Samsung Android 11 `A505GT`, compilado com `clang-4639204` + `aarch64-linux-android-4.9` e assinatura criptográfica FIPS FMP `scripts/fmp/ELF.py`).
- **Driver de Undervolt Hardware (`kernel/exynos_uv_sysfs.c`):**
  - Expõe `/sys/kernel/exynos_uv/cpu_cl0` (Little `Cortex-A53`), `/sys/kernel/exynos_uv/cpu_cl1` (Big `Cortex-A73`) e `/sys/kernel/exynos_uv/gpu` (`Mali-G72 MP3`).
  - Comunica diretamente com o PMIC **S2MPU08** via **Exynos ACPM DVFS (`cal_dfs_set_volt_margin`)** em passos reais de `6,25 mV` (`6250 µV`), com trava de segurança no código do kernel em `-100 mV .. +25 mV`.
- **Governadores de CPU extras:** `powersave`, `conservative`, `ondemand`, `schedutil` e `performance`.
- **Rede & Memória:** Algoritmo de congestionamento **Google TCP BBR** ativo por padrão e compressão **LZ4** (`CONFIG_CRYPTO_LZ4=y`).
- **Segurança & Boot:** Knox RKP, TIMA, DEFEX, PROCA e FIVE desativados; SELinux configurado em modo Permissivo para permitir acesso direto aos nós de telemetria e undervolt.

### 3. Partição Vendor Modificada + Boot Limpo (`A50OS-Final-VendorRAW-UpParam.tar`)
- **Desbloqueio Camera2 RAW (`.DNG`) & `LEVEL_FULL`:**
  - Patch binário ARM32 (`vendor-patches/mod32.S`) e ARM64 (`vendor-patches/mod64.S`) aplicado em `/vendor/lib/libexynoscamera3.so` e `/vendor/lib64/libexynoscamera3.so`.
  - Eleva o suporte Camera2 de `LIMITED` para **`FULL`** e habilita as capacidades `RAW`, `ManualSensor`, `ManualPostProcessing` e `BurstCapture` nos sensores principal (`S5K2X5` 25 MP) e frontal (`IMX576` 25 MP), ignorando o sensor auxiliar de profundidade (`GC5035`).
- **Identidade Oficial `Galaxy A50` (`SM-A505GT`):**
  - Regras `resetprop_phh` em `vendor-patches/init.exynos9610.rc` configuram `brand=samsung`, `model=SM-A505GT`, `device=a50`, `name=a50dtvvj` e `marketing_name="Galaxy A50"` em todas as partições para reconhecimento no **Google Find My Device** e Conta Google.
- **Blindagem contra Reset de Fábrica:**
  - Cópia assinada de `/vendor/etc/A50HwControl.apk` montada automaticamente via `mount bind` sobre `/system/system_ext/priv-app/A50HwControl/A50HwControl.apk` em todo boot.
- **Boot Visual Limpo (`up_param.bin`):**
  - Telas de aviso laranja/vermelha de bootloader desbloqueado (`svb_orange.jpg` e `booting_warning.jpg`) substituídas pelo logo original do Samsung Galaxy A50 em fundo preto.

---

## 📱 Aplicativos Dedicados (`apps/`)

### 1. `A50 HwControl` (`apps/a50-hwcontrol/`)
- **Ícone Adaptativo:** *Silicon Die* do Exynos 9610.
- **Dashboard:** Frequências e uso por núcleo (Little/Big), clock e carga da GPU Mali-G72, temperaturas das zonas térmicas e uso de RAM.
- **CPU & GPU:** Escolha de governador e limites de frequência mínima/máxima por cluster e na GPU.
- **Undervolt Seguro:**
  - 3 Presets rápidos (**Seguro `-25 mV`**, **Frio `-35 mV`**, **Forte `-50 mV`**) com arredondamento automático para o passo real do PMIC (`6,25 mV`).
  - **Teste de 30s** obrigatório antes de salvar no boot + **Bootloop Failsafe** (`BootFailsafeReceiver`) que zera as margens caso o aparelho reinicie durante um teste.
- **Bateria:** Corrente em tempo real (`+mA` carregando / `-mA` descarregando), potência em **Watts**, saúde real da bateria (`ASOC %`), ciclos, tensão, temperatura e trava de limite de carga.

### 2. `A50 ProCam` (`apps/a50-procam/`)
- **Ícone Adaptativo:** Câmera Profissional com lente multi-elementos.
- **Modos `AUTO+` e `PRO`:**
  - **Auto-ISO inteligente em malha fechada + Ganho Tonemap no ISP (até equivalente a `ISO 12800`):** ao aumentar a velocidade do obturador (`1/10s` até `1/8000s`), o ISO sobe automaticamente junto com uma curva de ganho linear e rolloff suave no ISP (`TONEMAP_MODE_CONTRAST_CURVE`) para manter a imagem clara mesmo em velocidades altas.
  - **Captura `RAW (.DNG) + JPEG`:** corrige em memória o cabeçalho TIFF/DNG do quadro TetraCell 2×2 hardware-binned (`2880 × 2156` de 10 bits, `BlackLevel = 64`, `Orientation = 6/8`, `ActiveArea` e `OpcodeList2 GainMap`).
  - **Ferramentas de Visor:** Proporções reais (`4:3`, `16:9`, `1:1`, `Full`), Zoom digital real via hardware (`1x`, `2x`, `4x`), Histograma de luminância ao vivo com alerta de estouro de altas luzes, Nível de horizonte 3D por giroscópio/acelerômetro e grade dos terços.

---

## 🚀 Como Instalar via Odin4 (Linux)

Todos os arquivos compilados prontos para flash estão disponíveis na aba **[Releases](https://github.com/xoykor/Modded-Linage-21/releases)**.

### 1. Descompactar o `A50OS-Lineage21-system.tar.zst`
```bash
unzstd A50OS-Lineage21-system.tar.zst
# Gera o arquivo A50OS-Lineage21-system.tar (3.0 GB)
```

### 2. Entrar em Modo Download no Galaxy A50
1. Desligue o celular.
2. Segure **Volume Cima + Volume Baixo** juntos e conecte o cabo USB no PC.
3. Aperte **Volume Cima** uma vez para confirmar o Modo Download.

### 3. Passar o Sistema + Kernel + Vendor/UpParam + Vbmeta com o `odin4`
```bash
# Flash completo (Sistema + Kernel UV + Vendor RAW + Boot Limpo + Vbmeta):
odin4 \
  -a A50OS-Kernel-4.14.113-StockBase-UV.tar \
  -s A50OS-Lineage21-system.tar \
  -u A50OS-Final-VendorRAW-UpParam.tar \
  -c vbmeta_disabled.tar
```
*(Se estiver instalando pela primeira vez vindo da ROM Stock da Samsung, entre no Recovery e faça `Wipe data/factory reset`).*

### 4. Instalar a Câmera (`A50 ProCam`) via ADB
```bash
adb install -r A50ProCam.apk
```

---

## 🛟 Recuperação de Emergência (Voltar Boot / Vendor para Stock U9 `A505GTUBS9CWA1`)
Na aba **[Releases](https://github.com/xoykor/Modded-Linage-21/releases)** também estão anexados os pacotes originais da Samsung (`A505GTUBS9CWA1`) caso queira reverter o kernel ou a partição vendor em segundos:
```bash
# Reverter apenas o kernel para o Stock original Samsung:
odin4 -a stock_boot_and_dt_A505GTUBS9CWA1.tar

# Reverter a partição vendor e o logo de boot para o Stock original Samsung:
odin4 -u stock_vendor_A505GTUBS9CWA1.tar -c stock_up_param_A505GTUBS9CWA1.tar
```
