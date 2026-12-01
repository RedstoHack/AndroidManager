@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.androidmanager.ui.screens

import android.app.Application
import android.os.Build
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.androidmanager.data.AppSizes
import com.androidmanager.data.Fmt
import com.androidmanager.data.Permissions
import com.androidmanager.data.ProcessManager
import com.androidmanager.ui.LocalSnackbar
import com.androidmanager.ui.components.AppIcon
import com.androidmanager.ui.components.CenterLoading
import com.androidmanager.ui.components.EmptyState
import com.androidmanager.ui.components.Pill
import com.androidmanager.ui.components.ScreenHeader
import com.androidmanager.ui.components.focusRing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppFilter { USER, SYSTEM, ALL }
enum class AppSort { NAME, SIZE, INSTALLED, UPDATED }

data class AppsState(
    val loading: Boolean = true,
    val all: List<AppEntry> = emptyList(),
    val sizes: Map<String, AppSizes> = emptyMap(),
    val query: String = "",
    val filter: AppFilter = AppFilter.USER,
    val sort: AppSort = AppSort.NAME,
    val selected: Set<String> = emptySet(),
) {
    val visible: List<AppEntry>
        get() {
            val q = query.trim().lowercase()
            val list = all.filter {
                when (filter) {
                    AppFilter.USER -> !it.isSystem || it.isUpdatedSystem
                    AppFilter.SYSTEM -> it.isSystem
                    AppFilter.ALL -> true
                }
            }.filter { q.isEmpty() || it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
            return when (sort) {
                AppSort.NAME -> list.sortedBy { it.label.lowercase() }
                AppSort.SIZE -> list.sortedByDescending { sizes[it.packageName]?.total ?: 0L }
                AppSort.INSTALLED -> list.sortedByDescending { it.installTime }
                AppSort.UPDATED -> list.sortedByDescending { it.updateTime }
            }
        }
}

class AppsViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()
    private val _state = MutableStateFlow(AppsState())
    val state = _state.asStateFlow()
    private var sizesLoaded = false

    fun refresh() = viewModelScope.launch {
        val apps = AppRepository.loadApps(ctx)
        _state.value = _state.value.copy(loading = false, all = apps,
            selected = _state.value.selected.filter { s -> apps.any { it.packageName == s } }.toSet())
        if (!sizesLoaded && Build.VERSION.SDK_INT >= 26 && Permissions.hasUsageAccess(ctx)) {
            sizesLoaded = true
            val map = HashMap<String, AppSizes>()
            withContext(Dispatchers.IO) {
                apps.forEachIndexed { i, a ->
                    AppRepository.sizes(ctx, a.packageName)?.let { map[a.packageName] = it }
                    if (i % 40 == 39) _state.value = _state.value.copy(sizes = HashMap(map))
                }
            }
            _state.value = _state.value.copy(sizes = map)
        }
    }

    fun setQuery(q: String) { _state.value = _state.value.copy(query = q) }
    fun setFilter(f: AppFilter) { _state.value = _state.value.copy(filter = f) }
    fun setSort(s: AppSort) { _state.value = _state.value.copy(sort = s) }
    fun toggle(pkg: String) {
        val s = _state.value
        _state.value = s.copy(selected = if (pkg in s.selected) s.selected - pkg else s.selected + pkg)
    }
    fun clearSelection() { _state.value = _state.value.copy(selected = emptySet()) }
}

@Composable
fun AppsScreen(nav: NavHostController, vm: AppsViewModel = viewModel()) {
    val st by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snack = LocalSnackbar.current
    var sortMenu by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
    val visible = remember(st) { st.visible }
    val selecting = st.selected.isNotEmpty()

    Column(Modifier.fillMaxSize()) {
        if (selecting) {
            ScreenHeader(stringResource(R.string.selected_fmt, st.selected.size)) {
                IconButton(onClick = {
                    if (!ProcessManager.forceStop(context, st.selected.toList())) snack(context.getString(R.string.force_stop_manual))
                    vm.clearSelection()
                }, modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                    Icon(Icons.Filled.StopCircle, stringResource(R.string.force_stop))
                }
                IconButton(onClick = {
                    st.selected.forEach { Permissions.uninstall(context, it) }
                    vm.clearSelection()
                }, modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                    Icon(Icons.Filled.Delete, stringResource(R.string.uninstall))
                }
                IconButton(onClick = { vm.clearSelection() }, modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                    Icon(Icons.Filled.Close, stringResource(R.string.cancel))
                }
            }
        } else {
            ScreenHeader(stringResource(R.string.nav_apps), stringResource(R.string.apps_count_fmt, visible.size)) {
                Box {
                    IconButton(onClick = { sortMenu = true }, modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                        Icon(Icons.AutoMirrored.Filled.Sort, stringResource(R.string.sort))
                    }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        AppSort.entries.forEach { s ->
                            DropdownMenuItem(
                                text = { Text(stringResource(when (s) {
                                    AppSort.NAME -> R.string.sort_name
                                    AppSort.SIZE -> R.string.sort_size
                                    AppSort.INSTALLED -> R.string.sort_installed
                                    AppSort.UPDATED -> R.string.sort_updated
                                })) },
                                leadingIcon = { RadioButton(selected = st.sort == s, onClick = null) },
                                onClick = { vm.setSort(s); sortMenu = false }
                            )
                        }
                    }
                }
            }
        }
        OutlinedTextField(
            value = st.query, onValueChange = vm::setQuery,
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            placeholder = { Text(stringResource(R.string.search_apps)) },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(AppFilter.entries.size) { i ->
                val f = AppFilter.entries[i]
                FilterChip(
                    selected = st.filter == f, onClick = { vm.setFilter(f) },
                    label = { Text(stringResource(when (f) {
                        AppFilter.USER -> R.string.filter_user
                        AppFilter.SYSTEM -> R.string.filter_system
                        AppFilter.ALL -> R.string.filter_all
                    })) },
                    modifier = Modifier.focusRing(RoundedCornerShape(8.dp))
                )
            }
        }
        if (st.loading) { CenterLoading(); return@Column }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(340.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (visible.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(Icons.Filled.Apps, stringResource(R.string.nothing_found))
            }
            items(visible, key = { it.packageName }) { a ->
                AppRow(
                    a, st.sizes[a.packageName], selected = a.packageName in st.selected, selecting = selecting,
                    onClick = { if (selecting) vm.toggle(a.packageName) else nav.navigate("app/${a.packageName}") },
                    onLongClick = { vm.toggle(a.packageName) }
                )
            }
        }
    }
}

@Composable
private fun AppRow(a: AppEntry, sizes: AppSizes?, selected: Boolean, selecting: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(18.dp)
    Card(
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth().focusRing(shape).clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selecting) Checkbox(checked = selected, onCheckedChange = null, modifier = Modifier.padding(end = 8.dp))
            AppIcon(a.packageName, 42.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(a.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${a.packageName} · ${a.versionName}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (sizes != null) Pill(Fmt.bytes(context, sizes.total))
                    if (a.isSystem) Pill(stringResource(R.string.system), MaterialTheme.colorScheme.tertiaryContainer,
                        MaterialTheme.colorScheme.onTertiaryContainer)
                    if (!a.enabled) Pill(stringResource(R.string.disabled), MaterialTheme.colorScheme.errorContainer,
                        MaterialTheme.colorScheme.onErrorContainer)
                    if (!a.stopped) Pill(stringResource(R.string.state_active))
                }
            }
        }
    }
}
