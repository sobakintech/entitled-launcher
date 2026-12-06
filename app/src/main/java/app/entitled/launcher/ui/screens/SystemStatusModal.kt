package app.entitled.launcher.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Battery0Bar
import androidx.compose.material.icons.rounded.Battery1Bar
import androidx.compose.material.icons.rounded.Battery2Bar
import androidx.compose.material.icons.rounded.Battery3Bar
import androidx.compose.material.icons.rounded.Battery4Bar
import androidx.compose.material.icons.rounded.Battery5Bar
import androidx.compose.material.icons.rounded.Battery6Bar
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Wifi1Bar
import androidx.compose.material.icons.rounded.Wifi2Bar
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.entitled.launcher.data.install.StorageSummary
import app.entitled.launcher.data.system.BatteryFlowState
import app.entitled.launcher.data.system.DeviceTelemetry
import app.entitled.launcher.data.system.HardwareSnapshot
import app.entitled.launcher.data.system.MemorySnapshot
import app.entitled.launcher.data.system.NetworkSnapshot
import app.entitled.launcher.data.system.PowerSnapshot
import app.entitled.launcher.data.system.ThermalLevel
import app.entitled.launcher.data.system.ThermalSnapshot
import app.entitled.launcher.ui.FormatUtils
import app.entitled.launcher.ui.theme.HorizonColors
import app.entitled.launcher.ui.theme.LocalGlassTokens
import app.entitled.launcher.ui.theme.liquidGlass
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Top status strip aligned flush with the 32dp edges of the nav bar below.
 * Left: quiet clock + date.
 * Right: frosted glass pill matching the Sort pill below, showing Wi-Fi, live temperature,
 * battery %, live wattage, and a subtle chevron indicating it opens the telemetry modal.
 */
@Composable
fun AmbientStatusStrip(
    telemetry: DeviceTelemetry,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val g = LocalGlassTokens.current
    val power = telemetry.power
    val net = telemetry.network
    val thermal = telemetry.thermal
    val gpuTemp = telemetry.hardware.gpuTempC

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "stripScale"
    )
    val chevronRot by animateFloatAsState(
        targetValue = if (active) 180f else 0f,
        animationSpec = tween(200),
        label = "stripChevron"
    )
    val powerAccent by animateColorAsState(
        targetValue = powerAccentColor(power, g.textPrimary),
        animationSpec = tween(220),
        label = "stripPowerAccent"
    )

    // Display live SoC/GPU temp when available (Quest 2/3), else battery temp
    val displayTempC = gpuTemp ?: power.temperatureC.takeIf { it > 0.0 }
    val isSocTemp = gpuTemp != null
    val tempColor = when {
        displayTempC == null -> g.textSecondary
        isSocTemp && displayTempC >= 75.0 -> HorizonColors.StatusRose
        isSocTemp && displayTempC >= 62.0 -> HorizonColors.StatusAmber
        !isSocTemp && displayTempC >= 42.0 -> HorizonColors.StatusRose
        !isSocTemp && displayTempC >= 37.0 -> HorizonColors.StatusAmber
        thermal.level == ThermalLevel.THROTTLING || thermal.level == ThermalLevel.CRITICAL -> HorizonColors.StatusRose
        thermal.level == ThermalLevel.WARM || thermal.level == ThermalLevel.HOT -> HorizonColors.StatusAmber
        else -> g.textSecondary
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 32.dp, end = 32.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Clock + Date aligned with the Launcher capsule's inner content
        Row(
            modifier = Modifier
                .height(34.dp)
                .clip(CircleShape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (telemetry.clock.timeText.isNotEmpty()) {
                Text(
                    text = telemetry.clock.timeText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = g.textPrimary.copy(alpha = 0.92f),
                    maxLines = 1
                )
            }
            if (telemetry.clock.dateText.isNotEmpty()) {
                Text(
                    text = telemetry.clock.dateText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal,
                    color = g.textMuted,
                    maxLines = 1
                )
            }
        }

        // Right: Sleek interactive frosted glass status pill aligned flush with Settings orb below
        Row(
            modifier = Modifier
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .height(34.dp)
                .liquidGlass(
                    shape = CircleShape,
                    strong = active,
                    tint = if (active) HorizonColors.MetaBlue else null
                )
                .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                .padding(start = 13.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Wi-Fi
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = wifiIconFor(net),
                    contentDescription = if (net.isConnected) "Wi-Fi connected" else "Offline",
                    tint = if (net.isConnected) g.textSecondary else HorizonColors.StatusRose,
                    modifier = Modifier.size(15.dp)
                )
                if (!net.isConnected) {
                    Text(
                        text = "Offline",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HorizonColors.StatusRose,
                        maxLines = 1
                    )
                }
            }

            // Live temperature (SoC/GPU on Quest, battery fallback elsewhere)
            if (displayTempC != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeviceThermostat,
                        contentDescription = "Temperature",
                        tint = tempColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "${displayTempC.roundToInt()}°C",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = tempColor,
                        maxLines = 1
                    )
                }
            }

            // Hairline separator
            Box(
                modifier = Modifier
                    .width(0.75.dp)
                    .height(13.dp)
                    .background(g.textMuted.copy(alpha = 0.30f))
            )

            // Battery % + live wattage
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = batteryIconFor(power),
                    contentDescription = "Battery",
                    tint = powerAccent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (power.level >= 0) "${power.level}%" else "—",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = g.textPrimary,
                    maxLines = 1
                )

                if (power.hasLiveCurrent) {
                    val flowText = when (power.flowState) {
                        BatteryFlowState.FULL -> "Full"
                        BatteryFlowState.PLUGGED_HOLDING -> "Hold"
                        else -> formatSignedWatts(power.batteryFlowWatts)
                    }
                    val flowColor = when (power.flowState) {
                        BatteryFlowState.CHARGING, BatteryFlowState.FULL -> HorizonColors.StatusGreen
                        BatteryFlowState.PLUGGED_DRAINING -> HorizonColors.StatusAmber
                        BatteryFlowState.PLUGGED_HOLDING -> HorizonColors.MetaBlueBright
                        BatteryFlowState.DISCHARGING -> g.textMuted
                    }
                    Text(
                        text = flowText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = flowColor,
                        maxLines = 1
                    )
                }
            }

            // Subtle chevron indicating interactive telemetry panel
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Open headset telemetry",
                tint = g.textMuted,
                modifier = Modifier
                    .size(16.dp)
                    .rotate(chevronRot)
            )
        }
    }
}

