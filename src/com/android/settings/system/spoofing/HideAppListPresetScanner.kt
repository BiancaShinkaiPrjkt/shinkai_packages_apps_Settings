/*
 * SPDX-FileCopyrightText: 2026 Bianca Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.system.spoofing

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.security.hideapplist.HideAppListPolicy
import java.util.Locale

/**
 * Dynamic APK/package preset scanner aligned with frknkrc44/HMA-OSS heuristics.
 */
object HideAppListPresetScanner {
    private val ROOT_REGEX = Regex("(?i).*(magisk|kernelsu|ksunext|sukisu|apatch|supersu|superuser).*")
    private val DETECTOR_REGEX = Regex("(?i).*(keyattestation|nativetest|nativecheck|detector|momocheck|ruru|luna\\.safe|applistdetector).*")
    private val SUS_REGEX = Regex("(?i).*(lsposed|edxposed|xposed|riru|zygisk|shamiko|trickystore|hidemyapplist).*")
    private val ROM_PREFIXES = listOf("org.lineageos.", "org.evolution.", "org.crdroid.", "org.lunaris.", "io.chaldeaprjkt.")

    fun scanInstalledPresets(
        context: Context,
        apps: List<HmaAppItem>,
        ignoredPackages: Set<String>,
    ): Map<String, Set<String>> {
        val pm = context.packageManager
        val pkgSet = apps.map { it.packageName }.toSet()

        val a11yServicePackages = runCatching {
            val intent = Intent("android.accessibilityservice.AccessibilityService")
            pm.queryIntentServices(intent, PackageManager.MATCH_ALL)
                .mapNotNull { it.serviceInfo?.packageName }
                .toSet()
        }.getOrDefault(emptySet())

        val result = linkedMapOf<String, MutableSet<String>>(
            HideAppListPolicy.PRESET_ID_ROOT to linkedSetOf(),
            HideAppListPolicy.PRESET_ID_XPOSED to linkedSetOf(),
            HideAppListPolicy.PRESET_ID_DETECTORS to linkedSetOf(),
            HideAppListPolicy.PRESET_ID_SHIZUKU to linkedSetOf(),
            HideAppListPolicy.PRESET_ID_SUSPICIOUS to linkedSetOf(),
            HideAppListPolicy.PRESET_ID_CUSTOM_ROM to linkedSetOf(),
            HideAppListPolicy.PRESET_ID_ACCESSIBILITY to linkedSetOf(),
        )

        // Seed from HideAppListPolicy built-in static lists for installed apps
        result.forEach { (presetId, bucket) ->
            HideAppListPolicy.getPresetPackages(presetId)
                .filter { it in pkgSet && it !in ignoredPackages }
                .forEach { bucket.add(it) }
        }

        // Dynamic APK inspection (HMA-OSS style)
        for (app in apps) {
            val pkg = app.packageName
            if (pkg in ignoredPackages) continue

            val info = runCatching {
                pm.getApplicationInfo(pkg, PackageManager.GET_META_DATA)
            }.getOrNull()

            if (info?.metaData?.containsKey("xposedmodule") == true) {
                result[HideAppListPolicy.PRESET_ID_XPOSED]?.add(pkg)
            }
            if (!app.isSystem && pkg in a11yServicePackages) {
                result[HideAppListPolicy.PRESET_ID_ACCESSIBILITY]?.add(pkg)
            }
            if (!app.isSystem && ROOT_REGEX.matches(pkg)) {
                result[HideAppListPolicy.PRESET_ID_ROOT]?.add(pkg)
            }
            if (!app.isSystem && DETECTOR_REGEX.matches(pkg)) {
                result[HideAppListPolicy.PRESET_ID_DETECTORS]?.add(pkg)
            }
            if (!app.isSystem && SUS_REGEX.matches(pkg)) {
                result[HideAppListPolicy.PRESET_ID_SUSPICIOUS]?.add(pkg)
            }
            val lower = pkg.lowercase(Locale.ROOT)
            if (ROM_PREFIXES.any { lower.startsWith(it) }) {
                result[HideAppListPolicy.PRESET_ID_CUSTOM_ROM]?.add(pkg)
            }
        }

        return result.mapValues { it.value.toSet() }
    }
}
