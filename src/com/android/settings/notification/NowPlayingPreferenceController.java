/*
 * Copyright (C) 2026 The Android Open Source Project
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

package com.android.settings.notification;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

import androidx.annotation.NonNull;
import androidx.preference.Preference;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;

/**
 * Opens the Pixel Now Playing app when the Now Playing entry in Sound & vibration is tapped.
 */
public class NowPlayingPreferenceController extends BasePreferenceController {

    private static final String PIXEL_NOW_PLAYING_PACKAGE =
            "com.google.android.apps.pixel.nowplaying";

    public NowPlayingPreferenceController(@NonNull Context context, @NonNull String key) {
        super(context, key);
    }

    @Override
    public int getAvailabilityStatus() {
        return AVAILABLE;
    }

    @Override
    public boolean handlePreferenceTreeClick(Preference preference) {
        if (preference == null || !getPreferenceKey().equals(preference.getKey())) {
            return super.handlePreferenceTreeClick(preference);
        }
        final Intent launchIntent =
                mContext.getPackageManager()
                        .getLaunchIntentForPackage(PIXEL_NOW_PLAYING_PACKAGE);
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                mContext.startActivity(launchIntent);
                return true;
            } catch (ActivityNotFoundException ignored) {
                // Fall through to the app details screen below.
            }
        }
        // App is not installed (or has no launcher): show its app info page instead.
        final Intent details = new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.fromParts("package", PIXEL_NOW_PLAYING_PACKAGE, null));
        details.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            mContext.startActivity(details);
        } catch (ActivityNotFoundException ignored) {
            return false;
        }
        return true;
    }

    @Override
    @NonNull
    public CharSequence getSummary() {
        final boolean enabled = Settings.Secure.getInt(
                mContext.getContentResolver(),
                Settings.Secure.NOW_PLAYING_ENABLED,
                1) == 1;
        return mContext.getText(enabled ? R.string.switch_on_text : R.string.switch_off_text);
    }
}
