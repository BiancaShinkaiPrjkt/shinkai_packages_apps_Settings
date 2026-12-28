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

package com.android.settings.deviceinfo.aboutphone;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemProperties;
import android.text.TextUtils;
import android.util.Log;

import androidx.preference.Preference;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;

public class ShinkaiVersionInfoPreferenceController extends BasePreferenceController {

    private static final String TAG = "ShinkaiVersionInfoCtrl";
    private static final String PROP_SHINKAI_VERSION = "shinkai.version";
    private static final String PROP_RO_SHINKAI_VERSION = "ro.shinkai.version";
    private static final Uri SHINKAI_GITHUB_URI =
            Uri.parse("https://www.github.com/shinkaiproject");

    public ShinkaiVersionInfoPreferenceController(Context context, String preferenceKey) {
        super(context, preferenceKey);
    }

    @Override
    public int getAvailabilityStatus() {
        return AVAILABLE;
    }

    @Override
    public CharSequence getSummary() {
        String version = SystemProperties.get(PROP_SHINKAI_VERSION, "");
        if (TextUtils.isEmpty(version)) {
            version = SystemProperties.get(PROP_RO_SHINKAI_VERSION, "");
        }
        return TextUtils.isEmpty(version)
                ? mContext.getString(R.string.unknown)
                : version;
    }

    @Override
    public boolean handlePreferenceTreeClick(Preference preference) {
        if (!TextUtils.equals(preference.getKey(), getPreferenceKey())) {
            return false;
        }
        final Intent intent = new Intent(Intent.ACTION_VIEW, SHINKAI_GITHUB_URI);
        try {
            mContext.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Log.w(TAG, "Unable to open Shinkai project URL", e);
        }
        return true;
    }
}