/**
 * Focused Headset Telemetry modal — surfaces only live power, silicon, thermal, network, and
 * resource metrics that Horizon OS hides from users.
 */
@Composable
fun SystemStatusModal(
    telemetry: DeviceTelemetry,
    storage: StorageSummary,
    anchorTop: Dp = 54.dp,
    onRefreshPing: () -> Unit,
    onCopyIp: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val g = LocalGlassTokens.current
    val power = telemetry.power
    val net = telemetry.network
    val mem = telemetry.memory
    val thermal = telemetry.thermal
    val hardware = telemetry.hardware

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.16f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(
                top = (if (anchorTop > 0.dp) anchorTop + 4.dp else 54.dp),
                end = 32.dp,
                start = 32.dp,
                bottom = 24.dp
            ),
        contentAlignment = Alignment.TopEnd
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .fillMaxWidth()
                .shadow(
                    elevation = 24.dp,
                    shape = RoundedCornerShape(24.dp),
                    ambientColor = Color.Black.copy(alpha = 0.45f),
                    spotColor = Color.Black.copy(alpha = 0.45f)
                )
                .clip(RoundedCornerShape(24.dp))
                .background(g.modalFrost.copy(alpha = 0.96f))
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(listOf(g.specularTop, g.specularMid, g.specularBottom)),
                    shape = RoundedCornerShape(24.dp)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Power Hero
            PowerSection(power = power)

            // 2. Equal-height 2-Column Thermals/Silicon + Network cards
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SiliconThermalsCard(
                    hardware = hardware,
                    thermal = thermal,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                NetworkCard(
                    network = net,
                    onRefreshPing = onRefreshPing,
                    onCopyIp = onCopyIp,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }

            // 3. Unified 2-Column Resources Strip (Memory | Storage)
            ResourcesStrip(
                memory = mem,
                storage = storage
            )
        }
    }
}

