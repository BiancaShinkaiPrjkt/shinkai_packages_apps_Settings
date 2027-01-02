/*
 * Copyright (C) 2018 The Android Open Source Project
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

package com.android.settings.deviceinfo.aboutphone;

import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.app.settings.SettingsEnums;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.RenderEffect;
import androidx.core.graphics.ColorUtils;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemProperties;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Log;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.android.settings.R;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settings.deviceinfo.BuildNumberPreferenceController;
import com.android.settings.search.BaseSearchIndexProvider;
import com.android.settingslib.search.SearchIndexable;
import com.android.settingslib.widget.LayoutPreference;

// LINT.IfChange
@SearchIndexable
public class MyDeviceInfoFragment extends DashboardFragment {

    private static final String LOG_TAG = "MyDeviceInfoFragment";
    private static final String KEY_SHINKAI_HEADER = "shinkai_firmware_header";
    private static final String PROP_PRODUCT_MARKETNAME = "ro.product.marketname";
    private static final String PROP_MARKETNAME = "ro.marketname";
    private static final String OTA_PACKAGE = "net.pixelos.ota";
    private static final String OTA_ACTIVITY = "net.pixelos.ota.UpdatesActivity";
    private static final String ACTION_SYSTEM_UPDATE = "android.settings.SYSTEM_UPDATE_SETTINGS";

    private static final String PREFS_NAME = "shinkai_firmware_header_prefs";
    private static final String PREF_KEY_HEADER_DEVICE_NAME = "header_device_name";
    private static final String PREF_KEY_HEADER_BLUR = "header_blur";
    private static final float HEADER_BLUR_RADIUS = 28f;

    private BuildNumberPreferenceController mBuildNumberPreferenceController;

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.DEVICEINFO;
    }

    @Override
    public int getHelpResource() {
        return R.string.help_uri_about;
    }

    @Override
    public void onAttach(Context context) {
        super.onAttach(context);
        mBuildNumberPreferenceController = use(BuildNumberPreferenceController.class);
        mBuildNumberPreferenceController.setHost(this /* parent */);
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (mBuildNumberPreferenceController.onActivityResult(requestCode, resultCode, data)) {
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public void onStart() {
        super.onStart();
        initFirmwareHeader();
    }

    @Override
    protected String getLogTag() {
        return LOG_TAG;
    }

    @Override
    protected int getPreferenceScreenResId() {
        return R.xml.my_device_info;
    }

    @Override
    public @Nullable String getPreferenceScreenBindingKey(@NonNull Context context) {
        return null;
    }

    private void initFirmwareHeader() {
        final Context context = getContext();
        if (context == null || getPreferenceScreen() == null) {
            return;
        }
        final LayoutPreference headerPreference =
                getPreferenceScreen().findPreference(KEY_SHINKAI_HEADER);
        if (headerPreference == null) {
            return;
        }

        final View headerCard = headerPreference.findViewById(R.id.firmware_header_card);
        final ImageView wallpaperView = headerPreference.findViewById(
                R.id.firmware_header_wallpaper);
        final ImageView mascotView = headerPreference.findViewById(
                R.id.bianca_header_mascot);
        final View scrimView = headerPreference.findViewById(R.id.firmware_header_scrim);
        final TextView brandPrimaryView = headerPreference.findViewById(
                R.id.bianca_header_brand_primary);
        final TextView brandSecondaryView = headerPreference.findViewById(
                R.id.bianca_header_brand_secondary);
        final TextView katakanaView = headerPreference.findViewById(
                R.id.bianca_header_katakana);
        final View latestVersionButton = headerPreference.findViewById(
                R.id.firmware_header_latest_btn);

        applyHeaderTextContrast(context, isHomeWallpaperLight(context), scrimView,
                brandPrimaryView, brandSecondaryView, katakanaView);

        if (mascotView != null) {
            final Bitmap tintedMascot = buildTintedMascotBitmap(context);
            if (tintedMascot != null) {
                mascotView.setImageBitmap(tintedMascot);
            }
        }

        if (wallpaperView != null) {
            final Drawable wallpaperDrawable = loadDeviceWallpaper(context);
            if (wallpaperDrawable != null) {
                wallpaperView.setImageDrawable(wallpaperDrawable);
            }
            applyWallpaperBlur(wallpaperView, isHeaderBlurEnabled(context));
        }

        if (headerCard != null && wallpaperView != null) {
            headerCard.setOnLongClickListener(v -> {
                final boolean newBlurState = !isHeaderBlurEnabled(context);
                setHeaderBlurEnabled(context, newBlurState);
                applyWallpaperBlur(wallpaperView, newBlurState);
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                return true;
            });
        }

        if (latestVersionButton != null) {
            latestVersionButton.setOnClickListener(v -> openUpdater(context));
        }
    }

    private void openUpdater(@NonNull Context context) {
        final PackageManager pm = context.getPackageManager();
        Intent intent = pm.getLaunchIntentForPackage(OTA_PACKAGE);
        if (intent == null) {
            final Intent actionIntent = new Intent(ACTION_SYSTEM_UPDATE)
                    .setPackage(OTA_PACKAGE);
            if (!pm.queryIntentActivities(actionIntent, 0).isEmpty()) {
                intent = actionIntent;
            } else {
                intent = new Intent().setComponent(new ComponentName(OTA_PACKAGE, OTA_ACTIVITY));
            }
        }
        try {
            context.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Log.w(LOG_TAG, "Unable to open updater package " + OTA_PACKAGE, e);
            try {
                context.startActivity(new Intent(ACTION_SYSTEM_UPDATE));
            } catch (ActivityNotFoundException ignored) {
                Log.w(LOG_TAG, "No system update activity found");
            }
        }
    }

        @Nullable
    private Bitmap buildTintedMascotBitmap(@NonNull Context context) {
        try {
            final BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inScaled = false;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            final Bitmap base = BitmapFactory.decodeResource(
                    context.getResources(), R.drawable.bianca_mascot, opts);
            final Bitmap mask = BitmapFactory.decodeResource(
                    context.getResources(), R.drawable.bianca_hair_mask, opts);
            if (base == null || mask == null
                    || base.getWidth() != mask.getWidth()
                    || base.getHeight() != mask.getHeight()) {
                return base;
            }
            final int width = base.getWidth();
            final int height = base.getHeight();
            final int[] basePixels = new int[width * height];
            final int[] maskPixels = new int[width * height];
            base.getPixels(basePixels, 0, width, 0, 0, width, height);
            mask.getPixels(maskPixels, 0, width, 0, 0, width, height);

            final int accentColor = context.getColor(android.R.color.system_accent1_300);
            final float[] accentHsl = new float[3];
            ColorUtils.colorToHSL(accentColor, accentHsl);
            final float[] pixelHsl = new float[3];

            for (int i = 0; i < basePixels.length; i++) {
                final int maskAlpha = Color.alpha(maskPixels[i]);
                if (maskAlpha == 0) {
                    continue;
                }
                final int src = basePixels[i];
                final int srcA = Color.alpha(src);
                if (srcA == 0) {
                    continue;
                }
                final int srcR = Color.red(src);
                final int srcG = Color.green(src);
                final int srcB = Color.blue(src);
                // Luminosity-preserving HSL tint using Material You accent hue & saturation
                final float lum = (0.299f * srcR + 0.587f * srcG + 0.114f * srcB) / 255f;
                pixelHsl[0] = accentHsl[0];
                pixelHsl[1] = accentHsl[1];
                pixelHsl[2] = Math.max(0f, Math.min(1f, lum * 0.88f + accentHsl[2] * 0.12f));
                final int tinted = ColorUtils.HSLToColor(pixelHsl);
                final float w = maskAlpha / 255f;
                final int outR = Math.round(srcR * (1f - w) + Color.red(tinted) * w);
                final int outG = Math.round(srcG * (1f - w) + Color.green(tinted) * w);
                final int outB = Math.round(srcB * (1f - w) + Color.blue(tinted) * w);
                basePixels[i] = Color.argb(srcA, outR, outG, outB);
            }
            final Bitmap out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            out.setPixels(basePixels, 0, width, 0, 0, width, height);
            mask.recycle();
            base.recycle();
            return out;
        } catch (Exception e) {
            Log.w(LOG_TAG, "Failed to tint Bianca mascot bitmap", e);
            return null;
        }
    }

    @Nullable
    private Drawable loadDeviceWallpaper(@NonNull Context context) {
        try {
            final WallpaperManager wallpaperManager = WallpaperManager.getInstance(context);
            Drawable drawable = wallpaperManager.getDrawable();
            if (drawable == null) {
                drawable = wallpaperManager.getBuiltInDrawable();
            }
            return drawable;
        } catch (Exception e) {
            Log.w(LOG_TAG, "Failed to load device wallpaper", e);
            return null;
        }
    }

    private boolean isHomeWallpaperLight(@NonNull Context context) {
        try {
            final WallpaperColors colors = WallpaperManager.getInstance(context)
                    .getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
            return colors != null
                    && (colors.getColorHints() & WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0;
        } catch (Exception e) {
            Log.w(LOG_TAG, "Failed to inspect home wallpaper colors", e);
            return false;
        }
    }

    private void applyHeaderTextContrast(@NonNull Context context, boolean lightWallpaper,
            @Nullable View scrimView, @Nullable TextView brandPrimaryView,
            @Nullable TextView brandSecondaryView, @Nullable TextView katakanaView) {
        final int titleColor = lightWallpaper ? 0xE6111318 : Color.WHITE;
        final int subtitleColor = lightWallpaper ? 0xCC111318 : Color.WHITE;
        final int shadowColor = lightWallpaper ? Color.TRANSPARENT : 0x66000000;

        if (brandPrimaryView != null) {
            brandPrimaryView.setTextColor(titleColor);
            brandPrimaryView.setShadowLayer(
                    lightWallpaper ? 0f : 4f, 0f, lightWallpaper ? 0f : 2f, shadowColor);
            if (brandPrimaryView.getBackground() != null) {
                final Drawable bg = brandPrimaryView.getBackground().mutate();
                bg.setTint(context.getColor(lightWallpaper
                        ? android.R.color.system_accent1_200
                        : android.R.color.system_accent1_400));
                bg.setAlpha(lightWallpaper ? 210 : 192);
            }
        }
        if (brandSecondaryView != null) {
            brandSecondaryView.setTextColor(titleColor);
            brandSecondaryView.setShadowLayer(
                    lightWallpaper ? 0f : 4f, 0f, lightWallpaper ? 0f : 2f, shadowColor);
        }
        if (katakanaView != null) {
            katakanaView.setTextColor(subtitleColor);
            katakanaView.setShadowLayer(
                    lightWallpaper ? 0f : 3f, 0f, lightWallpaper ? 0f : 1f, shadowColor);
        }
        if (scrimView != null) {
            scrimView.setAlpha(lightWallpaper ? 0.15f : 1f);
        }
    }

    private void applyWallpaperBlur(@NonNull ImageView wallpaperView, boolean blur) {
        if (blur) {
            wallpaperView.setRenderEffect(RenderEffect.createBlurEffect(
                    HEADER_BLUR_RADIUS, HEADER_BLUR_RADIUS, Shader.TileMode.CLAMP));
        } else {
            wallpaperView.setRenderEffect(null);
        }
    }

    private SharedPreferences getHeaderPrefs(@NonNull Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private boolean isHeaderBlurEnabled(@NonNull Context context) {
        return getHeaderPrefs(context).getBoolean(PREF_KEY_HEADER_BLUR, true);
    }

    private void setHeaderBlurEnabled(@NonNull Context context, boolean enabled) {
        getHeaderPrefs(context).edit().putBoolean(PREF_KEY_HEADER_BLUR, enabled).apply();
    }

    @NonNull
    private String getDefaultMarketName() {
        String marketName = SystemProperties.get(PROP_PRODUCT_MARKETNAME, "");
        if (TextUtils.isEmpty(marketName)) {
            marketName = SystemProperties.get(PROP_MARKETNAME, "");
        }
        return TextUtils.isEmpty(marketName) ? Build.MODEL : marketName;
    }

    @NonNull
    private String getHeaderDeviceName(@NonNull Context context) {
        final String customName = getHeaderPrefs(context).getString(
                PREF_KEY_HEADER_DEVICE_NAME, null);
        return TextUtils.isEmpty(customName) ? getDefaultMarketName() : customName;
    }

    private void showEditDeviceNameDialog(@NonNull Context context,
            @NonNull TextView deviceNameView) {
        final EditText input = new EditText(context);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setHint(R.string.firmware_header_edit_hint);
        final String currentName = getHeaderDeviceName(context);
        input.setText(currentName);
        input.setSelection(currentName.length());

        final int horizontalPadding = Math.round(
                24f * context.getResources().getDisplayMetrics().density);
        final int topPadding = Math.round(
                8f * context.getResources().getDisplayMetrics().density);
        final FrameLayout container = new FrameLayout(context);
        final FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.leftMargin = horizontalPadding;
        params.rightMargin = horizontalPadding;
        params.topMargin = topPadding;
        input.setLayoutParams(params);
        container.addView(input);

        new AlertDialog.Builder(context)
                .setTitle(R.string.firmware_header_edit_dialog_title)
                .setView(container)
                .setPositiveButton(R.string.firmware_header_save, (dialog, which) -> {
                    final String entered = input.getText() != null
                            ? input.getText().toString().trim()
                            : "";
                    final SharedPreferences.Editor editor = getHeaderPrefs(context).edit();
                    if (TextUtils.isEmpty(entered)) {
                        editor.remove(PREF_KEY_HEADER_DEVICE_NAME);
                    } else {
                        editor.putString(PREF_KEY_HEADER_DEVICE_NAME, entered);
                    }
                    editor.apply();
                    deviceNameView.setText(getHeaderDeviceName(context));
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /**
     * For Search.
     */
    public static final BaseSearchIndexProvider SEARCH_INDEX_DATA_PROVIDER =
            new BaseSearchIndexProvider(R.xml.my_device_info);
}
// LINT.ThenChange(MyDeviceInfoScreen.kt, MyDeviceInfoApiFirstScreen.kt)
