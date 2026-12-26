/*
 * Copyright (C) 2026 Bianca Project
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

package com.android.settings.fuelgauge;

import android.content.Context;
import android.os.BatteryStats;
import android.os.RemoteException;
import android.os.ServiceManager;
import android.text.TextUtils;
import android.util.Log;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.Preference;

import com.android.internal.app.IBatteryStats;
import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;
import com.android.settings.fuelgauge.batteryusage.BatteryDiffEntry;
import com.android.settings.fuelgauge.batteryusage.BatteryEntry;
import com.android.settings.fuelgauge.batteryusage.DatabaseUtils;
import com.android.settingslib.utils.ThreadUtils;

public class ResetBatteryStatsPreferenceController extends BasePreferenceController {

    private static final String TAG = "ResetBatteryStatsCtrl";

    public ResetBatteryStatsPreferenceController(Context context, String preferenceKey) {
        super(context, preferenceKey);
    }

    @Override
    public int getAvailabilityStatus() {
        return AVAILABLE;
    }

    @Override
    public boolean handlePreferenceTreeClick(Preference preference) {
        if (!TextUtils.equals(preference.getKey(), getPreferenceKey())) {
            return false;
        }
        new AlertDialog.Builder(mContext)
                .setTitle(R.string.reset_battery_stats_dialog_title)
                .setMessage(R.string.reset_battery_stats_dialog_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.reset_battery_stats_dialog_confirm,
                        (dialog, which) -> resetStats())
                .show();
        return true;
    }

    private void resetStats() {
        final Context appContext = mContext.getApplicationContext();
        ThreadUtils.postOnBackgroundThread(() -> {
            try {
                final IBatteryStats batteryStats = IBatteryStats.Stub.asInterface(
                        ServiceManager.getService(BatteryStats.SERVICE_NAME));
                if (batteryStats != null) {
                    batteryStats.resetAllStats();
                }
            } catch (RemoteException | SecurityException e) {
                Log.e(TAG, "Failed to reset IBatteryStats", e);
            }
            DatabaseUtils.clearAll(appContext);
            DatabaseUtils.getSharedPreferences(appContext).edit().clear().apply();
            BatteryDiffEntry.clearCache();
            BatteryEntry.clearUidCache();
            ThreadUtils.postOnMainThread(() -> Toast.makeText(
                    appContext, R.string.reset_battery_stats_done, Toast.LENGTH_SHORT).show());
        });
    }
}
