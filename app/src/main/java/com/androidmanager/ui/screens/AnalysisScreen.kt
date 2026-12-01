@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.androidmanager.ui.screens

import android.app.Application
import android.os.BatteryManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.androidmanager.R
import com.androidmanager.data.BatteryInfo
import com.androidmanager.data.CpuInfo
import com.androidmanager.data.DeviceType
import com.androidmanager.data.DisplayInfo
import com.androidmanager.data.Fmt
import com.androidmanager.data.MemInfo
import com.androidmanager.data.StorageInfo
import com.androidmanager.data.SystemInfo
import com.androidmanager.ui.components.AmCard
import com.androidmanager.ui.components.CardHeader
import com.androidmanager.ui.components.InfoRow
import com.androidmanager.ui.components.RingGauge
import com.androidmanager.ui.components.ScreenHeader
import com.androidmanager.ui.components.UsageBar
import com.androidmanager.ui.components.usageColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AnalysisState(
    val cpu: CpuInfo,
    val mem: MemInfo,
    val storage: StorageInfo,
    val external: StorageInfo?,
    val battery: BatteryInfo,
    val display: DisplayInfo,
    val network: String,
    val thermal: Int,
    val uptime: Long,
    val sensors: Int,
    val type: DeviceType,
)

class AnalysisViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()
    private val _state = MutableStateFlow<AnalysisState?>(null)
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val sensors = SystemInfo.sensorsCount(ctx)
            val type = SystemInfo.deviceType(ctx)
            while (isActive) {
                _state.value = withContext(Dispatchers.IO) {
                    AnalysisState(
                        SystemInfo.cpu(), SystemInfo.memory(ctx), SystemInfo.storage(), SystemInfo.externalStorage(),
                        SystemInfo.battery(ctx), SystemInfo.display(ctx), SystemInfo.network(ctx),
                        SystemInfo.thermalStatus(ctx), SystemInfo.uptimeMs(), sensors, type
                    )
                }
                delay(1500)
            }
        }
    }
}