@Composable
private fun PowerSection(power: PowerSnapshot) {
    val g = LocalGlassTokens.current
    val accent = powerAccentColor(power, g.textPrimary)
    val barFraction by animateFloatAsState(
        targetValue = (power.level.coerceIn(0, 100) / 100f),
        animationSpec = tween(400),
        label = "powerBar"
    )

    val stateLabel = when (power.flowState) {
        BatteryFlowState.CHARGING -> "Charging · ${power.plugType.label}"
        BatteryFlowState.PLUGGED_DRAINING -> "Plugged in · Draining"
        BatteryFlowState.PLUGGED_HOLDING -> "Plugged in · Holding"
        BatteryFlowState.FULL -> "Fully charged"
        BatteryFlowState.DISCHARGING -> "On battery"
    }
    val stateTint = when (power.flowState) {
        BatteryFlowState.CHARGING, BatteryFlowState.FULL -> HorizonColors.StatusGreen
        BatteryFlowState.PLUGGED_DRAINING -> HorizonColors.StatusAmber
        BatteryFlowState.PLUGGED_HOLDING -> HorizonColors.MetaBlueBright
        BatteryFlowState.DISCHARGING -> g.textSecondary
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = batteryIconFor(power),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(26.dp)
                )
                Text(
                    text = if (power.level >= 0) "${power.level}%" else "—",
                    fontSize = 28.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.6).sp,
                    color = g.textPrimary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(start = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(stateTint)
                    )
                    Text(
                        text = stateLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = stateTint,
                        maxLines = 1
                    )
                }
            }

            val rightSummary = buildList {
                formatPowerEta(power)?.let { add(it) }
                power.chargeCounterMah?.let { cur ->
                    val full = power.estimatedFullMah
                    if (full != null) add("${formatIntWithCommas(cur)} / ${formatIntWithCommas(full)} mAh")
                    else add("${formatIntWithCommas(cur)} mAh")
                }
            }.joinToString("  ·  ")

            if (rightSummary.isNotEmpty()) {
                Text(
                    text = rightSummary,
                    style = MaterialTheme.typography.labelMedium,
                    color = g.textSecondary,
                    maxLines = 1
                )
            }
        }

        // Clean battery progress track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape)
                .background(g.textPrimary.copy(alpha = 0.10f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(barFraction)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(accent)
            )
        }

        // Crisp 4-column telemetry strip (only real data, no filler subtexts)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .subtleCardSurface(RoundedCornerShape(18.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Top
        ) {
            val flowVal = if (power.hasLiveCurrent) formatSignedWatts(power.batteryFlowWatts) else "—"
            val flowSub = if (power.hasLiveCurrent) {
                val ma = power.currentNowMa.roundToInt()
                val maStr = when {
                    ma > 0 -> "+$ma mA"
                    ma < 0 -> "−${abs(ma)} mA"
                    else -> "0 mA"
                }
                String.format(Locale.US, "%s · %.2f V", maStr, power.voltageVolts)
            } else {
                String.format(Locale.US, "%.2f V", power.voltageVolts)
            }
            PowerSpecCol(
                label = "Battery Flow",
                value = flowVal,
                sub = flowSub,
                valueColor = when (power.flowState) {
                    BatteryFlowState.CHARGING -> HorizonColors.StatusGreen
                    BatteryFlowState.PLUGGED_DRAINING -> HorizonColors.StatusAmber
                    else -> g.textPrimary
                },
                modifier = Modifier.weight(1.1f)
            )

            HairlineVerticalDivider()

            val inputVal = when {
                !power.isPluggedIn -> "0 W"
                power.inputWatts != null && power.isInputEstimated -> String.format(Locale.US, "~%.1f W", power.inputWatts)
                power.inputWatts != null -> String.format(Locale.US, "%.1f W", power.inputWatts)
                else -> power.plugType.label
            }
            val inputSub = when {
                !power.isPluggedIn -> null
                power.chargerMaxVolts != null && power.chargerMaxAmps != null ->
                    String.format(Locale.US, "%.0fV · %.1fA max", power.chargerMaxVolts, power.chargerMaxAmps)
                else -> null
            }
            PowerSpecCol(
                label = "USB Input",
                value = inputVal,
                sub = inputSub,
                valueColor = if (power.isPluggedIn) HorizonColors.MetaBlueBright else g.textMuted,
                modifier = Modifier.weight(1f)
            )

            HairlineVerticalDivider()

            val drawVal = when {
                power.headsetDrawWatts == null -> "—"
                power.isDrawEstimated -> String.format(Locale.US, "~%.1f W", power.headsetDrawWatts)
                else -> String.format(Locale.US, "%.1f W", power.headsetDrawWatts)
            }
            PowerSpecCol(
                label = "Headset Draw",
                value = drawVal,
                sub = null,
                valueColor = g.textPrimary,
                modifier = Modifier.weight(1f)
            )

            HairlineVerticalDivider()

            val battTemp = if (power.temperatureC > 0.0) String.format(Locale.US, "%.1f°C", power.temperatureC) else "—"
            val battSub = buildList {
                power.cycleCount?.let { add("$it cycles") }
                if (power.healthLabel != "Good" && power.healthLabel != "Normal" && power.healthLabel != "Unknown") {
                    add(power.healthLabel)
                }
            }.joinToString(" · ").takeIf { it.isNotEmpty() }
            PowerSpecCol(
                label = "Cell Temp",
                value = battTemp,
                sub = battSub,
                valueColor = g.textPrimary,
                modifier = Modifier.weight(0.95f)
            )
        }
    }
}

