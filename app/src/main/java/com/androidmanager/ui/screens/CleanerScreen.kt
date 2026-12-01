@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.androidmanager.ui.screens

import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.storage.StorageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.androidmanager.R
import com.androidmanager.data.AppEntry
import com.androidmanager.data.AppRepository
import com.androidmanager.data.Cleaner
import com.androidmanager.data.Fmt
import com.androidmanager.data.JunkItem
import com.androidmanager.data.JunkType
import com.androidmanager.data.MemInfo
import com.androidmanager.data.Permissions
import com.androidmanager.data.ProcessManager
import com.androidmanager.data.ScanProgress
import com.androidmanager.data.SystemInfo
import com.androidmanager.ui.LocalSnackbar
import com.androidmanager.ui.components.ActionButton
import com.androidmanager.ui.components.AmCard
import com.androidmanager.ui.components.AppIcon
import com.androidmanager.ui.components.CardHeader
import com.androidmanager.ui.components.PermissionBanner
import com.androidmanager.ui.components.ScreenHeader
import com.androidmanager.ui.components.UsageBar
import com.androidmanager.ui.components.focusRing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AppCache(val app: AppEntry, val cache: Long)

data class CleanerState(
    val mem: MemInfo? = null,
    val storagePerm: Boolean = false,
    val usageAccess: Boolean = false,
    val scanning: Boolean = false,
    val progress: ScanProgress? = null,
    val junk: List<JunkItem>? = null,
    val selectedTypes: Set<JunkType> = JunkType.entries.toSet() - JunkType.LARGE,
    val appCaches: List<AppCache>? = null,
    val ownCache: Long = 0,
)

class CleanerViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()
    private val _state = MutableStateFlow(CleanerState())
    val state = _state.asStateFlow()
    private var scanJob: Job? = null

    fun refresh() = viewModelScope.launch {
        val usage = Permissions.hasUsageAccess(ctx)
        _state.value = _state.value.copy(
            mem = SystemInfo.memory(ctx),
            storagePerm = Permissions.hasStorage(ctx),
            usageAccess = usage,
            ownCache = withContext(Dispatchers.IO) { Cleaner.ownCacheSize(ctx) },
        )
        if (usage && Build.VERSION.SDK_INT >= 26) loadAppCaches()
    }

    private suspend fun loadAppCaches() {
        val list = withContext(Dispatchers.IO) {
            AppRepository.loadApps(ctx).mapNotNull { a ->
                AppRepository.sizes(ctx, a.packageName)?.let { AppCache(a, it.cache) }
            }.filter { it.cache > 0 }.sortedByDescending { it.cache }
        }
        _state.value = _state.value.copy(appCaches = list)
    }

    fun boost(onDone: (Int, Long) -> Unit) = viewModelScope.launch {
        val apps = AppRepository.loadApps(ctx)
        val r = ProcessManager.killBackground(ctx, ProcessManager.killCandidates(ctx, apps))
        _state.value = _state.value.copy(mem = SystemInfo.memory(ctx))
        onDone(r.closed, r.freedBytes)
    }

    fun clearOwn(onDone: (Long) -> Unit) = viewModelScope.launch {
        val freed = withContext(Dispatchers.IO) { Cleaner.clearOwnCache(ctx) }
        _state.value = _state.value.copy(ownCache = 0)
        onDone(freed)
    }

    fun scan() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            _state.value = _state.value.copy(scanning = true, junk = null, progress = null)
            val res = runCatching {
                Cleaner.scan(ctx) { p -> _state.value = _state.value.copy(progress = p) }
            }.getOrDefault(emptyList())
            _state.value = _state.value.copy(scanning = false, junk = res)
        }
    }

    fun toggleType(t: JunkType) {
        val s = _state.value
        _state.value = s.copy(selectedTypes = if (t in s.selectedTypes) s.selectedTypes - t else s.selectedTypes + t)
    }

    fun deleteSelected(onDone: (Long) -> Unit) = viewModelScope.launch {
        val s = _state.value
        val items = s.junk.orEmpty().filter { it.type in s.selectedTypes }
        val freed = Cleaner.delete(items)
        _state.value = _state.value.copy(junk = s.junk.orEmpty().filter { it.type !in s.selectedTypes })
        onDone(freed)
        refresh()
    }
}

private fun JunkType.label(): Int = when (this) {
    JunkType.APP_CACHE -> R.string.junk_app_cache
    JunkType.TEMP -> R.string.junk_temp
    JunkType.LOG -> R.string.junk_log
    JunkType.THUMBNAILS -> R.string.junk_thumbs
    JunkType.APK -> R.string.junk_apk
    JunkType.EMPTY_DIR -> R.string.junk_empty
    JunkType.LARGE -> R.string.junk_large
}

