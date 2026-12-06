package app.entitled.launcher.data.system

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.text.format.DateFormat
import android.util.Log
import app.entitled.launcher.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class PlugType(val label: String) {
    NONE("Battery"),
    AC("AC Charger"),
    USB("USB"),
    WIRELESS("Wireless"),
    DOCK("Dock")
}

enum class BatteryFlowState(val label: String) {
    CHARGING("Charging"),
    PLUGGED_DRAINING("Plugged in · Draining"),
    PLUGGED_HOLDING("Plugged in · Holding"),
    FULL("Full"),
    DISCHARGING("On Battery")
}

enum class ThermalLevel(val label: String) {
    COOL("Cool"),
    WARM("Warm"),
    HOT("Hot"),
    THROTTLING("Throttling"),
    CRITICAL("Critical")
}

data class PowerSnapshot(
    val level: Int = -1,
    val voltageVolts: Double = 0.0,
    val temperatureC: Double = 0.0,
    val healthLabel: String = "Unknown",
    val plugType: PlugType = PlugType.NONE,
    val osChargingStatus: Int = BatteryManager.BATTERY_STATUS_UNKNOWN,
    val flowState: BatteryFlowState = BatteryFlowState.DISCHARGING,
    /** Positive = power flowing INTO battery (charging); Negative = power flowing OUT (draining). */
    val batteryFlowWatts: Double = 0.0,
    val batteryFlowAvgWatts: Double = 0.0,
    val currentNowMa: Double = 0.0,
    val currentAvgMa: Double = 0.0,
    val hasLiveCurrent: Boolean = false,
    /** USB/charger input watts (exact if sysfs readable, otherwise estimated when plugged in). */
    val inputWatts: Double? = null,
    val isInputEstimated: Boolean = false,
    /** Total headset power draw in watts (exact when unplugged or sysfs readable, otherwise estimated). */
    val headsetDrawWatts: Double? = null,
    val isDrawEstimated: Boolean = false,
    /** Negotiated charger rating from ACTION_BATTERY_CHANGED extras. */
    val chargerMaxWatts: Double? = null,
    val chargerMaxVolts: Double? = null,
    val chargerMaxAmps: Double? = null,
    val isWeakCharger: Boolean = false,
    val chargeCounterMah: Int? = null,
    val estimatedFullMah: Int? = null,
    val cycleCount: Int? = null,
    /** Estimated minutes to full (when charging) or to empty (when draining), or null if unavailable. */
    val estimatedMinutes: Int? = null,
    val isEstimateToFull: Boolean = false,
    /** Recent batteryFlowWatts samples for sparkline. */
    val flowHistoryWatts: List<Float> = emptyList()
) {
    val isPluggedIn: Boolean get() = plugType != PlugType.NONE
}

data class NetworkSnapshot(
    val isConnected: Boolean = false,
    val isWifi: Boolean = false,
    val ssid: String? = null,
    val rssiDbm: Int? = null,
    val signalBars: Int = 0,
    val linkSpeedMbps: Int? = null,
    val frequencyMhz: Int? = null,
    val wifiStandardLabel: String? = null,
    val localIp: String? = null,
    val gatewayIp: String? = null,
    val routerPingMs: Int? = null,
    val internetPingMs: Int? = null,
    val isPinging: Boolean = false
) {
    val bandLabel: String?
        get() = when (val f = frequencyMhz) {
            null -> null
            in 2400..2500 -> "2.4 GHz"
            in 4900..5900 -> "5 GHz"
            in 5925..7125 -> "6 GHz"
            else -> "${f} MHz"
        }

    val signalQualityLabel: String
        get() = when (val r = rssiDbm) {
            null -> "Offline"
            in -55..0 -> "Excellent"
            in -67..-56 -> "Good"
            in -75..-68 -> "Fair"
            else -> "Weak"
        }
}

data class MemorySnapshot(
    val usedBytes: Long = 0L,
    val availableBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val isLowMemory: Boolean = false
)

data class ThermalSnapshot(
    val level: ThermalLevel = ThermalLevel.COOL,
    val headroomFraction: Float? = null,
    val batteryTempC: Double = 0.0
)