@Composable
private fun SiliconThermalsCard(
    hardware: HardwareSnapshot,
    thermal: ThermalSnapshot,
    modifier: Modifier = Modifier
) {
    val g = LocalGlassTokens.current
    val thermalFrac = (thermal.headroomFraction ?: when (thermal.level) {
        ThermalLevel.COOL -> 0.20f
        ThermalLevel.WARM -> 0.55f
        ThermalLevel.HOT -> 0.78f
        ThermalLevel.THROTTLING -> 0.95f
        ThermalLevel.CRITICAL -> 1.0f
    }).coerceIn(0.05f, 1f)

    val thermalColor = when (thermal.level) {
        ThermalLevel.COOL -> HorizonColors.StatusGreen
        ThermalLevel.WARM, ThermalLevel.HOT -> HorizonColors.StatusAmber
        ThermalLevel.THROTTLING, ThermalLevel.CRITICAL -> HorizonColors.StatusRose
    }

    val gpuTempColor = when (val t = hardware.gpuTempC) {
        null -> g.textPrimary
        in 0.0..61.9 -> HorizonColors.StatusGreen
        in 62.0..74.9 -> HorizonColors.StatusAmber
        else -> HorizonColors.StatusRose
    }

    val hasGpuData = hardware.gpuTempC != null || hardware.gpuBusyPercent != null || hardware.gpuClockMhz != null

    Column(
        modifier = modifier
            .subtleCardSurface(RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Memory,
                    contentDescription = null,
                    tint = HorizonColors.StatusIndigo,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = "Thermals & Silicon",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = g.textPrimary
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(thermalColor)
                )
                Text(
                    text = thermal.level.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = thermalColor
                )
            }
        }

        if (hasGpuData) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "SoC / GPU", style = MaterialTheme.typography.labelMedium, color = g.textMuted)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (hardware.gpuTempC != null) {
                        Text(
                            text = String.format(Locale.US, "%.1f°C", hardware.gpuTempC),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = gpuTempColor
                        )
                    }
                    val gpuExtra = buildList {
                        hardware.gpuBusyPercent?.let { add("$it%") }
                        hardware.gpuClockMhz?.let { add("$it MHz") }
                        if ((hardware.gpuThermalThrottleLevel ?: 0) > 0) add("Throttled")
                    }.joinToString(" · ")
                    if (gpuExtra.isNotEmpty()) {
                        Text(
                            text = if (hardware.gpuTempC != null) "· $gpuExtra" else gpuExtra,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = g.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        val cpuValue = when {
            hardware.cpuCurMaxGhz != null && hardware.cpuMaxGhz != null && hardware.cpuMaxGhz > 0.1 ->
                String.format(Locale.US, "%.2f / %.2f GHz", hardware.cpuCurMaxGhz, hardware.cpuMaxGhz)
            hardware.cpuCurMaxGhz != null ->
                String.format(Locale.US, "%.2f GHz", hardware.cpuCurMaxGhz)
            else -> "—"
        }
        TileRow(label = "CPU clock", value = cpuValue)

        MeterRow(
            label = "Thermal load",
            value = thermal.headroomFraction?.let { "${(it * 100f).roundToInt().coerceIn(0, 150)}%" }
                ?: thermal.level.label,
            fraction = thermalFrac,
            color = thermalColor
        )
    }
}