@Composable
fun CleanerScreen(vm: CleanerViewModel = viewModel()) {
    val st by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snack = LocalSnackbar.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }

    val storagePermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.refresh() }
    val clearAllCacheLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { vm.refresh() }
    val requestStorage = {
        if (Build.VERSION.SDK_INT >= 30) Permissions.openAllFilesAccess(context)
        else storagePermLauncher.launch(Permissions.legacyStoragePermissions)
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(stringResource(R.string.nav_cleaner), stringResource(R.string.cleaner_subtitle))
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(360.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalItemSpacing = 12.dp,
            modifier = Modifier.weight(1f)
        ) {
            // RAM
            st.mem?.let { mem ->
                item {
                    AmCard {
                        CardHeader(Icons.Filled.Memory, stringResource(R.string.ram)) {
                            Text(Fmt.percent(mem.usedFraction), fontWeight = FontWeight.Bold)
                        }
                        UsageBar(mem.usedFraction)
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.free_fmt, Fmt.bytes(context, mem.avail)), style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(10.dp))
                        ActionButton(Icons.Filled.Memory, stringResource(R.string.clean_ram), {
                            vm.boost { n, f -> snack(context.getString(R.string.boost_result, n, Fmt.bytes(context, f))) }
                        })
                    }
                }
            }
            // System cache
            item {
                AmCard {
                    CardHeader(Icons.Filled.Cached, stringResource(R.string.system_cache))
                    Text(stringResource(R.string.system_cache_desc), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    if (Build.VERSION.SDK_INT >= 30) {
                        ActionButton(Icons.Filled.DeleteSweep, stringResource(R.string.clear_all_cache), {
                            if (!Permissions.hasStorage(context)) {
                                snack(context.getString(R.string.need_all_files))
                                Permissions.openAllFilesAccess(context)
                            } else {
                                runCatching { clearAllCacheLauncher.launch(Intent(StorageManager.ACTION_CLEAR_APP_CACHE)) }
                                    .onFailure { Permissions.openStorageSettings(context) }
                            }
                        })
                    } else {
                        ActionButton(Icons.Filled.SdStorage, stringResource(R.string.open_storage_settings), {
                            Permissions.openStorageSettings(context)
                        })
                    }
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.own_cache_fmt, Fmt.bytes(context, st.ownCache)),
                            style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { vm.clearOwn { snack(context.getString(R.string.cleaned_fmt, Fmt.bytes(context, it))) } },
                            modifier = Modifier.focusRing(RoundedCornerShape(50))) { Text(stringResource(R.string.clear)) }
                    }
                }
            }
            // Junk files
            item(span = StaggeredGridItemSpan.FullLine) {
                AmCard {
                    CardHeader(Icons.Filled.Folder, stringResource(R.string.junk_files))
                    if (!st.storagePerm) {
                        PermissionBanner(Icons.Filled.SdStorage, stringResource(R.string.perm_storage_title),
                            stringResource(R.string.perm_storage_desc), stringResource(R.string.grant), { requestStorage() })
                        return@AmCard
                    }
                    if (st.scanning) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        val p = st.progress
                        Text(stringResource(R.string.scanning_fmt, p?.scannedFiles ?: 0, Fmt.bytes(context, p?.found ?: 0)),
                            style = MaterialTheme.typography.bodySmall)
                        Text(p?.currentPath.orEmpty(), style = MaterialTheme.typography.labelSmall, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        val junk = st.junk
                        if (junk == null) {
                            Text(stringResource(R.string.junk_desc), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = { vm.scan() }, modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                                Text(stringResource(R.string.scan))
                            }
                        } else {
                            val groups = junk.groupBy { it.type }
                            if (groups.isEmpty()) Text(stringResource(R.string.junk_none))
                            JunkType.entries.forEach { type ->
                                val list = groups[type] ?: return@forEach
                                val size = list.sumOf { it.size }
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(type in st.selectedTypes, { vm.toggleType(type) },
                                        modifier = Modifier.focusRing(RoundedCornerShape(50)))
                                    Column(Modifier.weight(1f)) {
                                        Text(stringResource(type.label()), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Text(stringResource(R.string.items_fmt, list.size), style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(Fmt.bytes(context, size), style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            val total = junk.filter { it.type in st.selectedTypes }.sumOf { it.size }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { vm.deleteSelected { snack(context.getString(R.string.cleaned_fmt, Fmt.bytes(context, it))) } },
                                    enabled = junk.any { it.type in st.selectedTypes },
                                    modifier = Modifier.focusRing(RoundedCornerShape(50))
                                ) { Text(stringResource(R.string.delete_fmt, Fmt.bytes(context, total))) }
                                OutlinedButton(onClick = { vm.scan() }, modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                                    Text(stringResource(R.string.rescan))
                                }
                            }
                            if (JunkType.LARGE in st.selectedTypes) {
                                Spacer(Modifier.height(6.dp))
                                Text(stringResource(R.string.large_warning), style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
            // App caches
            item(span = StaggeredGridItemSpan.FullLine) {
                AmCard {
                    CardHeader(Icons.Filled.Search, stringResource(R.string.app_caches))
                    when {
                        Build.VERSION.SDK_INT < 26 -> Text(stringResource(R.string.app_caches_old), style = MaterialTheme.typography.bodySmall)
                        !st.usageAccess -> PermissionBanner(Icons.Filled.QueryStats, stringResource(R.string.perm_usage_title),
                            stringResource(R.string.perm_usage_desc), stringResource(R.string.grant), { Permissions.openUsageAccess(context) })
                        st.appCaches == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        else -> {
                            val list = st.appCaches.orEmpty()
                            Text(stringResource(R.string.app_caches_desc_fmt, Fmt.bytes(context, list.sumOf { it.cache })),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(8.dp))
                            list.take(30).forEach { c ->
                                AmCard(
                                    Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                    onClick = { Permissions.openAppDetails(context, c.app.packageName) },
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        AppIcon(c.app.packageName, 32.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Text(c.app.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(Fmt.bytes(context, c.cache), fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