data class HardwareSnapshot(
    val gpuTempC: Double? = null,
    val gpuBusyPercent: Int? = null,
    val gpuClockMhz: Int? = null,
    val gpuMaxClockMhz: Int? = null,
    val gpuThermalThrottleLevel: Int? = null,
    val cpuCurMaxGhz: Double? = null,
    val cpuMaxGhz: Double? = null,
    val cpuCoreCount: Int = 0
)

data class ClockSnapshot(
    val timeText: String = "",
    val dateText: String = ""
)

data class DeviceTelemetry(
    val power: PowerSnapshot = PowerSnapshot(),
    val network: NetworkSnapshot = NetworkSnapshot(),
    val memory: MemorySnapshot = MemorySnapshot(),
    val thermal: ThermalSnapshot = ThermalSnapshot(),
    val hardware: HardwareSnapshot = HardwareSnapshot(),
    val clock: ClockSnapshot = ClockSnapshot(),
    val updatedAtMs: Long = 0L
)

class DeviceMonitor(private val context: Context) {
    companion object {
        private const val TAG = "DeviceMonitor"
        private const val HISTORY_MAX = 40
        private const val DEFAULT_UNPLUGGED_DRAW_WATTS = 5.2
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private val baselineFile = File(context.filesDir, "power_baseline_w.txt")
    private val _telemetry = MutableStateFlow(DeviceTelemetry())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val flowHistory = ArrayDeque<Float>(HISTORY_MAX)
    private val recentCurrentMaSamples = ArrayDeque<Double>(12)
    private var lastPlugType: PlugType? = null
    private var lastBatteryIntent: Intent? = null
    private var pollingJob: Job? = null
    private var pingJob: Job? = null
    private var receiverRegistered = false
    private var loggedDiagnosticOnce = false
    private var sysfsChecked = false
    private var sysfsUsbCurrentPath: File? = null
    private var sysfsUsbVoltagePath: File? = null

    /**
     * Learned sign multiplier for BatteryManager.BATTERY_PROPERTY_CURRENT_NOW:
     * +1 means Android standard (positive = charging, negative = discharging).
     * -1 means inverted HAL (negative = charging, positive = discharging).
     */
    @Volatile
    private var currentSignMultiplier: Int? = null

    /** Smoothed unplugged headset draw in watts, persisted across restarts. */
    @Volatile
    private var learnedUnpluggedDrawWatts: Double? = loadBaselineDraw()

    @Volatile
    private var highFrequencyMode = false

    @Volatile
    private var lastThermalHeadroomAtMs = 0L

    @Volatile
    private var cachedThermalHeadroom: Float? = null

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                lastBatteryIntent = intent
                scope.launch { sampleOnce(recordHistory = false) }
            }
        }
    }

    fun startMonitoring() {
        if (!receiverRegistered) {
            val sticky = runCatching {
                context.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }.getOrNull()
            if (sticky != null) lastBatteryIntent = sticky
            receiverRegistered = true
        }

        if (pollingJob?.isActive == true) return
        pollingJob = scope.launch {
            sampleOnce(recordHistory = true)
            while (isActive) {
                delay(if (highFrequencyMode) 1500L else 5000L)
                sampleOnce(recordHistory = true)
            }
        }
    }

    fun stopMonitoring() {
        pollingJob?.cancel()
        pollingJob = null
        pingJob?.cancel()
        pingJob = null
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(batteryReceiver) }
            receiverRegistered = false
        }
    }

    fun setHighFrequency(enabled: Boolean) {
        val changed = highFrequencyMode != enabled
        highFrequencyMode = enabled
        if (enabled && changed) {
            scope.launch { sampleOnce(recordHistory = true) }
            refreshPing()
        }
    }

    fun refreshNow() {
        scope.launch { sampleOnce(recordHistory = true) }
        refreshPing()
    }

    fun refreshPing() {
        if (pingJob?.isActive == true) return
        pingJob = scope.launch {
            val curNet = _telemetry.value.network
            if (!curNet.isConnected) return@launch
            _telemetry.value = _telemetry.value.copy(network = curNet.copy(isPinging = true))

            val gateway = curNet.gatewayIp
            val routerMs = if (!gateway.isNullOrBlank()) measureHostPingMs(gateway) else null
            val internetMs = measureTcpPingMs("1.1.1.1", 443) ?: measureTcpPingMs("8.8.8.8", 443)

            val latest = _telemetry.value
            _telemetry.value = latest.copy(
                network = latest.network.copy(
                    routerPingMs = routerMs,
                    internetPingMs = internetMs,
                    isPinging = false
                )
            )
        }
    }

    private suspend fun sampleOnce(recordHistory: Boolean) {
        val intent = lastBatteryIntent ?: runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val power = readPower(intent, recordHistory)
        val network = readNetwork(_telemetry.value.network)
        val memory = readMemory()
        val thermal = readThermal(power.temperatureC)
        val hardware = readHardware()
        val clock = readClock()

        val updated = DeviceTelemetry(
            power = power,
            network = network,
            memory = memory,
            thermal = thermal,
            hardware = hardware,
            clock = clock,
            updatedAtMs = System.currentTimeMillis()
        )
        if (BuildConfig.DEBUG && _telemetry.value.updatedAtMs == 0L) {
            Log.d(
                TAG,
                "Snapshot: flow=${String.format(Locale.US, "%.2f", power.batteryFlowWatts)}W (${power.flowState}), " +
                    "gpuTemp=${hardware.gpuTempC}C gpuBusy=${hardware.gpuBusyPercent}% gpuClk=${hardware.gpuClockMhz}/${hardware.gpuMaxClockMhz}MHz " +
                    "cpuClk=${hardware.cpuCurMaxGhz}/${hardware.cpuMaxGhz}GHz (${hardware.cpuCoreCount}c), " +
                    "net=${network.isConnected} rssi=${network.rssiDbm} speed=${network.linkSpeedMbps}Mbps ip=${network.localIp}, " +
                    "mem=${memory.usedBytes / 1048576}/${memory.totalBytes / 1048576}MB, " +
                    "thermal=${thermal.level} headroom=${thermal.headroomFraction}"
            )
        }
        _telemetry.value = updated
    }

    private fun readPower(intent: Intent?, recordHistory: Boolean): PowerSnapshot {
        val rawLevel = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val rawScale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val level = if (rawLevel >= 0 && rawScale > 0) {
            ((rawLevel * 100f) / rawScale).roundToInt().coerceIn(0, 100)
        } else {
            batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 } ?: -1
        }

        val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val voltageVolts = if (voltageMv > 100) voltageMv / 1000.0 else if (voltageMv > 0) voltageMv.toDouble() else 3.85
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = tempTenths / 10.0

        val osStatus = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val healthCode = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
            ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val healthLabel = when (healthCode) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            else -> "Normal"
        }

        val pluggedBits = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val plugType = when {
            (pluggedBits and BatteryManager.BATTERY_PLUGGED_AC) != 0 -> PlugType.AC
            (pluggedBits and BatteryManager.BATTERY_PLUGGED_USB) != 0 -> PlugType.USB
            (pluggedBits and BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0 -> PlugType.WIRELESS
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                (pluggedBits and BatteryManager.BATTERY_PLUGGED_DOCK) != 0 -> PlugType.DOCK
            pluggedBits != 0 -> PlugType.USB
            else -> PlugType.NONE
        }
        val isPlugged = plugType != PlugType.NONE

        // Negotiated charger rating (hidden/standard BatteryService extras present on AOSP & Horizon OS)
        val maxChargingCurrentUa = intent?.getIntExtra("max_charging_current", -1) ?: -1
        val maxChargingVoltageUv = intent?.getIntExtra("max_charging_voltage", -1) ?: -1
        val chargerMaxAmps = if (isPlugged && maxChargingCurrentUa > 0) maxChargingCurrentUa / 1_000_000.0 else null
        val chargerMaxVolts = if (isPlugged && maxChargingVoltageUv > 0) maxChargingVoltageUv / 1_000_000.0 else null
        val chargerMaxWatts = if (chargerMaxAmps != null && chargerMaxVolts != null) chargerMaxAmps * chargerMaxVolts else null

        val osWeakCharger = intent?.let {
            it.getBooleanExtra("weak_charger", false) ||
                it.getBooleanExtra("is_weak_charger", false)
        } ?: false

        val cycleCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            intent?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)?.takeIf { it >= 0 }
        } else {
            null
        }

        val rawCurrentNow = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val rawCurrentAvg = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
        val rawChargeCounter = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val rawEnergyCounter = batteryManager.getLongProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER)
        val osChargeTimeMs = runCatching { batteryManager.computeChargeTimeRemaining() }.getOrDefault(-1L)

        if (!loggedDiagnosticOnce && BuildConfig.DEBUG) {
            loggedDiagnosticOnce = true
            val extraDump = intent?.extras?.keySet()?.joinToString(", ") { k ->
                @Suppress("DEPRECATION")
                "$k=${intent.extras?.get(k)}"
            } ?: "none"
            Log.d(
                TAG,
                "Power probe: level=$level%, V=${voltageMv}mV, temp=${tempC}C, plug=$plugType, status=$osStatus, " +
                    "currentNow=$rawCurrentNow, currentAvg=$rawCurrentAvg, chargeCounter=$rawChargeCounter, " +
                    "chargeTimeMs=$osChargeTimeMs, extras=[$extraDump]"
            )
        }

        val hasLiveCurrent = rawCurrentNow != Int.MIN_VALUE && rawCurrentNow != Int.MAX_VALUE && rawCurrentNow != 0
        val hasAvgCurrent = rawCurrentAvg != Int.MIN_VALUE && rawCurrentAvg != Int.MAX_VALUE && rawCurrentAvg != 0

        // Standard Android spec (verified on Meta Quest 2): positive = charging, negative = discharging.
        // Only flip polarity if we ever observe positive current while unplugged (physically impossible otherwise).
        val sampleForPolarity = if (hasLiveCurrent) rawCurrentNow else if (hasAvgCurrent) rawCurrentAvg else 0
        if (!isPlugged && sampleForPolarity != 0) {
            currentSignMultiplier = if (sampleForPolarity > 0) -1 else 1
        }
        val sign = currentSignMultiplier ?: 1

        if (lastPlugType != null && lastPlugType != plugType) {
            synchronized(recentCurrentMaSamples) { recentCurrentMaSamples.clear() }
        }
        lastPlugType = plugType

        val currentNowMa = if (hasLiveCurrent) toMilliamps(rawCurrentNow) * sign else 0.0
        val rollingAvgMa = if (hasLiveCurrent) {
            synchronized(recentCurrentMaSamples) {
                if (recentCurrentMaSamples.size >= 12) recentCurrentMaSamples.removeFirst()
                recentCurrentMaSamples.addLast(currentNowMa)
                recentCurrentMaSamples.average()
            }
        } else {
            0.0
        }
        val currentAvgMa = if (hasAvgCurrent) toMilliamps(rawCurrentAvg) * sign else rollingAvgMa

        val batteryFlowWatts = voltageVolts * (currentNowMa / 1000.0)
        val batteryFlowAvgWatts = voltageVolts * (currentAvgMa / 1000.0)

        // Learn real unplugged headset draw when on battery
        if (!isPlugged && hasLiveCurrent && abs(batteryFlowWatts) in 0.8..22.0) {
            val measured = abs(batteryFlowWatts)
            val prev = learnedUnpluggedDrawWatts
            val updated = if (prev == null) measured else (prev * 0.82 + measured * 0.18)
            learnedUnpluggedDrawWatts = updated
            if (recordHistory) saveBaselineDraw(updated)
        }

        val flowState = when {
            !isPlugged -> BatteryFlowState.DISCHARGING
            osStatus == BatteryManager.BATTERY_STATUS_FULL || (level >= 100 && abs(batteryFlowWatts) <= 0.35) ->
                BatteryFlowState.FULL
            hasLiveCurrent && batteryFlowWatts < -0.15 -> BatteryFlowState.PLUGGED_DRAINING
            hasLiveCurrent && batteryFlowWatts > 0.15 -> BatteryFlowState.CHARGING
            hasLiveCurrent -> BatteryFlowState.PLUGGED_HOLDING
            osStatus == BatteryManager.BATTERY_STATUS_CHARGING -> BatteryFlowState.CHARGING
            else -> BatteryFlowState.PLUGGED_HOLDING
        }

        // Check optional sysfs USB input nodes once (if OEM/ROM allows)
        val sysfsInputWatts = if (isPlugged) readSysfsUsbInputWatts() else null

        val inputWatts: Double?
        val isInputEstimated: Boolean
        val headsetDrawWatts: Double?
        val isDrawEstimated: Boolean

        if (!isPlugged) {
            inputWatts = 0.0
            isInputEstimated = false
            headsetDrawWatts = if (hasLiveCurrent) abs(batteryFlowWatts) else null
            isDrawEstimated = false
        } else if (sysfsInputWatts != null) {
            inputWatts = sysfsInputWatts
            isInputEstimated = false
            headsetDrawWatts = (sysfsInputWatts - batteryFlowWatts).coerceAtLeast(0.0)
            isDrawEstimated = false
        } else {
            val baselineDraw = learnedUnpluggedDrawWatts ?: DEFAULT_UNPLUGGED_DRAW_WATTS
            val cap = chargerMaxWatts?.takeIf { it > 0.5 }
            if (cap != null && batteryFlowWatts < -0.15) {
                // Plugged in & draining: charger is usually near its negotiated limit, and draw = input + |drain|
                inputWatts = cap
                isInputEstimated = true
                headsetDrawWatts = (cap - batteryFlowWatts).coerceAtLeast(baselineDraw)
                isDrawEstimated = true
            } else {
                val estInput = (baselineDraw + batteryFlowWatts).let { raw ->
                    if (cap != null) raw.coerceIn(0.0, cap) else raw.coerceAtLeast(0.0)
                }
                inputWatts = estInput
                isInputEstimated = true
                headsetDrawWatts = (estInput - batteryFlowWatts).coerceAtLeast(0.5)
                isDrawEstimated = true
            }
        }

        val isWeakCharger = isPlugged && (
            osWeakCharger ||
                flowState == BatteryFlowState.PLUGGED_DRAINING ||
                (chargerMaxWatts != null && chargerMaxWatts in 0.1..7.5)
            )

        val chargeCounterMah = if (rawChargeCounter != Int.MIN_VALUE && rawChargeCounter >= 200_000) {
            (rawChargeCounter / 1000.0).roundToInt()
        } else {
            null
        }
        val estimatedFullMah = if (chargeCounterMah != null && level in 5..100) {
            ((chargeCounterMah * 100.0) / level).roundToInt()
        } else {
            null
        }

        // Compute time-to-full or time-to-empty estimate
        var estMinutes: Int? = null
        var estToFull = false
        val rateMa = if (abs(currentAvgMa) > 30.0) currentAvgMa else currentNowMa
        if (flowState == BatteryFlowState.CHARGING) {
            estToFull = true
            if (osChargeTimeMs > 60_000L) {
                estMinutes = (osChargeTimeMs / 60_000L).toInt()
            } else if (chargeCounterMah != null && estimatedFullMah != null && rateMa > 50.0) {
                val remainingMah = (estimatedFullMah - chargeCounterMah).coerceAtLeast(0)
                estMinutes = ((remainingMah / rateMa) * 60.0).roundToInt().coerceIn(1, 24 * 60)
            }
        } else if (flowState == BatteryFlowState.DISCHARGING || flowState == BatteryFlowState.PLUGGED_DRAINING) {
            estToFull = false
            if (chargeCounterMah != null && rateMa < -50.0) {
                estMinutes = ((chargeCounterMah / abs(rateMa)) * 60.0).roundToInt().coerceIn(1, 48 * 60)
            }
        }

        if (recordHistory && hasLiveCurrent) {
            synchronized(flowHistory) {
                if (flowHistory.size >= HISTORY_MAX) flowHistory.removeFirst()
                flowHistory.addLast(batteryFlowWatts.toFloat())
            }
        }
        val historySnapshot = synchronized(flowHistory) { flowHistory.toList() }

        return PowerSnapshot(
            level = level,
            voltageVolts = voltageVolts,
            temperatureC = tempC,
            healthLabel = healthLabel,
            plugType = plugType,
            osChargingStatus = osStatus,
            flowState = flowState,
            batteryFlowWatts = batteryFlowWatts,
            batteryFlowAvgWatts = batteryFlowAvgWatts,
            currentNowMa = currentNowMa,
            currentAvgMa = currentAvgMa,
            hasLiveCurrent = hasLiveCurrent,
            inputWatts = inputWatts,
            isInputEstimated = isInputEstimated,
            headsetDrawWatts = headsetDrawWatts,
            isDrawEstimated = isDrawEstimated,
            chargerMaxWatts = chargerMaxWatts,
            chargerMaxVolts = chargerMaxVolts,
            chargerMaxAmps = chargerMaxAmps,
            isWeakCharger = isWeakCharger,
            chargeCounterMah = chargeCounterMah,
            estimatedFullMah = estimatedFullMah,
            cycleCount = cycleCount,
            estimatedMinutes = estMinutes,
            isEstimateToFull = estToFull,
            flowHistoryWatts = historySnapshot
        )
    }

    private fun toMilliamps(raw: Int): Double {
        // Android BatteryManager reports microamperes (µA).
        // Rare OEMs report milliamperes directly when magnitude is tiny under load,
        // so only divide by 1000.0 (standard µA) unless verified otherwise.
        return raw / 1000.0
    }

    private fun readSysfsUsbInputWatts(): Double? {
        if (!sysfsChecked) {
            sysfsChecked = true
            val currentCandidates = listOf(
                "/sys/class/power_supply/usb/input_current_now",
                "/sys/class/power_supply/usb/current_now",
                "/sys/class/power_supply/main/current_now"
            )
            val voltageCandidates = listOf(
                "/sys/class/power_supply/usb/voltage_now",
                "/sys/class/power_supply/main/voltage_now"
            )
            sysfsUsbCurrentPath = currentCandidates.map(::File).firstOrNull { it.canRead() }
            sysfsUsbVoltagePath = voltageCandidates.map(::File).firstOrNull { it.canRead() }
        }
        val curFile = sysfsUsbCurrentPath ?: return null
        val voltFile = sysfsUsbVoltagePath ?: return null
        return runCatching {
            val curUa = curFile.readText().trim().toDouble()
            val voltUv = voltFile.readText().trim().toDouble()
            val amps = abs(curUa) / 1_000_000.0
            val volts = abs(voltUv) / 1_000_000.0
            if (volts in 3.0..28.0 && amps in 0.0..10.0) volts * amps else null
        }.getOrNull()
    }

    private fun readNetwork(previous: NetworkSnapshot): NetworkSnapshot {
        val activeNetwork = runCatching { connectivityManager.activeNetwork }.getOrNull()
        val caps = activeNetwork?.let { runCatching { connectivityManager.getNetworkCapabilities(it) }.getOrNull() }
        val linkProps = activeNetwork?.let { runCatching { connectivityManager.getLinkProperties(it) }.getOrNull() }

        val isConnected = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isWifi = caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)

        var wifiInfo: WifiInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            caps?.transportInfo as? WifiInfo
        } else {
            null
        }
        if (wifiInfo == null && isWifi) {
            @Suppress("DEPRECATION")
            wifiInfo = runCatching { wifiManager?.connectionInfo }.getOrNull()
        }

        val rawSsid = wifiInfo?.ssid?.trim('"')?.takeIf {
            it.isNotBlank() && it != "<unknown ssid>" && it != "0x"
        }
        val rssi = wifiInfo?.rssi?.takeIf { it in -120..-1 }
            ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                caps?.signalStrength?.takeIf { it != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED && it in -120..-1 }
            } else null

        val signalBars = when (val r = rssi) {
            null -> if (isConnected) 3 else 0
            in -55..0 -> 4
            in -67..-56 -> 3
            in -75..-68 -> 2
            else -> 1
        }

        val linkSpeed = wifiInfo?.linkSpeed?.takeIf { it > 0 }
        val frequency = wifiInfo?.frequency?.takeIf { it > 0 }
        val standardLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wifiInfo != null) {
            when (wifiInfo.wifiStandard) {
                4 -> "Wi-Fi 4"
                5 -> "Wi-Fi 5"
                6 -> "Wi-Fi 6"
                7 -> "Wi-Fi 6E"
                8 -> "Wi-Fi 7"
                else -> null
            }
        } else null

        val localIp = linkProps?.linkAddresses
            ?.mapNotNull { it.address as? Inet4Address }
            ?.firstOrNull { !it.isLoopbackAddress }
            ?.hostAddress

        val gatewayIp = linkProps?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway
            ?.hostAddress

        return NetworkSnapshot(
            isConnected = isConnected,
            isWifi = isWifi,
            ssid = rawSsid,
            rssiDbm = rssi,
            signalBars = signalBars,
            linkSpeedMbps = linkSpeed,
            frequencyMhz = frequency,
            wifiStandardLabel = standardLabel,
            localIp = localIp,
            gatewayIp = gatewayIp,
            routerPingMs = if (isConnected) previous.routerPingMs else null,
            internetPingMs = if (isConnected) previous.internetPingMs else null,
            isPinging = previous.isPinging
        )
    }

    private fun readMemory(): MemorySnapshot {
        val info = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(info)
        val total = info.totalMem.coerceAtLeast(0L)
        val avail = info.availMem.coerceAtLeast(0L)
        val used = (total - avail).coerceAtLeast(0L)
        return MemorySnapshot(
            usedBytes = used,
            availableBytes = avail,
            totalBytes = total,
            isLowMemory = info.lowMemory
        )
    }

    private fun readThermal(batteryTempC: Double): ThermalSnapshot {
        val status = runCatching { powerManager.currentThermalStatus }
            .getOrDefault(PowerManager.THERMAL_STATUS_NONE)
        val level = when (status) {
            PowerManager.THERMAL_STATUS_NONE -> ThermalLevel.COOL
            PowerManager.THERMAL_STATUS_LIGHT -> ThermalLevel.WARM
            PowerManager.THERMAL_STATUS_MODERATE -> ThermalLevel.HOT
            PowerManager.THERMAL_STATUS_SEVERE -> ThermalLevel.THROTTLING
            else -> ThermalLevel.CRITICAL
        }

        // getThermalHeadroom is rate-limited by Android (~10s cooldown); cache accordingly.
        val now = SystemClock.elapsedRealtime()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && now - lastThermalHeadroomAtMs >= 11_000L) {
            lastThermalHeadroomAtMs = now
            val h = runCatching { powerManager.getThermalHeadroom(10) }.getOrDefault(Float.NaN)
            if (!h.isNaN() && h >= 0f && h <= 5f) {
                cachedThermalHeadroom = h
            }
        }

        return ThermalSnapshot(
            level = level,
            headroomFraction = cachedThermalHeadroom,
            batteryTempC = batteryTempC
        )
    }

    private fun readHardware(): HardwareSnapshot {
        val kgslDir = File("/sys/class/kgsl/kgsl-3d0")
        val gpuTempRaw = readSysfsDouble(File(kgslDir, "temp"))
        val gpuTempC = gpuTempRaw?.let { raw ->
            when {
                raw > 1000.0 -> raw / 1000.0
                raw > 200.0 -> raw / 10.0
                raw in 5.0..130.0 -> raw
                else -> null
            }
        }
        val gpuBusyPercent = runCatching {
            File(kgslDir, "gpu_busy_percentage").takeIf { it.canRead() }
                ?.readText()?.replace("%", "")?.trim()?.toIntOrNull()?.coerceIn(0, 100)
        }.getOrNull()
        val gpuClockMhz = readSysfsInt(File(kgslDir, "clock_mhz"))
            ?: readSysfsLong(File(kgslDir, "gpuclk"))?.let { (it / 1_000_000L).toInt() }
        val gpuMaxClockMhz = readSysfsInt(File(kgslDir, "max_clock_mhz"))
            ?: readSysfsLong(File(kgslDir, "devfreq/max_freq"))?.let { (it / 1_000_000L).toInt() }
        val gpuThrottleLevel = readSysfsInt(File(kgslDir, "thermal_pwrlevel"))

        var peakCurKhz = 0L
        var peakMaxKhz = 0L
        var coreCount = 0
        for (i in 0..15) {
            val cur = readSysfsLong(File("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq"))
                ?.takeIf { it > 100_000L } ?: continue
            coreCount++
            if (cur > peakCurKhz) peakCurKhz = cur
            val max = readSysfsLong(File("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_max_freq"))
                ?.takeIf { it > 100_000L }
            if (max != null && max > peakMaxKhz) peakMaxKhz = max
        }

        return HardwareSnapshot(
            gpuTempC = gpuTempC,
            gpuBusyPercent = gpuBusyPercent,
            gpuClockMhz = gpuClockMhz,
            gpuMaxClockMhz = gpuMaxClockMhz,
            gpuThermalThrottleLevel = gpuThrottleLevel,
            cpuCurMaxGhz = if (peakCurKhz > 0L) peakCurKhz / 1_000_000.0 else null,
            cpuMaxGhz = if (peakMaxKhz > 0L) peakMaxKhz / 1_000_000.0 else null,
            cpuCoreCount = coreCount
        )
    }

    private fun readSysfsInt(file: File): Int? = runCatching {
        if (!file.canRead()) return null
        file.readText().trim().toIntOrNull()
    }.getOrNull()

    private fun readSysfsLong(file: File): Long? = runCatching {
        if (!file.canRead()) return null
        file.readText().trim().toLongOrNull()
    }.getOrNull()

    private fun readSysfsDouble(file: File): Double? = runCatching {
        if (!file.canRead()) return null
        file.readText().trim().toDoubleOrNull()
    }.getOrNull()

    private fun readClock(): ClockSnapshot {
        val now = Date()
        val is24h = DateFormat.is24HourFormat(context)
        val timeFmt = SimpleDateFormat(if (is24h) "HH:mm" else "h:mm a", Locale.getDefault())
        val dateFmt = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
        return ClockSnapshot(
            timeText = timeFmt.format(now),
            dateText = dateFmt.format(now)
        )
    }

    private suspend fun measureHostPingMs(host: String): Int? = withContext(Dispatchers.IO) {
        // Try fast ICMP via system ping first (works on Quest for gateway/LAN), fall back to TCP port 80/53.
        val icmp = runCatching {
            val proc = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "1", host)
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().readText()
            proc.waitFor()
            val match = Regex("time=([0-9.]+)\\s*ms").find(out)
            match?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.roundToInt()?.coerceAtLeast(1)
        }.getOrNull()
        if (icmp != null) return@withContext icmp
        measureTcpPingMs(host, 80) ?: measureTcpPingMs(host, 53)
    }

    private suspend fun measureTcpPingMs(host: String, port: Int): Int? = withContext(Dispatchers.IO) {
        runCatching {
            val startNs = System.nanoTime()
            Socket().use { sock ->
                sock.connect(InetSocketAddress(host, port), 1500)
            }
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000.0).roundToInt()
            elapsedMs.coerceAtLeast(1)
        }.getOrNull()
    }

    private fun loadBaselineDraw(): Double? = runCatching {
        if (!baselineFile.exists()) return null
        baselineFile.readText().trim().toDoubleOrNull()?.takeIf { it in 1.0..20.0 }
    }.getOrNull()

    private fun saveBaselineDraw(watts: Double) {
        runCatching {
            baselineFile.writeText(String.format(Locale.US, "%.2f", watts))
        }
    }
}
