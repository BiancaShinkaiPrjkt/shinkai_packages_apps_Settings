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
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.os.UserHandle;

import androidx.preference.Preference;

import com.android.settings.R;
import com.android.settings.bluetooth.Utils;
import com.android.settings.dashboard.DashboardFragment;
import com.android.settingslib.bluetooth.DualAudioSharing;
import com.android.settingslib.bluetooth.DualAudioState;

/** Controls Bluetooth receiver sharing and Bluetooth-plus-wired audio output. */
public class AudioSharingSettings extends DashboardFragment {
    private static final String TAG = "AudioSharingSettings";

    private AlertDialog mPicker;
    private Preference mReceivers;
    private Preference mQuickSettings;
    private BluetoothAdapter mAdapter;
    private DualAudioState mState;
    private boolean mListening;

    private final BroadcastReceiver mReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (!mListening) return;
            if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(intent.getAction())) {
                querySession();
            } else if (DualAudioSharing.STATE.equals(intent.getAction()) && mAdapter.isEnabled()) {
                String payload = intent.getStringExtra("state");
                if (payload == null) return;
                DualAudioState next = DualAudioState.parse(payload);
                if (next != null) updateSession(next);
            }
        }
    };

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
        mReceivers = findPreference("audio_sharing_dual_a2dp");
        mQuickSettings = findPreference("qs_dual_audio_sharing");
        BluetoothManager manager = requireContext().getSystemService(BluetoothManager.class);
        mAdapter = manager == null ? null : manager.getAdapter();
        mReceivers.setVisible(mAdapter != null);
        mQuickSettings.setVisible(mAdapter != null);
        mReceivers.setEnabled(false);
        mQuickSettings.setEnabled(false);
        mReceivers.setOnPreferenceClickListener(preference -> {
            if (mState != null && !mState.getTransferring()
                    && (mPicker == null || !mPicker.isShowing())) {
                mPicker = new AlertDialog.Builder(requireContext()).create();
                DualAudioSharing.show(mPicker, Utils.getLocalBtManager(requireContext()),
                        mState.getDevices(), mState.getCanStop());
            }
            return true;
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        if (mAdapter == null) return;
        IntentFilter filter = new IntentFilter(DualAudioSharing.STATE);
        filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        requireContext().registerReceiver(mReceiver, filter,
                android.Manifest.permission.BLUETOOTH_PRIVILEGED, null, Context.RECEIVER_EXPORTED);
        mListening = true;
        querySession();
    }

    private void querySession() {
        updateSession(null);
        if (mAdapter.isEnabled() && DualAudioSharing.isAllowed(requireContext(), UserHandle.myUserId())) {
            requireContext().sendBroadcastAsUser(
                    new Intent(DualAudioSharing.QUERY).setPackage("com.android.bluetooth"),
                    UserHandle.SYSTEM, android.Manifest.permission.BLUETOOTH_PRIVILEGED);
        }
    }
    private void updateSession(DualAudioState state) {
        if (mPicker != null && (state == null || mState == null
                || state.getCanStop() != mState.getCanStop()
                || !state.getDevices().equals(mState.getDevices()))) {
            mPicker.dismiss();
            mPicker = null;
        }
        mState = state;
        boolean supported = state != null
                && DualAudioSharing.isAllowed(requireContext(), UserHandle.myUserId());
        mReceivers.setEnabled(supported && !state.getTransferring());
        mQuickSettings.setEnabled(supported);
        if (!supported) {
            mReceivers.setSummary(mAdapter.isEnabled() ? R.string.audio_sharing_unavailable
                    : R.string.audio_sharing_enable_bluetooth);
        } else if (state.getConnecting() || state.getTransferring()) {
            mReceivers.setSummary(R.string.audio_sharing_switching);
        } else if (state.getFailed()) {
            mReceivers.setSummary(R.string.audio_sharing_failed);
        } else if (state.getWaiting()) {
            mReceivers.setSummary(R.string.audio_sharing_waiting);
        } else if (state.getSharing()) {
            mReceivers.setSummary(state.getCodec() == null
                    ? getString(R.string.audio_sharing_active)
                    : getString(R.string.audio_sharing_active_codec, state.getCodec()));
        } else {
            mReceivers.setSummary(R.string.audio_output_dual_a2dp_summary);
        }
    }

    @Override
    public void onStop() {
        if (mListening) {
            mListening = false;
            requireContext().unregisterReceiver(mReceiver);
        }
        mState = null;
        if (mPicker != null) {
            mPicker.dismiss();
            mPicker = null;
        }
        super.onStop();
    }
}
