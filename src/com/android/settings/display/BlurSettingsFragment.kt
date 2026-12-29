/*
 * Copyright (C) 2026 Shinkai Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.android.settings.display

import android.app.WallpaperManager
import android.content.Context
import android.os.Bundle
import android.os.UserHandle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.android.internal.logging.nano.MetricsProto.MetricsEvent
import com.android.settings.R
import com.android.settings.SettingsPreferenceFragment
import com.android.settings.security.applock.ExpressiveCorners
import com.android.settings.security.applock.ExpressiveGroup
import com.android.settings.security.applock.ExpressiveScreen
import com.android.settings.security.applock.ExpressiveStatusChip
import com.android.settings.security.applock.ExpressiveSwitchRow
import com.android.settings.security.applock.ExpressiveTextButton
import com.android.settings.security.applock.ExpressiveTheme
import com.android.settings.security.applock.ExpressiveTone
import com.android.settings.security.applock.expressiveInset
import com.android.settingslib.spa.framework.theme.SettingsSpace
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class BlurSettingsFragment : SettingsPreferenceFragment() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requireActivity().title = getString(R.string.blur_settings_title)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = ComposeView(requireContext()).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            ExpressiveTheme {
                BlurSettingsContent()
            }
        }
    }

    override fun getMetricsCategory(): Int = MetricsEvent.VIEW_UNKNOWN

    companion object {
        private const val MIN_INTENSITY = 0
        private const val DEFAULT_INTENSITY = 100
        private const val MAX_INTENSITY = 200
        private const val STEP_SIZE = 5
        private const val SLIDER_STEPS = (MAX_INTENSITY - MIN_INTENSITY) / STEP_SIZE - 1
        private const val BASE_BLUR_RADIUS_DP = 34f
        private const val MAX_PREVIEW_BITMAP_PX = 720
    }

    @Composable
    private fun BlurSettingsContent() {
        val context = LocalContext.current
        val haptic = LocalHapticFeedback.current

        var intensity by remember {
            mutableIntStateOf(readBlurIntensity(context))
        }
        var expandedBlur by remember {
            mutableStateOf(readExpandedBlur(context))
        }

        val wallpaperBitmap by produceState<ImageBitmap?>(initialValue = null, context) {
            value = withContext(Dispatchers.IO) { loadWallpaperPreview(context) }
        }

        fun updateIntensity(newValue: Int) {
            val snapped = ((newValue.toFloat() / STEP_SIZE).roundToInt() * STEP_SIZE)
                .coerceIn(MIN_INTENSITY, MAX_INTENSITY)
            if (snapped != intensity) {
                intensity = snapped
                writeBlurIntensity(context, snapped)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }

        ExpressiveScreen {
            BlurPreviewCard(
                wallpaper = wallpaperBitmap,
                intensity = intensity,
                modifier = Modifier
                    .expressiveInset()
                    .padding(top = SettingsSpace.extraSmall4, bottom = SettingsSpace.small1),
            )

            ExpressiveGroup(title = stringResource(R.string.blur_intensity_title)) {
                item {
                    BlurIntensityControlCard(
                        intensity = intensity,
                        onIntensityChange = ::updateIntensity,
                        onReset = {
                            if (intensity != DEFAULT_INTENSITY) {
                                intensity = DEFAULT_INTENSITY
                                writeBlurIntensity(context, DEFAULT_INTENSITY)
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            }
                        },
                    )
                }
            }

            ExpressiveGroup(title = stringResource(R.string.blur_surfaces_category)) {
                item {
                    ExpressiveSwitchRow(
                        titleText = stringResource(R.string.blur_on_more_surfaces_title),
                        summaryText = stringResource(R.string.blur_on_more_surfaces_summary),
                        isChecked = expandedBlur,
                        onChange = { checked ->
                            expandedBlur = checked
                            writeExpandedBlur(context, checked)
                        },
                    )
                }
            }
        }
    }

    @Composable
    private fun BlurPreviewCard(
        wallpaper: ImageBitmap?,
        intensity: Int,
        modifier: Modifier = Modifier,
    ) {
        val darkTheme = isSystemInDarkTheme()
        val scheme = MaterialTheme.colorScheme
        val effectiveDp = (BASE_BLUR_RADIUS_DP * (intensity / 100f)).roundToInt()
        val previewBlurDp = (BASE_BLUR_RADIUS_DP * (intensity / 100f)).dp
        val previewShape = RoundedCornerShape(24.dp)

        val badgeText = if (intensity == 0) {
            stringResource(R.string.blur_intensity_off)
        } else {
            stringResource(R.string.blur_intensity_value_dp, intensity, effectiveDp)
        }

        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(236.dp)
                .clip(previewShape)
                .border(
                    width = 1.dp,
                    color = scheme.outlineVariant.copy(alpha = 0.6f),
                    shape = previewShape,
                ),
        ) {
            // Background wallpaper layer with real-time blur matching SystemUI's 34dp base radius.
            val blurModifier = if (intensity > 0) {
                Modifier
                    .fillMaxSize()
                    .blur(radius = previewBlurDp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
            } else {
                Modifier.fillMaxSize()
            }

            if (wallpaper != null) {
                Image(
                    bitmap = wallpaper,
                    contentDescription = stringResource(R.string.blur_preview_content_desc),
                    contentScale = ContentScale.Crop,
                    modifier = blurModifier,
                )
            } else {
                FallbackPreviewWallpaper(modifier = blurModifier)
            }

            // Subtle SystemUI shade scrim so foreground cards match the real QS/shade feel.
            val scrimAlpha = if (intensity == 0) 0.14f else if (darkTheme) 0.32f else 0.22f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        (if (darkTheme) Color.Black else scheme.surface).copy(alpha = scrimAlpha)
                    ),
            )

            // Foreground mock Quick Settings & Notification overlay.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.blur_preview_label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (darkTheme) Color.White else scheme.onSurface,
                    )
                    ExpressiveStatusChip(
                        text = badgeText,
                        tone = if (intensity == 0) ExpressiveTone.Neutral else ExpressiveTone.Positive,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Mock QS tiles row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MockQsTile(
                            icon = Icons.Rounded.Wifi,
                            title = stringResource(R.string.blur_preview_tile_wifi),
                            active = true,
                            modifier = Modifier.weight(1f),
                        )
                        MockQsTile(
                            icon = Icons.Rounded.Bluetooth,
                            title = stringResource(R.string.blur_preview_tile_bluetooth),
                            active = false,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Mock brightness bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .clip(CircleShape)
                            .background(scheme.surfaceContainerHigh.copy(alpha = 0.72f)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.68f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(scheme.primary.copy(alpha = 0.88f))
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BrightnessHigh,
                                contentDescription = null,
                                tint = scheme.onPrimary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }

                    // Mock notification card
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(scheme.surfaceContainer.copy(alpha = 0.78f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(scheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Notifications,
                                contentDescription = null,
                                tint = scheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.blur_preview_notif_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(R.string.blur_preview_notif_summary),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun MockQsTile(
        icon: ImageVector,
        title: String,
        active: Boolean,
        modifier: Modifier = Modifier,
    ) {
        val scheme = MaterialTheme.colorScheme
        val container = if (active) {
            scheme.primaryContainer.copy(alpha = 0.88f)
        } else {
            scheme.surfaceContainerHigh.copy(alpha = 0.76f)
        }
        val content = if (active) scheme.onPrimaryContainer else scheme.onSurface
        Row(
            modifier = modifier
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(container)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    @Composable
    private fun FallbackPreviewWallpaper(modifier: Modifier = Modifier) {
        val scheme = MaterialTheme.colorScheme
        Canvas(modifier = modifier) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        scheme.primary,
                        scheme.tertiary,
                        scheme.secondary,
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                )
            )
            drawCircle(
                color = Color(0xFFFFB74D).copy(alpha = 0.85f),
                radius = size.minDimension * 0.42f,
                center = Offset(size.width * 0.22f, size.height * 0.30f),
            )
            drawCircle(
                color = Color(0xFF4DD0E1).copy(alpha = 0.85f),
                radius = size.minDimension * 0.48f,
                center = Offset(size.width * 0.82f, size.height * 0.72f),
            )
            drawCircle(
                color = Color(0xFFF06292).copy(alpha = 0.75f),
                radius = size.minDimension * 0.32f,
                center = Offset(size.width * 0.68f, size.height * 0.20f),
            )
        }
    }

    @Composable
    private fun BlurIntensityControlCard(
        intensity: Int,
        onIntensityChange: (Int) -> Unit,
        onReset: () -> Unit,
    ) {
        val scheme = MaterialTheme.colorScheme
        val effectiveDp = (BASE_BLUR_RADIUS_DP * (intensity / 100f)).roundToInt()
        val valueLabel = if (intensity == 0) {
            stringResource(R.string.blur_intensity_off)
        } else {
            stringResource(R.string.blur_intensity_value_dp, intensity, effectiveDp)
        }

        val presets = listOf(
            0 to stringResource(R.string.blur_intensity_preset_off),
            50 to stringResource(R.string.blur_intensity_preset_light),
            100 to stringResource(R.string.blur_intensity_preset_default),
            150 to stringResource(R.string.blur_intensity_preset_strong),
            200 to stringResource(R.string.blur_intensity_preset_max),
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = ExpressiveCorners.single,
            color = scheme.surfaceBright,
            contentColor = scheme.onSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsSpace.small1, vertical = SettingsSpace.small1),
                verticalArrangement = Arrangement.spacedBy(SettingsSpace.extraSmall4),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.blur_intensity_slider_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = valueLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    ExpressiveTextButton(
                        onClick = onReset,
                        enabled = intensity != DEFAULT_INTENSITY,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.blur_intensity_reset))
                    }
                }

                Slider(
                    value = intensity.toFloat(),
                    onValueChange = { onIntensityChange(it.roundToInt()) },
                    valueRange = MIN_INTENSITY.toFloat()..MAX_INTENSITY.toFloat(),
                    steps = SLIDER_STEPS,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "0%",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                    Text(
                        text = "100%",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                    Text(
                        text = "200%",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val toggleShapes = ToggleButtonDefaults.shapesFor(ButtonDefaults.MinHeight)
                    presets.forEach { (presetValue, presetLabel) ->
                        val selected = intensity == presetValue
                        FilledTonalToggleButton(
                            checked = selected,
                            onCheckedChange = { onIntensityChange(presetValue) },
                            modifier = Modifier.weight(1f),
                            shapes = toggleShapes,
                            colors = ToggleButtonDefaults.filledTonalToggleButtonColors(
                                checkedContainerColor = scheme.primaryContainer,
                                checkedContentColor = scheme.onPrimaryContainer,
                            ),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        ) {
                            Text(
                                text = presetLabel,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun readBlurIntensity(context: Context): Int = runCatching {
        Settings.System.getIntForUser(
            context.contentResolver,
            Settings.System.BLUR_INTENSITY,
            DEFAULT_INTENSITY,
            UserHandle.USER_CURRENT,
        ).coerceIn(MIN_INTENSITY, MAX_INTENSITY)
    }.getOrDefault(DEFAULT_INTENSITY)

    private fun writeBlurIntensity(context: Context, value: Int) {
        runCatching {
            Settings.System.putIntForUser(
                context.contentResolver,
                Settings.System.BLUR_INTENSITY,
                value.coerceIn(MIN_INTENSITY, MAX_INTENSITY),
                UserHandle.USER_CURRENT,
            )
        }
    }

    private fun readExpandedBlur(context: Context): Boolean = runCatching {
        Settings.System.getIntForUser(
            context.contentResolver,
            Settings.System.BLUR_ON_MORE_SURFACES,
            1,
            UserHandle.USER_CURRENT,
        ) != 0
    }.getOrDefault(true)

    private fun writeExpandedBlur(context: Context, enabled: Boolean) {
        runCatching {
            Settings.System.putIntForUser(
                context.contentResolver,
                Settings.System.BLUR_ON_MORE_SURFACES,
                if (enabled) 1 else 0,
                UserHandle.USER_CURRENT,
            )
        }
    }

    private fun loadWallpaperPreview(context: Context): ImageBitmap? = runCatching {
        val wm = WallpaperManager.getInstance(context)
        val drawable = wm.drawable ?: wm.builtInDrawable ?: return null
        val srcW = drawable.intrinsicWidth.takeIf { it > 0 } ?: MAX_PREVIEW_BITMAP_PX
        val srcH = drawable.intrinsicHeight.takeIf { it > 0 } ?: MAX_PREVIEW_BITMAP_PX
        val scale = minOf(1f, MAX_PREVIEW_BITMAP_PX.toFloat() / maxOf(srcW, srcH))
        val targetW = (srcW * scale).roundToInt().coerceAtLeast(1)
        val targetH = (srcH * scale).roundToInt().coerceAtLeast(1)
        drawable.toBitmap(targetW, targetH).asImageBitmap()
    }.getOrNull()
}
