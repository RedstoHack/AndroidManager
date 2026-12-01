@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.androidmanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.androidmanager.R
import com.androidmanager.data.IconManager
import com.androidmanager.data.Prefs
import com.androidmanager.ui.LocalSnackbar
import com.androidmanager.ui.components.AmCard
import com.androidmanager.ui.components.focusRing
import com.androidmanager.ui.icon.GearLogo
import com.androidmanager.ui.icon.LogoShape

private val Swatches = listOf(
    0xFFFFFFFFL, 0xFFECEFF1L, 0xFFB0BEC5L, 0xFF607D8BL, 0xFF263238L, 0xFF000000L,
    0xFFE53935L, 0xFFD81B60L, 0xFF8E24AAL, 0xFF5E35B1L, 0xFF3949ABL, 0xFF1E88E5L,
    0xFF039BE5L, 0xFF00ACC1L, 0xFF00897BL, 0xFF43A047L, 0xFF7CB342L, 0xFFC0CA33L,
    0xFFFDD835L, 0xFFFFB300L, 0xFFFB8C00L, 0xFFF4511EL, 0xFF6D4C41L, 0xFF0D1B2AL,
    0xFF00E5FFL, 0xFFC6FF00L, 0xFFFF4081L, 0xFFFFC107L, 0xFFBBDEFBL, 0xFFE0F2F1L,
)

private fun toHsv(c: Long): FloatArray = FloatArray(3).also { android.graphics.Color.colorToHSV(c.toInt(), it) }
private fun fromHsv(h: Float, s: Float, v: Float): Long =
    android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)).toLong() and 0xFFFFFFFFL

@Composable
fun IconStudioScreen(nav: NavHostController) {
    val context = LocalContext.current
    val snack = LocalSnackbar.current
    val current by remember { mutableStateOf(Prefs.logo.value) }
    var colors by remember { mutableStateOf(current) }
    var target by remember { mutableIntStateOf(0) } // 0 bg, 1..3 gears
    var linkGears by remember { mutableStateOf(false) }
    var spinning by remember { mutableStateOf(true) }

    fun valueOf(t: Int): Long = when (t) { 0 -> colors.bg; 1 -> colors.gear1; 2 -> colors.gear2; else -> colors.gear3 }
    fun set(t: Int, v: Long) {
        colors = when {
            t == 0 -> colors.copy(bg = v)
            linkGears -> colors.copy(gear1 = v, gear2 = v, gear3 = v)
            t == 1 -> colors.copy(gear1 = v)
            t == 2 -> colors.copy(gear2 = v)
            else -> colors.copy(gear3 = v)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { nav.popBackStack() }, modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
            }
            Text(stringResource(R.string.icon_studio), style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = { colors = Prefs.presetColors("blue") }, modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                Icon(Icons.Filled.Refresh, stringResource(R.string.reset))
            }
        }
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(360.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalItemSpacing = 12.dp,
            modifier = Modifier.weight(1f)
        ) {
            item {
                AmCard {
                    Row(horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()) {
                        GearLogo(colors, Modifier.size(150.dp), LogoShape.CIRCLE, spinning = spinning)
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            GearLogo(colors, Modifier.size(56.dp), LogoShape.SQUIRCLE, spinning = spinning)
                            GearLogo(colors, Modifier.size(44.dp), LogoShape.SQUARE)
                            GearLogo(colors, Modifier.size(36.dp), LogoShape.NONE)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Text(stringResource(R.string.animate), Modifier.weight(1f))
                        Switch(spinning, { spinning = it }, modifier = Modifier.focusRing(RoundedCornerShape(50)))
                    }
                    Text(stringResource(R.string.icon_studio_desc), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = {
                        val ok = IconManager.pinCustomShortcut(context, colors)
                        snack(context.getString(if (ok) R.string.shortcut_requested else R.string.shortcut_unsupported))
                    }, modifier = Modifier.fillMaxWidth().focusRing(RoundedCornerShape(50))) {
                        Icon(Icons.Filled.AddCircle, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.add_to_home))
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = {
                        Prefs.setLogo(colors)
                        snack(context.getString(R.string.logo_applied))
                    }, modifier = Modifier.fillMaxWidth().focusRing(RoundedCornerShape(50))) {
                        Icon(Icons.Filled.Check, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.use_in_app))
                    }
                }
            }
            item {
                AmCard {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(R.string.background, R.string.gear_1, R.string.gear_2, R.string.gear_3).forEachIndexed { i, res ->
                            FilterChip(
                                selected = target == i, onClick = { target = i },
                                label = { Text(stringResource(res)) },
                                leadingIcon = {
                                    androidx.compose.foundation.layout.Box(
                                        Modifier.size(16.dp).background(Color(valueOf(i)), androidx.compose.foundation.shape.CircleShape)
                                            .border(1.dp, MaterialTheme.colorScheme.outline, androidx.compose.foundation.shape.CircleShape)
                                    )
                                },
                                modifier = Modifier.focusRing(RoundedCornerShape(8.dp))
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        Text(stringResource(R.string.same_color_gears), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Switch(linkGears, {
                            linkGears = it
                            if (it) colors = colors.copy(gear2 = colors.gear1, gear3 = colors.gear1)
                        }, modifier = Modifier.focusRing(RoundedCornerShape(50)))
                    }
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Swatches.forEach { c ->
                            ColorDot(Color(c), selected = valueOf(target) == c, size = 36) { set(target, c) }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    val hsv = toHsv(valueOf(target))
                    HsvSlider(stringResource(R.string.hue), hsv[0], 0f..360f) { set(target, fromHsv(it, hsv[1], hsv[2])) }
                    HsvSlider(stringResource(R.string.saturation), hsv[1], 0f..1f) { set(target, fromHsv(hsv[0], it, hsv[2])) }
                    HsvSlider(stringResource(R.string.brightness), hsv[2], 0f..1f) { set(target, fromHsv(hsv[0], hsv[1], it)) }
                    Text("#%06X".format(valueOf(target) and 0xFFFFFF), style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun HsvSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Slider(value = value.coerceIn(range), onValueChange = onChange, valueRange = range,
            modifier = Modifier.focusRing(RoundedCornerShape(50)))
    }
}