@Composable
fun AnalysisScreen(vm: AnalysisViewModel = viewModel()) {
    val st by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(stringResource(R.string.nav_analysis), stringResource(R.string.analysis_subtitle))
        val s = st ?: return@Column
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(340.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalItemSpacing = 12.dp,
            modifier = Modifier.weight(1f)
        ) {
            // Overview gauges
            item {
                AmCard {
                    CardHeader(Icons.Filled.Speed, stringResource(R.string.overview))
                    Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.padding(top = 4.dp)) {
                        Gauge(stringResource(R.string.cpu), s.cpu.loadEstimate, Modifier.weight(1f))
                        Gauge(stringResource(R.string.ram), s.mem.usedFraction, Modifier.weight(1f))
                        Gauge(stringResource(R.string.storage), s.storage.usedFraction, Modifier.weight(1f))
                    }
                }
            }
            // CPU
            item {
                AmCard {
                    CardHeader(Icons.Filled.DeveloperBoard, stringResource(R.string.cpu)) {
                        Text(Fmt.percent(s.cpu.loadEstimate), fontWeight = FontWeight.Bold)
                    }
                    InfoRow(stringResource(R.string.cpu_hardware), s.cpu.hardware)
                    InfoRow(stringResource(R.string.cpu_cores), s.cpu.cores.toString())
                    InfoRow("ABI", s.cpu.abis)
                    Spacer(Modifier.height(6.dp))
                    s.cpu.curFreqs.forEachIndexed { i, f ->
                        val max = s.cpu.maxFreqs.getOrElse(i) { 0L }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                            Text(stringResource(R.string.core_fmt, i), style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(56.dp))
                            UsageBar(if (max > 0) f.toFloat() / max else 0f, Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            Text(if (f > 0) Fmt.freq(f) else stringResource(R.string.core_offline),
                                style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(72.dp))
                        }
                    }
                    Text(stringResource(R.string.cpu_note), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                }
            }
            // Memory
            item {
                AmCard {
                    CardHeader(Icons.Filled.Memory, stringResource(R.string.ram))
                    UsageBar(s.mem.usedFraction)
                    Spacer(Modifier.height(6.dp))
                    InfoRow(stringResource(R.string.total), Fmt.bytes(context, s.mem.total))
                    InfoRow(stringResource(R.string.used), Fmt.bytes(context, s.mem.used))
                    InfoRow(stringResource(R.string.available), Fmt.bytes(context, s.mem.avail))
                    InfoRow(stringResource(R.string.low_mem_threshold), Fmt.bytes(context, s.mem.threshold))
                    InfoRow(stringResource(R.string.low_memory), stringResource(if (s.mem.low) R.string.yes else R.string.no))
                }
            }
            // Storage
            item {
                AmCard {
                    CardHeader(Icons.Filled.Storage, stringResource(R.string.storage))
                    UsageBar(s.storage.usedFraction)
                    Spacer(Modifier.height(6.dp))
                    InfoRow(stringResource(R.string.internal_storage), stringResource(R.string.used_of_fmt,
                        Fmt.bytes(context, s.storage.used), Fmt.bytes(context, s.storage.total)))
                    InfoRow(stringResource(R.string.available), Fmt.bytes(context, s.storage.free))
                    s.external?.takeIf { it.total > 0 && it.total != s.storage.total }?.let {
                        InfoRow(stringResource(R.string.shared_storage), stringResource(R.string.used_of_fmt,
                            Fmt.bytes(context, it.used), Fmt.bytes(context, it.total)))
                    }
                }
            }
            // Battery
            item {
                AmCard {
                    CardHeader(Icons.Filled.BatteryFull, stringResource(R.string.battery)) {
                        if (s.battery.present) Text("${s.battery.level}%", fontWeight = FontWeight.Bold)
                    }
                    if (!s.battery.present) {
                        Text(stringResource(R.string.no_battery), style = MaterialTheme.typography.bodySmall)
                    } else {
                        UsageBar(s.battery.level / 100f, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(6.dp))
                        InfoRow(stringResource(R.string.status), stringResource(batteryStatus(s.battery.status)))
                        InfoRow(stringResource(R.string.health), stringResource(batteryHealth(s.battery.health)))
                        InfoRow(stringResource(R.string.temperature), String.format(Fmt.locale(context), "%.1f °C", s.battery.temperature))
                        InfoRow(stringResource(R.string.voltage), "${s.battery.voltage} mV")
                        s.battery.currentNowUa?.let { InfoRow(stringResource(R.string.current), "${it / 1000} mA") }
                        s.battery.technology?.let { InfoRow(stringResource(R.string.technology), it) }
                    }
                }
            }
            // Thermal & network
            item {
                AmCard {
                    CardHeader(Icons.Filled.Thermostat, stringResource(R.string.thermal_network))
                    InfoRow(stringResource(R.string.thermal_status), stringResource(thermal(s.thermal)))
                    InfoRow(stringResource(R.string.network), s.network)
                    InfoRow(stringResource(R.string.uptime), Fmt.duration(context, s.uptime))
                    InfoRow(stringResource(R.string.sensors), s.sensors.toString())
                }
            }
            // Display
            item {
                AmCard {
                    CardHeader(Icons.Filled.Smartphone, stringResource(R.string.display))
                    InfoRow(stringResource(R.string.resolution), "${s.display.width} × ${s.display.height}")
                    InfoRow(stringResource(R.string.density), "${s.display.dpi} dpi")
                    InfoRow(stringResource(R.string.refresh_rate), String.format(Fmt.locale(context), "%.0f Hz", s.display.refresh))
                    InfoRow(stringResource(R.string.size_dp), "${s.display.widthDp} × ${s.display.heightDp} dp")
                }
            }
            // Device & system
            item {
                AmCard {
                    CardHeader(if (s.type == DeviceType.TV) Icons.Filled.Tv else Icons.Filled.PhoneAndroid, stringResource(R.string.device))
                    InfoRow(stringResource(R.string.device_type), stringResource(when (s.type) {
                        DeviceType.TV -> R.string.type_tv
                        DeviceType.TABLET -> R.string.type_tablet
                        DeviceType.PHONE -> R.string.type_phone
                    }))
                    InfoRow(stringResource(R.string.manufacturer), Build.MANUFACTURER.replaceFirstChar { it.uppercase() })
                    InfoRow(stringResource(R.string.model), Build.MODEL)
                    InfoRow(stringResource(R.string.brand), Build.BRAND)
                    InfoRow(stringResource(R.string.board), Build.BOARD)
                    InfoRow("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                    InfoRow(stringResource(R.string.security_patch), Build.VERSION.SECURITY_PATCH)
                    InfoRow(stringResource(R.string.kernel), SystemInfo.kernel())
                    InfoRow(stringResource(R.string.build), Build.DISPLAY)
                }
            }
            item {
                AmCard {
                    CardHeader(Icons.Filled.Wifi, stringResource(R.string.recommendations))
                    val tips = buildList {
                        if (s.mem.usedFraction > 0.8f) add(R.string.tip_ram)
                        if (s.storage.usedFraction > 0.85f) add(R.string.tip_storage)
                        if (s.battery.present && s.battery.temperature > 40f) add(R.string.tip_temp)
                        if (s.thermal >= 3) add(R.string.tip_thermal)
                        if (isEmpty()) add(R.string.tip_ok)
                    }
                    tips.forEach { Text("• " + stringResource(it), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) }
                }
            }
        }
    }
}

@Composable
private fun Gauge(label: String, fraction: Float, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        RingGauge(fraction, size = 84.dp, stroke = 9.dp, color = usageColor(fraction)) {
            Text(Fmt.percent(fraction), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

private fun batteryStatus(s: Int) = when (s) {
    BatteryManager.BATTERY_STATUS_CHARGING -> R.string.bat_charging
    BatteryManager.BATTERY_STATUS_DISCHARGING -> R.string.bat_discharging
    BatteryManager.BATTERY_STATUS_FULL -> R.string.bat_full
    BatteryManager.BATTERY_STATUS_NOT_CHARGING -> R.string.bat_not_charging
    else -> R.string.unknown
}

private fun batteryHealth(h: Int) = when (h) {
    BatteryManager.BATTERY_HEALTH_GOOD -> R.string.health_good
    BatteryManager.BATTERY_HEALTH_OVERHEAT -> R.string.health_overheat
    BatteryManager.BATTERY_HEALTH_DEAD -> R.string.health_dead
    BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> R.string.health_over_voltage
    BatteryManager.BATTERY_HEALTH_COLD -> R.string.health_cold
    else -> R.string.unknown
}

private fun thermal(t: Int) = when (t) {
    -1 -> R.string.unknown
    0 -> R.string.thermal_none
    1 -> R.string.thermal_light
    2 -> R.string.thermal_moderate
    3 -> R.string.thermal_severe
    else -> R.string.thermal_critical
}
