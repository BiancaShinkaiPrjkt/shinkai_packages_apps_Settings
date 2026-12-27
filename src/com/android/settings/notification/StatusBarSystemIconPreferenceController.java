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

import android.content.Context;
import android.provider.Settings;

import com.android.settings.core.TogglePreferenceController;

/**
 * Shows or hides status bar icons that are backed by a {@link Settings.System} key instead of the
 * SystemUI icon blacklist. The preference key is {@code status_bar_icon_<setting>}; the setting
 * name is the part after the prefix and the value is stored as an integer 0/1.
 */
public class StatusBarSystemIconPreferenceController extends TogglePreferenceController {

    private static final String KEY_PREFIX = "status_bar_icon_";

    private final String mSetting;

    public StatusBarSystemIconPreferenceController(Context context, String preferenceKey) {
        super(context, preferenceKey);
        mSetting = preferenceKey.substring(KEY_PREFIX.length());
    }

    @Override
    public int getAvailabilityStatus() {
        return AVAILABLE;
    }

    @Override
    public boolean isChecked() {
        return Settings.System.getInt(
                mContext.getContentResolver(), mSetting, 1) != 0;
    }

    @Override
    public boolean setChecked(boolean isChecked) {
        return Settings.System.putInt(
                mContext.getContentResolver(), mSetting, isChecked ? 1 : 0);
    }

    @Override
    public int getSliceHighlightMenuRes() {
        return 0;
    }
}
