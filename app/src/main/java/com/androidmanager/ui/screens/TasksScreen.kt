@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.androidmanager.ui.screens

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.androidmanager.data.Fmt
import com.androidmanager.data.MemInfo
import com.androidmanager.data.Permissions
import com.androidmanager.data.Prefs
import com.androidmanager.data.ProcessManager
import com.androidmanager.data.SystemInfo
import com.androidmanager.data.UsageEntry
import com.androidmanager.ui.LocalSnackbar
import com.androidmanager.ui.components.ActionButton
import com.androidmanager.ui.components.AmCard
import com.androidmanager.ui.components.AppIcon
import com.androidmanager.ui.components.CardHeader
import com.androidmanager.ui.components.CenterLoading
import com.androidmanager.ui.components.EmptyState
import com.androidmanager.ui.components.PermissionBanner
import com.androidmanager.ui.components.Pill
import com.androidmanager.ui.components.ScreenHeader
import com.androidmanager.ui.components.UsageBar
import com.androidmanager.ui.components.focusRing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class TaskItem(val app: AppEntry, val usage: UsageEntry?, val hasService: Boolean)

data class TasksState(
    val loading: Boolean = true,
    val items: List<TaskItem> = emptyList(),
    val selected: Set<String> = emptySet(),
    val mem: MemInfo? = null,
    val usageAccess: Boolean = false,
    val accessibility: Boolean = false,
)

class TasksViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()
    private val _state = MutableStateFlow(TasksState())
    val state = _state.asStateFlow()

    fun refresh() = viewModelScope.launch {
        val apps = AppRepository.loadApps(ctx)
        val usage = AppRepository.usage(ctx, 1)
        val services = AppRepository.runningServicePackages(ctx)
        val showSystem = Prefs.showSystemTasks.value
        val items = apps.asSequence()
            .filter { it.packageName != ctx.packageName && !it.stopped }
            .filter { showSystem || !it.isSystem || it.isUpdatedSystem }
            .map { TaskItem(it, usage[it.packageName], it.packageName in services) }
            .sortedWith(compareByDescending<TaskItem> { it.usage?.lastUsed ?: 0L }.thenBy { it.app.label.lowercase() })
            .toList()
        val keep = _state.value.selected.filter { s -> items.any { it.app.packageName == s } }.toSet()
        _state.value = TasksState(
            loading = false, items = items, selected = keep, mem = SystemInfo.memory(ctx),
            usageAccess = Permissions.hasUsageAccess(ctx), accessibility = Permissions.isAccessibilityEnabled(ctx)
        )
    }

    fun toggle(pkg: String) {
        val s = _state.value
        _state.value = s.copy(selected = if (pkg in s.selected) s.selected - pkg else s.selected + pkg)
    }

    fun selectAll() {
        val s = _state.value
        _state.value = s.copy(selected = if (s.selected.size == s.items.size) emptySet() else s.items.map { it.app.packageName }.toSet())
    }

    fun close(pkgs: Collection<String>, onDone: (Int, Long) -> Unit) = viewModelScope.launch {
        val r = ProcessManager.killBackground(ctx, pkgs)
        _state.value = _state.value.copy(selected = emptySet())
        refresh()
        onDone(r.closed, r.freedBytes)
    }

    fun forceStop(pkgs: List<String>): Boolean = ProcessManager.forceStop(ctx, pkgs)
}

