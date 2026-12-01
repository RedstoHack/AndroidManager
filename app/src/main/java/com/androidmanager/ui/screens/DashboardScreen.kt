@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.androidmanager.ui.screens

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.androidmanager.R
import com.androidmanager.data.AppEntry
import com.androidmanager.data.AppRepository
import com.androidmanager.data.BatteryInfo
import com.androidmanager.data.Cleaner
import com.androidmanager.data.Fmt
import com.androidmanager.data.MemInfo
import com.androidmanager.data.Prefs
import com.androidmanager.data.ProcessManager
import com.androidmanager.data.StorageInfo
import com.androidmanager.data.SystemInfo
import com.androidmanager.ui.Dest
import com.androidmanager.ui.LocalSnackbar
import com.androidmanager.ui.LocalWide
import com.androidmanager.ui.components.AmCard
import com.androidmanager.ui.components.CardHeader
import com.androidmanager.ui.components.IconBadge
import com.androidmanager.ui.components.RingGauge
import com.androidmanager.ui.components.UsageBar
import com.androidmanager.ui.components.focusRing
import com.androidmanager.ui.components.scoreColor
import com.androidmanager.ui.components.usageColor
import com.androidmanager.ui.icon.GearLogo
import com.androidmanager.ui.icon.LogoShape
import com.androidmanager.ui.navigateTop
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DashState(
    val mem: MemInfo,
    val storage: StorageInfo,
    val battery: BatteryInfo,
    val score: Int,
    val activeApps: Int,
    val totalApps: Int,
    val cpuLoad: Float,
)

sealed interface OptState {
    data object Idle : OptState
    data class Running(val step: Int, val progress: Float) : OptState
    data class Done(val freedRam: Long, val cleaned: Long, val closed: Int, val scoreBefore: Int, val scoreAfter: Int) : OptState
}

class DashboardViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()
    private val _state = MutableStateFlow<DashState?>(null)
    val state = _state.asStateFlow()
    private val _opt = MutableStateFlow<OptState>(OptState.Idle)
    val opt = _opt.asStateFlow()
    private var apps: List<AppEntry> = emptyList()

    init {
        viewModelScope.launch {
            reloadApps()
            while (isActive) { refresh(); delay(2000) }
        }
    }

    fun reloadApps() = viewModelScope.launch { apps = AppRepository.loadApps(ctx); refresh() }

    private fun refresh() {
        val mem = SystemInfo.memory(ctx)
        val st = SystemInfo.storage()
        val bat = SystemInfo.battery(ctx)
        val active = ProcessManager.killCandidates(ctx, apps).size
        _state.value = DashState(mem, st, bat, SystemInfo.healthScore(mem, st, bat, active), active, apps.size, SystemInfo.cpu().loadEstimate)
    }

    fun boost(onDone: (Int, Long) -> Unit) = viewModelScope.launch {
        val r = ProcessManager.killBackground(ctx, ProcessManager.killCandidates(ctx, apps))
        apps = AppRepository.loadApps(ctx); refresh()
        onDone(r.closed, r.freedBytes)
    }

    fun optimize() = viewModelScope.launch {
        val before = _state.value?.score ?: 0
        _opt.value = OptState.Running(0, 0.1f)
        apps = AppRepository.loadApps(ctx)
        delay(600)
        _opt.value = OptState.Running(1, 0.35f)
        val kill = ProcessManager.killBackground(ctx, ProcessManager.killCandidates(ctx, apps))
        _opt.value = OptState.Running(2, 0.65f)
        val cleaned = Cleaner.clearOwnCache(ctx)
        delay(500)
        _opt.value = OptState.Running(3, 0.9f)
        System.gc()
        delay(700)
        apps = AppRepository.loadApps(ctx)
        refresh()
        val after = (_state.value?.score ?: before).coerceAtLeast(before)
        _opt.value = OptState.Done(kill.freedBytes, cleaned, kill.closed, before, after)
    }

    fun dismissOpt() { _opt.value = OptState.Idle }
}

