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

public class ShinkaiDevicePreferenceController extends BasePreferenceController {

    private static final String TAG = "ShinkaiDeviceCtrl";
    private static final String[] MAINTAINER_PROPS = {
            "prop.shinkai.maintainer",
            "ro.shinkai.maintainer",
            "shinkai.maintainer"
    };
    private static final String[] MAINTAINER_URL_PROPS = {
            "ro.shinkai.maintainer.url",
            "ro.shinkai.maintainer_url",
            "shinkai.maintainer.url"
    };

    public ShinkaiDevicePreferenceController(Context context, String preferenceKey) {
        super(context, preferenceKey);
    }

    @Override
    public int getAvailabilityStatus() {
        return AVAILABLE;
    }

    @Override
    public CharSequence getSummary() {
        for (String prop : MAINTAINER_PROPS) {
            final String maintainer = SystemProperties.get(prop, "").replace('_', ' ').trim();
            if (!TextUtils.isEmpty(maintainer)) {
                return maintainer;
            }
        }
        return mContext.getString(R.string.device_info_default);
    }

    @Override
    public boolean handlePreferenceTreeClick(Preference preference) {
        if (!TextUtils.equals(preference.getKey(), getPreferenceKey())) {
            return false;
        }
        final String url = resolveMaintainerUrl();
        if (TextUtils.isEmpty(url)) {
            return true;
        }
        final String normalizedUrl = (url.startsWith("http://") || url.startsWith("https://"))
                ? url
                : "https://" + url;
        final Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(normalizedUrl));
        try {
            mContext.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Log.w(TAG, "Unable to open maintainer URL: " + normalizedUrl, e);
        }
        return true;
    }

    private String resolveMaintainerUrl() {
        for (String prop : MAINTAINER_URL_PROPS) {
            final String value = SystemProperties.get(prop, "").trim();
            if (!TextUtils.isEmpty(value)) {
                return value;
            }
        }
        return mContext.getString(R.string.config_shinkai_maintainer_url).trim();
    }
}
