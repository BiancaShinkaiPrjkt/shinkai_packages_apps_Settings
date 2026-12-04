package com.google.android.settings.update

import android.os.Build
import android.os.SystemProperties

object SoftwareUpdateUtils {
    fun canShowSoftwareUpdateUi(): Boolean =
        SystemProperties.getBoolean("software_update_preference_visibility", true)

    fun getDeviceDisplayName(): String =
        SystemProperties.get("ro.product.marketname").ifBlank {
            SystemProperties.get("ro.product.odm.marketname").ifBlank {
                Build.MODEL
            }
        }
}