@Composable
private fun NetworkCard(
    network: NetworkSnapshot,
    onRefreshPing: () -> Unit,
    onCopyIp: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val g = LocalGlassTokens.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    val signalColor = when {
        !network.isConnected -> HorizonColors.StatusRose
        network.signalBars >= 3 -> HorizonColors.StatusGreen
        network.signalBars == 2 -> HorizonColors.StatusAmber
        else -> HorizonColors.StatusRose
    }

    val title = if (network.isConnected) {
        network.ssid ?: listOfNotNull(network.wifiStandardLabel, network.bandLabel)
            .joinToString(" · ")
            .ifEmpty { "Wi-Fi" }
    } else {
        "Offline"
    }

    Column(
        modifier = modifier
            .subtleCardSurface(RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = wifiIconFor(network),
                    contentDescription = null,
                    tint = signalColor,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = g.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = network.rssiDbm?.let { "$it dBm" } ?: network.signalQualityLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = signalColor
            )
        }

        if (network.isConnected) {
            val bandSpeed = listOfNotNull(
                if (network.ssid != null) network.bandLabel else null,
                network.linkSpeedMbps?.let { "$it Mbps" }
            ).joinToString(" · ").ifEmpty { "Connected" }

            TileRow(label = "Link speed", value = bandSpeed)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = !network.localIp.isNullOrBlank()) {
                        network.localIp?.let { ip ->
                            clipboard.setText(AnnotatedString(ip))
                            onCopyIp(ip)
                        }
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Local IP", style = MaterialTheme.typography.labelMedium, color = g.textMuted)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = network.localIp ?: "—",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = g.textPrimary
                    )
                    if (!network.localIp.isNullOrBlank()) {
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = "Copy IP",
                            tint = g.textMuted,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = !network.isPinging, onClick = onRefreshPing),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Latency", style = MaterialTheme.typography.labelMedium, color = g.textMuted)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val lan = network.routerPingMs?.let { "LAN ${it}ms" } ?: "LAN —"
                    val inet = network.internetPingMs?.let { "Net ${it}ms" } ?: "Net —"
                    Text(
                        text = "$lan · $inet",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = g.textPrimary
                    )
                    if (network.isPinging) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.75.dp,
                            color = HorizonColors.MetaBlueBright
                        )
                    } else {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Refresh ping",
                            tint = g.textMuted,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        } else {
            Text(
                text = "Not connected to Wi-Fi",
                style = MaterialTheme.typography.bodyMedium,
                color = g.textMuted
            )
        }
    }
}

