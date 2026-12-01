@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.androidmanager.ui.screens

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.androidmanager.data.AppSizes
import com.androidmanager.data.Fmt
import com.androidmanager.data.Permissions
import com.androidmanager.data.PermissionEntry
import com.androidmanager.data.ProcessManager
import com.androidmanager.data.UsageEntry
import com.androidmanager.ui.LocalSnackbar
import com.androidmanager.ui.components.ActionButton
import com.androidmanager.ui.components.AmCard
import com.androidmanager.ui.components.AppIcon
import com.androidmanager.ui.components.CardHeader
import com.androidmanager.ui.components.CenterLoading
import com.androidmanager.ui.components.EmptyState
import com.androidmanager.ui.components.InfoRow
import com.androidmanager.ui.components.focusRing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DetailsState(
    val loading: Boolean = true,
    val app: AppEntry? = null,
    val sizes: AppSizes? = null,
    val usage: UsageEntry? = null,
    val permissions: List<PermissionEntry> = emptyList(),
)

class AppDetailsViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()
    private val _state = MutableStateFlow(DetailsState())
    val state = _state.asStateFlow()

    fun load(pkg: String) = viewModelScope.launch {
        val a = AppRepository.loadApp(ctx, pkg)
        val sizes = withContext(Dispatchers.IO) { AppRepository.sizes(ctx, pkg) }
        val usage = withContext(Dispatchers.IO) { AppRepository.usage(ctx, 7)[pkg] }
        val perms = AppRepository.permissions(ctx, pkg)
        _state.value = DetailsState(false, a, sizes, usage, perms)
    }

    fun export(app: AppEntry, onDone: (String?) -> Unit) = viewModelScope.launch {
        onDone(AppRepository.exportApk(ctx, app))
    }
}

@Composable
fun AppDetailsScreen(pkg: String, nav: NavHostController, vm: AppDetailsViewModel = viewModel()) {
    val st by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snack = LocalSnackbar.current
    var showAllPerms by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.load(pkg) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { nav.popBackStack() }, modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
            }
            Text(stringResource(R.string.app_details), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        if (st.loading) { CenterLoading(); return@Column }
        val a = st.app
        if (a == null) {
            // app was uninstalled
            EmptyState(Icons.Filled.CheckCircle, stringResource(R.string.app_removed))
            return@Column
        }
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(360.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalItemSpacing = 12.dp,
            modifier = Modifier.weight(1f)
        ) {
            item(span = StaggeredGridItemSpan.FullLine) {
                AmCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(a.packageName, 64.dp)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(a.packageName, style = MaterialTheme.typography.bodySmall)
                            Text(stringResource(R.string.version_fmt, a.versionName, a.versionCode), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val launch = AppRepository.launchIntent(context, a.packageName)
                        ActionButton(Icons.AutoMirrored.Filled.OpenInNew, stringResource(R.string.open), {
                            launch?.let { Permissions.safeStart(context, it) }
                        }, enabled = launch != null)
                        ActionButton(Icons.Filled.Close, stringResource(R.string.close), {
                            vm.viewModelScope.launch {
                                val r = ProcessManager.killBackground(context, listOf(a.packageName))
                                snack(context.getString(R.string.boost_result, r.closed, Fmt.bytes(context, r.freedBytes)))
                            }
                        })
                        ActionButton(Icons.Filled.StopCircle, stringResource(R.string.force_stop), {
                            if (!ProcessManager.forceStop(context, listOf(a.packageName))) snack(context.getString(R.string.force_stop_manual))
                        }, enabled = a.packageName != context.packageName)
                        ActionButton(Icons.Filled.Cached, stringResource(R.string.clear_cache), {
                            snack(context.getString(R.string.clear_cache_hint))
                            Permissions.openAppDetails(context, a.packageName)
                        })
                        ActionButton(Icons.Filled.Info, stringResource(R.string.app_info), {
                            Permissions.openAppDetails(context, a.packageName)
                        })
                        ActionButton(Icons.Filled.Download, stringResource(R.string.export_apk), {
                            vm.export(a) { path ->
                                snack(if (path != null) context.getString(R.string.exported_fmt, path) else context.getString(R.string.export_failed))
                            }
                        })
                        if (!a.isSystem || a.isUpdatedSystem) ActionButton(Icons.Filled.Delete,
                            stringResource(if (a.isUpdatedSystem) R.string.uninstall_updates else R.string.uninstall), {
                                Permissions.uninstall(context, a.packageName)
                            })
                    }
                }
            }
            item {
                AmCard {
                    CardHeader(Icons.Filled.Info, stringResource(R.string.information))
                    InfoRow(stringResource(R.string.type), stringResource(if (a.isSystem) R.string.system else R.string.user_app))
                    InfoRow(stringResource(R.string.state), stringResource(when {
                        !a.enabled -> R.string.disabled
                        a.stopped -> R.string.state_stopped
                        else -> R.string.state_active
                    }))
                    InfoRow(stringResource(R.string.installed), Fmt.date(context, a.installTime))
                    InfoRow(stringResource(R.string.updated), Fmt.date(context, a.updateTime))
                    InfoRow("Target SDK", a.targetSdk.toString())
                    if (a.minSdk > 0) InfoRow("Min SDK", a.minSdk.toString())
                    InfoRow("UID", a.uid.toString())
                    InfoRow(stringResource(R.string.apk_path), a.sourceDir)
                    InfoRow(stringResource(R.string.data_path), a.dataDir)
                }
            }
            item {
                AmCard {
                    CardHeader(Icons.Filled.Storage, stringResource(R.string.storage))
                    val s = st.sizes
                    if (s == null) {
                        Text(stringResource(R.string.sizes_unavailable), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (!Permissions.hasUsageAccess(context)) TextButton(onClick = { Permissions.openUsageAccess(context) },
                            modifier = Modifier.focusRing(RoundedCornerShape(50))) { Text(stringResource(R.string.grant)) }
                    } else {
                        InfoRow(stringResource(R.string.size_app), Fmt.bytes(context, s.app))
                        InfoRow(stringResource(R.string.size_data), Fmt.bytes(context, (s.data - s.cache).coerceAtLeast(0)))
                        InfoRow(stringResource(R.string.size_cache), Fmt.bytes(context, s.cache))
                        InfoRow(stringResource(R.string.size_total), Fmt.bytes(context, s.total))
                    }
                }
            }
            item {
                AmCard {
                    CardHeader(Icons.Filled.Timer, stringResource(R.string.usage))
                    val u = st.usage
                    if (u == null) Text(stringResource(R.string.usage_unavailable), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else {
                        InfoRow(stringResource(R.string.last_used), Fmt.ago(context, u.lastUsed))
                        InfoRow(stringResource(R.string.week_usage), Fmt.duration(context, u.foregroundMs))
                    }
                }
            }
            item(span = StaggeredGridItemSpan.FullLine) {
                AmCard {
                    CardHeader(Icons.Filled.Lock, stringResource(R.string.permissions_fmt, st.permissions.size))
                    val list = if (showAllPerms) st.permissions else st.permissions.take(12)
                    list.forEach { p ->
                        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (p.granted) Icons.Filled.CheckCircle else Icons.Filled.Close, null,
                                Modifier.size(16.dp),
                                tint = if (p.granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(p.name.removePrefix("android.permission."), style = MaterialTheme.typography.bodySmall,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (st.permissions.size > 12) TextButton(onClick = { showAllPerms = !showAllPerms },
                        modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                        Text(stringResource(if (showAllPerms) R.string.show_less else R.string.show_all))
                    }
                }
            }
        }
    }
}
