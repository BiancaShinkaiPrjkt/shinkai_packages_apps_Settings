/*
 * Copyright (C) 2026 VoltageOS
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

package com.android.settings.fuelgauge.batteryusage;

import static com.google.common.truth.Truth.assertThat;

import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.os.Looper;
import android.util.TypedValue;
import android.widget.TextView;

import com.android.settings.R;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

/** Checks that the Battery monitor header shows the whole battery level. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class BatteryMonitorHeaderTest {

    private TextView mState;
    private TextView mLevel;

    @Test
    public void level_defaultFontSize_isNotClipped() {
        showHeader();

        assertLevelIsFullyVisible();
    }

    @Test
    public void level_largestFontSize_isNotClipped() {
        RuntimeEnvironment.setFontScale(2f);
        showHeader();

        assertLevelIsFullyVisible();
    }

    @Test
    public void header_rightToLeft_allTextStartsOnTheRight() {
        RuntimeEnvironment.setQualifiers("+ar-ldrtl");
        showHeader();

        assertLevelIsFullyVisible();
        assertThat(mState.getLayout().getLineRight(0)).isEqualTo((float) mState.getWidth());
        assertThat(mLevel.getLayout().getLineRight(0)).isEqualTo((float) mLevel.getWidth());
    }

    /** Lays the header out empty, then fills it in, as DetailedBatteryStats does. */
    private void showHeader() {
        final Activity activity = Robolectric.setupActivity(Activity.class);
        activity.setContentView(R.layout.battery_monitor_header);
        shadowOf(Looper.getMainLooper()).idle();

        mState = activity.findViewById(R.id.monitor_state);
        mLevel = activity.findViewById(R.id.monitor_level);
        mState.setText(R.string.monitor_discharging);
        mLevel.setText("100%");
        shadowOf(Looper.getMainLooper()).idle();
    }

    private void assertLevelIsFullyVisible() {
        assertThat(mLevel.getHeight()).isAtLeast(mLevel.getLayout().getHeight());
        assertThat(mLevel.getTextSize()).isWithin(1f).of(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, 56, mLevel.getResources().getDisplayMetrics()));
        assertThat(mLevel.getLineCount()).isEqualTo(1);
    }
}