@Composable
fun TasksScreen(nav: NavHostController, vm: TasksViewModel = viewModel()) {
    val st by vm.state.collectAsStateWithLifecycle()
    val showSystem by Prefs.showSystemTasks.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snack = LocalSnackbar.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }

    val onClosed: (Int, Long) -> Unit = { n, freed -> snack(context.getString(R.string.boost_result, n, Fmt.bytes(context, freed))) }
    val doForceStop: (List<String>) -> Unit = { pkgs ->
        if (!vm.forceStop(pkgs)) snack(context.getString(R.string.force_stop_manual))
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            stringResource(R.string.nav_tasks),
            stringResource(R.string.tasks_subtitle_fmt, st.items.size)
        ) {
            IconButton(onClick = { vm.selectAll() }, modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                Icon(Icons.Filled.SelectAll, stringResource(R.string.select_all))
            }
            IconButton(onClick = { vm.refresh() }, modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                Icon(Icons.Filled.Refresh, stringResource(R.string.refresh))
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(360.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            st.mem?.let { mem ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    AmCard {
                        CardHeader(Icons.Filled.Memory, stringResource(R.string.ram)) {
                            Text(Fmt.percent(mem.usedFraction), fontWeight = FontWeight.Bold)
                        }
                        UsageBar(mem.usedFraction)
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.used_of_fmt, Fmt.bytes(context, mem.used), Fmt.bytes(context, mem.total)),
                            style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val target = if (st.selected.isNotEmpty()) st.selected else st.items.map { it.app.packageName }
                            ActionButton(Icons.Filled.Close,
                                stringResource(if (st.selected.isNotEmpty()) R.string.close_selected else R.string.close_all),
                                { vm.close(target, onClosed) }, enabled = target.isNotEmpty())
                            ActionButton(Icons.Filled.StopCircle, stringResource(R.string.force_stop),
                                { doForceStop(target.toList()) }, enabled = target.isNotEmpty())
                        }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = showSystem,
                        onClick = { Prefs.setShowSystemTasks(!showSystem); vm.refresh() },
                        label = { Text(stringResource(R.string.show_system)) },
                        leadingIcon = if (showSystem) { { Icon(Icons.Filled.CheckCircle, null) } } else null,
                        modifier = Modifier.focusRing(RoundedCornerShape(8.dp))
                    )
                    if (st.selected.isNotEmpty()) Text(stringResource(R.string.selected_fmt, st.selected.size),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (!st.usageAccess) item(span = { GridItemSpan(maxLineSpan) }) {
                PermissionBanner(Icons.Filled.QueryStats, stringResource(R.string.perm_usage_title),
                    stringResource(R.string.perm_usage_desc), stringResource(R.string.grant),
                    { Permissions.openUsageAccess(context) })
            }
            if (!st.accessibility) item(span = { GridItemSpan(maxLineSpan) }) {
                PermissionBanner(Icons.Filled.Accessibility, stringResource(R.string.perm_access_title),
                    stringResource(R.string.perm_access_desc), stringResource(R.string.enable),
                    { Permissions.openAccessibility(context) })
            }
            if (st.loading) item(span = { GridItemSpan(maxLineSpan) }) { CenterLoading() }
            else if (st.items.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(Icons.Filled.CheckCircle, stringResource(R.string.no_active_apps))
            }
            items(st.items, key = { it.app.packageName }) { t ->
                TaskRow(
                    t, selected = t.app.packageName in st.selected,
                    onToggle = { vm.toggle(t.app.packageName) },
                    onOpen = { nav.navigate("app/${t.app.packageName}") },
                    onClose = { vm.close(listOf(t.app.packageName), onClosed) },
                    onForceStop = { doForceStop(listOf(t.app.packageName)) },
                )
            }
        }
    }
}

@Composable
private fun TaskRow(
    t: TaskItem, selected: Boolean, onToggle: () -> Unit, onOpen: () -> Unit,
    onClose: () -> Unit, onForceStop: () -> Unit,
) {
    val context = LocalContext.current
    AmCard(onClick = onOpen, containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = selected, onCheckedChange = { onToggle() }, modifier = Modifier.focusRing(RoundedCornerShape(50)))
            AppIcon(t.app.packageName, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t.app.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                val line = buildList {
                    t.usage?.let {
                        add(context.getString(R.string.last_used_fmt, Fmt.ago(context, it.lastUsed)))
                        if (it.foregroundMs > 0) add(context.getString(R.string.today_fmt, Fmt.duration(context, it.foregroundMs)))
                    }
                }.joinToString(" · ")
                if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(stringResource(if (t.hasService) R.string.state_running else R.string.state_active))
                    if (t.app.isSystem) Pill(stringResource(R.string.system),
                        MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                }
            }
            IconButton(onClick = onClose, modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                Icon(Icons.Filled.Close, stringResource(R.string.close))
            }
            IconButton(onClick = onForceStop, modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                Icon(Icons.Filled.StopCircle, stringResource(R.string.force_stop), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}
