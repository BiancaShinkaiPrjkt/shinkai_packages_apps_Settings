/*
 * SPDX-FileCopyrightText: 2026 Bianca Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.system.spoofing

import android.app.ActivityManager
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.UserHandle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.android.internal.logging.nano.MetricsProto.MetricsEvent
import com.android.settings.R
import com.android.settings.SettingsPreferenceFragment
import com.android.settings.security.applock.AppPickerSearchField
import com.android.settings.security.applock.ExpressiveGroup
import com.android.settings.security.applock.ExpressiveRow
import com.android.settings.security.applock.ExpressiveScreen
import com.android.settings.security.applock.ExpressiveSwitchRow
import com.android.settings.security.applock.ExpressiveTheme
import com.android.settings.security.applock.expressiveInset
import com.android.settingslib.spa.framework.theme.SettingsSpace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class IsolationPolicySettings : SettingsPreferenceFragment() {

    private data class AppItem(
        val packageName: String,
        val label: String,
        val icon: Drawable?,
        val isSystem: Boolean,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var enabled by mutableStateOf(false)
    private var isolatedPackages by mutableStateOf<Set<String>>(emptySet())
    private var installedApps by mutableStateOf<List<AppItem>>(emptyList())
    private var loading by mutableStateOf(true)
    private var searchQuery by mutableStateOf("")
    private var showSystemApps by mutableStateOf(false)

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requireActivity().title = getString(R.string.isolation_policy_title)
        loadConfig()
        loadInstalledApps()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun getMetricsCategory(): Int = MetricsEvent.VIEW_UNKNOWN

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = ComposeView(requireContext()).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            ExpressiveTheme {
                IsolationScreenContent()
            }
        }
    }

    private fun loadConfig() {
        val cr = requireContext().contentResolver
        enabled = Settings.Secure.getIntForUser(
            cr,
            Settings.Secure.SPOOF_ISOLATION_POLICY_ENABLED,
            0,
            UserHandle.USER_SYSTEM,
        ) != 0
        val raw = Settings.Secure.getStringForUser(
            cr,
            Settings.Secure.SPOOF_ISOLATION_POLICY_PACKAGES,
            UserHandle.USER_SYSTEM,
        ).orEmpty()
        isolatedPackages = raw.split(",", "\n", "\r")
            .map { it.trim() }
            .filter { it.isNotEmpty() && !EXCLUDED_PACKAGES.contains(it) }
            .toSet()
    }

    private fun setEnabledState(next: Boolean) {
        enabled = next
        Settings.Secure.putIntForUser(
            requireContext().contentResolver,
            Settings.Secure.SPOOF_ISOLATION_POLICY_ENABLED,
            if (next) 1 else 0,
            UserHandle.USER_SYSTEM,
        )
    }

    private fun togglePackage(app: AppItem) {
        val packageName = app.packageName
        val next = if (isolatedPackages.contains(packageName)) {
            isolatedPackages - packageName
        } else {
            isolatedPackages + packageName
        }
        isolatedPackages = next
        Settings.Secure.putStringForUser(
            requireContext().contentResolver,
            Settings.Secure.SPOOF_ISOLATION_POLICY_PACKAGES,
            next.sorted().joinToString(","),
            UserHandle.USER_SYSTEM,
        )
        runCatching {
            requireContext().getSystemService(ActivityManager::class.java)
                ?.forceStopPackage(packageName)
            Toast.makeText(
                requireContext(),
                getString(R.string.isolation_policy_applied, app.label),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    private fun loadInstalledApps() {
        val ctx = context ?: return
        scope.launch {
            val apps = withContext(Dispatchers.IO) {
                val pm = ctx.packageManager
                pm.getInstalledApplications(PackageManager.GET_META_DATA)
                    .filter { !EXCLUDED_PACKAGES.contains(it.packageName) }
                    .map { info ->
                        val isSys = (info.flags and
                            (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
                        val label = runCatching { pm.getApplicationLabel(info).toString() }
                            .getOrDefault(info.packageName)
                        val icon = runCatching { info.loadIcon(pm) }.getOrNull()
                        AppItem(info.packageName, label, icon, isSys)
                    }
                    .sortedWith(compareBy({ it.isSystem }, { it.label.lowercase() }))
            }
            installedApps = apps
            loading = false
        }
    }

    @Composable
    private fun IsolationScreenContent() {
        val query = searchQuery.trim().lowercase()
        val filtered = installedApps
            .filter { showSystemApps || !it.isSystem || isolatedPackages.contains(it.packageName) }
            .filter {
                query.isEmpty() ||
                    it.label.lowercase().contains(query) ||
                    it.packageName.lowercase().contains(query)
            }
            .sortedWith(
                compareByDescending<AppItem> { isolatedPackages.contains(it.packageName) }
                    .thenBy { it.label.lowercase() },
            )

        ExpressiveScreen {
            ExpressiveGroup(title = "") {
                item {
                    ExpressiveSwitchRow(
                        titleText = stringResource(R.string.isolation_policy_enable_title),
                        summaryText = stringResource(R.string.isolation_policy_enable_summary),
                        isChecked = enabled,
                        onChange = ::setEnabledState,
                    )
                }
                item {
                    ExpressiveSwitchRow(
                        titleText = stringResource(R.string.isolation_policy_show_system),
                        summaryText = stringResource(
                            R.string.isolation_policy_count_summary,
                            isolatedPackages.size,
                        ),
                        isChecked = showSystemApps,
                        onChange = { showSystemApps = it },
                    )
                }
            }

            Spacer(Modifier.height(SettingsSpace.extraSmall4))
            Box(modifier = Modifier.fillMaxWidth().expressiveInset()) {
                AppPickerSearchField(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = stringResource(R.string.isolation_policy_search_hint),
                )
            }
            Spacer(Modifier.height(SettingsSpace.small1))

            if (loading) {
                ExpressiveGroup(title = "") {
                    item {
                        ExpressiveRow(title = stringResource(R.string.isolation_policy_loading))
                    }
                }
            } else if (filtered.isEmpty()) {
                ExpressiveGroup(title = "") {
                    item {
                        ExpressiveRow(title = stringResource(R.string.isolation_policy_empty))
                    }
                }
            } else {
                ExpressiveGroup(title = "") {
                    filtered.forEach { app ->
                        item {
                            val checked = isolatedPackages.contains(app.packageName)
                            ExpressiveRow(
                                title = app.label,
                                summary = app.packageName,
                                onClick = { togglePackage(app) },
                                leading = {
                                    val bmp = app.icon?.let { d ->
                                        runCatching { d.toBitmap(72, 72).asImageBitmap() }.getOrNull()
                                    }
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp,
                                            contentDescription = null,
                                            modifier = Modifier.size(36.dp),
                                        )
                                    }
                                },
                                trailing = {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { togglePackage(app) },
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        private val EXCLUDED_PACKAGES = setOf(
            "android",
            "com.android.systemui",
        )
    }
}