@Composable
fun DashboardScreen(nav: NavHostController, vm: DashboardViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val opt by vm.opt.collectAsStateWithLifecycle()
    val logo by Prefs.logo.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snack = LocalSnackbar.current
    val wide = LocalWide.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.reloadApps() }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(330.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GearLogo(logo, Modifier.size(44.dp), LogoShape.SQUIRCLE, spinning = opt is OptState.Running)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.dashboard_subtitle), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!wide) IconButton(onClick = { nav.navigateTop(Dest.SETTINGS.route) }, modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                    Icon(Icons.Filled.Settings, stringResource(R.string.nav_settings))
                }
            }
        }
        val s = state ?: return@LazyVerticalGrid

        // Health score + optimize
        item(span = { GridItemSpan(maxLineSpan) }) {
            AmCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RingGauge(s.score / 100f, size = 116.dp, color = scoreColor(s.score)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${s.score}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.score), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(
                                when {
                                    s.score >= 75 -> R.string.score_good
                                    s.score >= 50 -> R.string.score_ok
                                    else -> R.string.score_bad
                                }
                            ),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(stringResource(R.string.active_apps_fmt, s.activeApps, s.totalApps),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { vm.optimize() }, enabled = opt !is OptState.Running,
                            modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                            Icon(Icons.Filled.RocketLaunch, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.optimize))
                        }
                    }
                }
            }
        }

        // RAM
        item {
            AmCard(onClick = { nav.navigateTop(Dest.TASKS.route) }) {
                CardHeader(Icons.Filled.Memory, stringResource(R.string.ram)) {
                    Text(Fmt.percent(s.mem.usedFraction), fontWeight = FontWeight.Bold, color = usageColor(s.mem.usedFraction))
                }
                UsageBar(s.mem.usedFraction)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.used_of_fmt, Fmt.bytes(context, s.mem.used), Fmt.bytes(context, s.mem.total)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.free_fmt, Fmt.bytes(context, s.mem.avail)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Storage
        item {
            AmCard(onClick = { nav.navigateTop(Dest.CLEANER.route) }) {
                CardHeader(Icons.Filled.Storage, stringResource(R.string.storage)) {
                    Text(Fmt.percent(s.storage.usedFraction), fontWeight = FontWeight.Bold, color = usageColor(s.storage.usedFraction))
                }
                UsageBar(s.storage.usedFraction)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.used_of_fmt, Fmt.bytes(context, s.storage.used), Fmt.bytes(context, s.storage.total)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.free_fmt, Fmt.bytes(context, s.storage.free)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Battery / CPU
        item {
            AmCard(onClick = { nav.navigateTop(Dest.ANALYSIS.route) }) {
                if (s.battery.present) {
                    CardHeader(Icons.Filled.BatteryFull, stringResource(R.string.battery)) {
                        Text("${s.battery.level}%", fontWeight = FontWeight.Bold)
                    }
                    UsageBar(s.battery.level / 100f, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.temperature_fmt, s.battery.temperature),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    CardHeader(Icons.Filled.Speed, stringResource(R.string.cpu)) {
                        Text(Fmt.percent(s.cpuLoad), fontWeight = FontWeight.Bold)
                    }
                    UsageBar(s.cpuLoad)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.no_battery), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(stringResource(R.string.cpu_load_fmt, Fmt.percent(s.cpuLoad)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(R.string.quick_actions), style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp, start = 4.dp))
        }
        item {
            QuickAction(Icons.Filled.Memory, stringResource(R.string.qa_boost), stringResource(R.string.qa_boost_desc)) {
                vm.boost { n, freed ->
                    snack(context.getString(R.string.boost_result, n, Fmt.bytes(context, freed)))
                }
            }
        }
        item {
            QuickAction(Icons.Filled.StopCircle, stringResource(R.string.qa_close), stringResource(R.string.qa_close_desc)) {
                nav.navigateTop(Dest.TASKS.route)
            }
        }
        item {
            QuickAction(Icons.Filled.CleaningServices, stringResource(R.string.qa_clean), stringResource(R.string.qa_clean_desc)) {
                nav.navigateTop(Dest.CLEANER.route)
            }
        }
        item {
            QuickAction(Icons.Filled.Insights, stringResource(R.string.qa_analyze), stringResource(R.string.qa_analyze_desc)) {
                nav.navigateTop(Dest.ANALYSIS.route)
            }
        }
    }

    OptimizeDialog(opt, logo = logo, onDismiss = vm::dismissOpt)
}

@Composable
private fun QuickAction(icon: ImageVector, title: String, desc: String, onClick: () -> Unit) {
    AmCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun OptimizeDialog(opt: OptState, logo: com.androidmanager.data.IconColors, onDismiss: () -> Unit) {
    if (opt is OptState.Idle) return
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = { if (opt is OptState.Done) onDismiss() },
        icon = {
            if (opt is OptState.Done) Icon(Icons.Filled.CheckCircle, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
            else GearLogo(logo, Modifier.size(72.dp), LogoShape.NONE, spinning = true, periodMs = 2500)
        },
        title = { Text(stringResource(if (opt is OptState.Done) R.string.opt_done else R.string.optimizing)) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                when (opt) {
                    is OptState.Running -> {
                        val steps = listOf(R.string.opt_step_analyze, R.string.opt_step_close, R.string.opt_step_cache, R.string.opt_step_memory)
                        Text(stringResource(steps[opt.step.coerceIn(0, steps.lastIndex)]), textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(progress = { opt.progress }, modifier = Modifier.fillMaxWidth())
                    }
                    is OptState.Done -> {
                        Text(stringResource(R.string.opt_closed_fmt, opt.closed))
                        Text(stringResource(R.string.opt_ram_fmt, Fmt.bytes(context, opt.freedRam)))
                        Text(stringResource(R.string.opt_cache_fmt, Fmt.bytes(context, opt.cleaned)))
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.opt_score_fmt, opt.scoreBefore, opt.scoreAfter), fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.opt_hint), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                    else -> Unit
                }
            }
        },
        confirmButton = {
            if (opt is OptState.Done) TextButton(onClick = onDismiss, modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                Text(stringResource(R.string.ok))
            }
        },
    )
}
