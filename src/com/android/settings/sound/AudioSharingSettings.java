/*
 * Copyright (C) 2026 The Android Open Source Project
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * http://www.apache.org/licenses/LICENSE-2.0
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.settings.sound;

import android.app.AlertDialog;
import android.app.settings.SettingsEnums;
import android.os.Bundle;

import androidx.preference.Preference;

import com.android.settings.R;
import com.android.settings.bluetooth.Utils;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settingslib.bluetooth.DualAudioSharing;

import java.util.Collections;

/** Controls Bluetooth receiver sharing and Bluetooth-plus-wired audio output. */
public class AudioSharingSettings extends DashboardFragment {
    private static final String TAG = "AudioSharingSettings";

    private AlertDialog mPicker;

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.SOUND;
    }

    @Override
    protected String getLogTag() {
        return TAG;
    }

    @Override
    protected int getPreferenceScreenResId() {
        return R.xml.audio_sharing_settings;
    }

    @Override
    public void onCreatePreferences(Bundle state, String rootKey) {
        super.onCreatePreferences(state, rootKey);
        Preference picker = findPreference("audio_sharing_dual_a2dp");
        picker.setOnPreferenceClickListener(preference -> {
            if (mPicker == null || !mPicker.isShowing()) {
                mPicker = new AlertDialog.Builder(requireContext()).create();
                DualAudioSharing.show(mPicker, Utils.getLocalBtManager(requireContext()),
                        Collections.emptyList(), true /* canStop */);
            }
            return true;
        });
    }

    @Override
    public void onStop() {
        if (mPicker != null) {
            mPicker.dismiss();
            mPicker = null;
        }
        super.onStop();
    }
}