@Composable
private fun ResourcesStrip(
    memory: MemorySnapshot,
    storage: StorageSummary
) {
    val g = LocalGlassTokens.current
    val memFrac = if (memory.totalBytes > 0L) (memory.usedBytes.toFloat() / memory.totalBytes).coerceIn(0f, 1f) else 0f
    val storageUsed = (storage.totalBytes - storage.availableBytes).coerceAtLeast(0L)
    val storageFrac = if (storage.totalBytes > 0L) (storageUsed.toFloat() / storage.totalBytes).coerceIn(0f, 1f) else 0f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .subtleCardSurface(RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MeterRow(
            label = "Memory",
            value = if (memory.totalBytes > 0L) {
                "${FormatUtils.formatBytes(memory.usedBytes)} / ${FormatUtils.formatBytes(memory.totalBytes)}"
            } else "—",
            fraction = memFrac,
            color = when {
                memory.isLowMemory || memFrac > 0.88f -> HorizonColors.StatusRose
                memFrac > 0.75f -> HorizonColors.StatusAmber
                else -> HorizonColors.StatusIndigo
            },
            modifier = Modifier.weight(1f)
        )

        Box(
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .width(0.75.dp)
                .height(28.dp)
                .background(g.textMuted.copy(alpha = 0.22f))
        )

        MeterRow(
            label = "Storage",
            value = if (storage.totalBytes > 0L) {
                "${FormatUtils.formatBytes(storage.availableBytes)} free"
            } else "—",
            fraction = storageFrac,
            color = if (storageFrac > 0.88f) HorizonColors.StatusRose else HorizonColors.MetaBlueBright,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun Modifier.subtleCardSurface(shape: RoundedCornerShape): Modifier {
    val g = LocalGlassTokens.current
    val fill = if (g.isDark) Color.White.copy(alpha = 0.045f) else Color.White.copy(alpha = 0.52f)
    val rim = if (g.isDark) Color.White.copy(alpha = 0.11f) else g.specularMid
    return this
        .clip(shape)
        .background(fill)
        .border(0.75.dp, rim, shape)
}

@Composable
private fun PowerSpecCol(
    label: String,
    value: String,
    sub: String?,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val g = LocalGlassTokens.current
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = g.textMuted,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!sub.isNullOrBlank()) {
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = g.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HairlineVerticalDivider() {
    val g = LocalGlassTokens.current
    Box(
        modifier = Modifier
            .padding(horizontal = 10.dp)
            .width(0.75.dp)
            .height(42.dp)
            .background(g.textMuted.copy(alpha = 0.22f))
    )
}

@Composable
private fun TileRow(label: String, value: String) {
    val g = LocalGlassTokens.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = g.textMuted)
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = g.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MeterRow(
    label: String,
    value: String,
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    val g = LocalGlassTokens.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = g.textMuted)
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = g.textPrimary,
                maxLines = 1
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape)
                .background(g.textPrimary.copy(alpha = 0.10f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.03f, 1f))
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

private fun powerAccentColor(power: PowerSnapshot, defaultPrimary: Color): Color = when (power.flowState) {
    BatteryFlowState.CHARGING -> HorizonColors.StatusGreen
    BatteryFlowState.PLUGGED_DRAINING -> HorizonColors.StatusAmber
    BatteryFlowState.FULL -> HorizonColors.StatusGreen
    BatteryFlowState.PLUGGED_HOLDING -> HorizonColors.MetaBlueBright
    BatteryFlowState.DISCHARGING -> when {
        power.level in 0..18 -> HorizonColors.StatusRose
        power.level in 19..30 -> HorizonColors.StatusAmber
        else -> defaultPrimary
    }
}

private fun batteryIconFor(power: PowerSnapshot): ImageVector = when {
    power.flowState == BatteryFlowState.CHARGING -> Icons.Rounded.BatteryChargingFull
    power.flowState == BatteryFlowState.PLUGGED_DRAINING -> Icons.Rounded.BatteryAlert
    power.flowState == BatteryFlowState.FULL -> Icons.Rounded.BatteryFull
    power.level >= 95 -> Icons.Rounded.BatteryFull
    power.level >= 80 -> Icons.Rounded.Battery6Bar
    power.level >= 65 -> Icons.Rounded.Battery5Bar
    power.level >= 50 -> Icons.Rounded.Battery4Bar
    power.level >= 35 -> Icons.Rounded.Battery3Bar
    power.level >= 20 -> Icons.Rounded.Battery2Bar
    power.level >= 10 -> Icons.Rounded.Battery1Bar
    else -> Icons.Rounded.Battery0Bar
}

private fun wifiIconFor(net: NetworkSnapshot): ImageVector = when {
    !net.isConnected -> Icons.Rounded.WifiOff
    net.signalBars >= 3 -> Icons.Rounded.Wifi
    net.signalBars == 2 -> Icons.Rounded.Wifi2Bar
    else -> Icons.Rounded.Wifi1Bar
}

private fun formatSignedWatts(watts: Double): String {
    val rounded = (watts * 10.0).roundToInt() / 10.0
    return when {
        rounded > 0.0 -> String.format(Locale.US, "+%.1f W", rounded)
        rounded < 0.0 -> String.format(Locale.US, "−%.1f W", abs(rounded))
        else -> "0.0 W"
    }
}

private fun formatPowerEta(power: PowerSnapshot): String? {
    val mins = power.estimatedMinutes ?: return null
    val h = mins / 60
    val m = mins % 60
    val duration = when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
    return if (power.isEstimateToFull) "~$duration to full" else "~$duration left"
}

private fun formatIntWithCommas(value: Int): String = String.format(Locale.US, "%,d", value)
