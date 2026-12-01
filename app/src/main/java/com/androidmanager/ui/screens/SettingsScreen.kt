@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.androidmanager.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FormatPaint
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.androidmanager.BuildConfig
import com.androidmanager.R
import com.androidmanager.data.IconManager
import com.androidmanager.data.Permissions
import com.androidmanager.data.Prefs
import com.androidmanager.data.SystemInfo
import com.androidmanager.data.ThemeMode
import com.androidmanager.ui.LocalSnackbar
import com.androidmanager.ui.components.AmCard
import com.androidmanager.ui.components.CardHeader
import com.androidmanager.ui.components.InfoRow
import com.androidmanager.ui.components.ScreenHeader
import com.androidmanager.ui.components.focusRing
import com.androidmanager.ui.icon.GearGeometry
import com.androidmanager.ui.icon.GearLogo
import com.androidmanager.ui.icon.LogoShape
import com.androidmanager.ui.theme.AccentPalette

@Composable
fun SettingsScreen(nav: NavHostController) {
    val context = LocalContext.current
    val snack = LocalSnackbar.current
    val theme by Prefs.themeMode.collectAsStateWithLifecycle()
    val dynamic by Prefs.dynamicColor.collectAsStateWithLifecycle()
    val amoled by Prefs.amoled.collectAsStateWithLifecycle()
    val accent by Prefs.accent.collectAsStateWithLifecycle()
    val language = remember { Prefs.currentLanguage() }
    var preset by remember { mutableStateOf(IconManager.currentPreset(context)) }
    // re-read permission states whenever the screen resumes
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val usage = remember(tick) { Permissions.hasUsageAccess(context) }
    val storage = remember(tick) { Permissions.hasStorage(context) }
    val access = remember(tick) { Permissions.isAccessibilityEnabled(context) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(stringResource(R.string.nav_settings))
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(360.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalItemSpacing = 12.dp,
            modifier = Modifier.weight(1f)
        ) {
            // Language
            item {
                AmCard {
                    CardHeader(Icons.Filled.Language, stringResource(R.string.language))
                    listOf(
                        "" to stringResource(R.string.lang_auto),
                        "ru" to "Русский",
                        "en" to "English",
                    ).forEach { (tag, name) ->
                        RadioRow(name, selected = language == tag) { if (language != tag) Prefs.setLanguage(tag) }
                    }
                    Text(stringResource(R.string.lang_auto_hint), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }
            }
            // Theme
            item {
                AmCard {
                    CardHeader(Icons.Filled.Palette, stringResource(R.string.theme))
                    ThemeMode.entries.forEach { m ->
                        RadioRow(stringResource(when (m) {
                            ThemeMode.SYSTEM -> R.string.theme_system
                            ThemeMode.LIGHT -> R.string.theme_light
                            ThemeMode.DARK -> R.string.theme_dark
                        }), selected = theme == m) { Prefs.setThemeMode(m) }
                    }
                    if (Build.VERSION.SDK_INT >= 31) SwitchRow(stringResource(R.string.dynamic_color), dynamic) { Prefs.setDynamicColor(it) }
                    SwitchRow(stringResource(R.string.amoled), amoled) { Prefs.setAmoled(it) }
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.accent_color), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AccentPalette.forEach { c ->
                            ColorDot(Color(c), selected = !dynamic && accent == c) {
                                Prefs.setAccent(c); if (dynamic) Prefs.setDynamicColor(false)
                            }
                        }
                    }
                }
            }
            // Launcher icon
            item {
                AmCard {
                    CardHeader(Icons.Filled.FormatPaint, stringResource(R.string.app_icon))
                    Text(stringResource(R.string.app_icon_desc), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        GearGeometry.presets.forEach { p ->
                            val sel = preset == p.id
                            Box(
                                Modifier
                                    .size(60.dp)
                                    .focusRing(CircleShape)
                                    .clip(CircleShape)
                                    .border(if (sel) 3.dp else 0.dp, if (sel) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
                                    .clickable(role = Role.RadioButton) {
                                        IconManager.applyPreset(context, p.id)
                                        preset = p.id
                                        snack(context.getString(R.string.icon_changed))
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                GearLogo(Prefs.presetColors(p.id), Modifier.size(54.dp), LogoShape.CIRCLE)
                                if (sel) Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.align(Alignment.BottomEnd).size(18.dp).background(Color.White, CircleShape))
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { nav.navigate("icon_studio") }, modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                        Icon(Icons.Filled.Palette, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.icon_studio))
                    }
                }
            }
            // Permissions
            item {
                AmCard {
                    CardHeader(Icons.Filled.Shield, stringResource(R.string.permissions))
                    PermRow(Icons.Filled.QueryStats, stringResource(R.string.perm_usage_title), usage) { Permissions.openUsageAccess(context) }
                    PermRow(Icons.Filled.SdStorage, stringResource(R.string.perm_storage_title), storage) { Permissions.openAllFilesAccess(context) }
                    PermRow(Icons.Filled.Accessibility, stringResource(R.string.perm_access_title), access) { Permissions.openAccessibility(context) }
                    Text(stringResource(R.string.perm_tv_hint, context.packageName), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                }
            }
            // About
            item {
                AmCard {
                    CardHeader(Icons.Filled.Info, stringResource(R.string.about))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val logo by Prefs.logo.collectAsStateWithLifecycle()
                        GearLogo(logo, Modifier.size(56.dp), LogoShape.SQUIRCLE, spinning = true, periodMs = 12000)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.version_short_fmt, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    InfoRow(stringResource(R.string.package_name), context.packageName)
                    InfoRow(stringResource(R.string.device_type), stringResource(when (SystemInfo.deviceType(context)) {
                        com.androidmanager.data.DeviceType.TV -> R.string.type_tv
                        com.androidmanager.data.DeviceType.TABLET -> R.string.type_tablet
                        com.androidmanager.data.DeviceType.PHONE -> R.string.type_phone
                    }))
                    Text(stringResource(R.string.about_limits), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun RadioRow(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().focusRing(RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp))
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SwitchRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().focusRing(RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Switch) { onChange(!checked) }
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
fun ColorDot(color: Color, selected: Boolean, size: Int = 40, onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp).focusRing(CircleShape).clip(CircleShape).background(color)
            .border(2.dp, if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (selected) Icon(Icons.Filled.Check, null, tint = if (color.red + color.green + color.blue > 2.1f) Color.Black else Color.White)
    }
}

@Composable
private fun PermRow(icon: ImageVector, title: String, granted: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(stringResource(if (granted) R.string.granted else R.string.not_granted), style = MaterialTheme.typography.labelSmall,
                color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        }
        OutlinedButton(onClick = onClick, modifier = Modifier.focusRing(RoundedCornerShape(50))) {
            Text(stringResource(if (granted) R.string.open else R.string.grant))
        }
    }
}
