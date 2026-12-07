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
import android.security.hideapplist.PlayStoreDetachPolicy
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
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
import com.android.settingslib.spa.framework.theme.SettingsSpace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PlayStoreDetachSettings : SettingsPreferenceFragment() {

    private data class DetachAppItem(
        val packageName: String,
        val label: String,
        val icon: Drawable?,
        val isSystem: Boolean,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var enabled by mutableStateOf(false)
    private var detachedPackages by mutableStateOf<Set<String>>(emptySet())
    private var installedApps by mutableStateOf<List<DetachAppItem>>(emptyList())
    private var loading by mutableStateOf(true)
    private var searchQuery by mutableStateOf("")
    private var showSystemApps by mutableStateOf(false)

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requireActivity().title = getString(R.string.playstore_detach_title)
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
                DetachScreenContent()
            }
        }
    }

    private fun loadConfig() {
        val cr = requireContext().contentResolver
        enabled = Settings.Secure.getIntForUser(
            cr,
            Settings.Secure.SPOOF_PLAYSTORE_DETACH_ENABLED,
            0,
            UserHandle.USER_SYSTEM,
        ) != 0
        val raw = Settings.Secure.getStringForUser(
            cr,
            Settings.Secure.SPOOF_PLAYSTORE_DETACH_PACKAGES,
            UserHandle.USER_SYSTEM,
        ).orEmpty()
        detachedPackages = raw.split(",", "\n", "\r")
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != PlayStoreDetachPolicy.PLAY_STORE_PACKAGE }
            .toSet()
    }

    private fun setEnabledState(next: Boolean) {
        enabled = next
        Settings.Secure.putIntForUser(
            requireContext().contentResolver,
            Settings.Secure.SPOOF_PLAYSTORE_DETACH_ENABLED,
            if (next) 1 else 0,
            UserHandle.USER_SYSTEM,
        )
    }

    private fun togglePackage(packageName: String) {
        val next = if (detachedPackages.contains(packageName)) {
            detachedPackages - packageName
        } else {
            detachedPackages + packageName
        }
        detachedPackages = next
        Settings.Secure.putStringForUser(
            requireContext().contentResolver,
            Settings.Secure.SPOOF_PLAYSTORE_DETACH_PACKAGES,
            next.sorted().joinToString(","),
            UserHandle.USER_SYSTEM,
        )
    }

    private fun restartPlayStore() {
        runCatching {
            requireContext().getSystemService(ActivityManager::class.java)
                ?.forceStopPackage(PlayStoreDetachPolicy.PLAY_STORE_PACKAGE)
            Toast.makeText(
                requireContext(),
                R.string.playstore_detach_restarted,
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
                    .filter { it.packageName != PlayStoreDetachPolicy.PLAY_STORE_PACKAGE }
                    .map { info ->
                        val isSys = (info.flags and
                            (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
                        val label = runCatching { pm.getApplicationLabel(info).toString() }
                            .getOrDefault(info.packageName)
                        val icon = runCatching { info.loadIcon(pm) }.getOrNull()
                        DetachAppItem(info.packageName, label, icon, isSys)
                    }
                    .sortedWith(compareBy({ it.isSystem }, { it.label.lowercase() }))
            }
            installedApps = apps
            loading = false
        }
    }

    @Composable
    private fun DetachScreenContent() {
        val query = searchQuery.trim().lowercase()
        val filtered = installedApps
            .filter { showSystemApps || !it.isSystem || detachedPackages.contains(it.packageName) }
            .filter {
                query.isEmpty() ||
                    it.label.lowercase().contains(query) ||
                    it.packageName.lowercase().contains(query)
            }
            .sortedWith(
                compareByDescending<DetachAppItem> { detachedPackages.contains(it.packageName) }
                    .thenBy { it.label.lowercase() },
            )

        ExpressiveScreen {
            ExpressiveGroup {
                item {
                    ExpressiveSwitchRow(
                        titleText = stringResource(R.string.playstore_detach_enable_title),
                        summaryText = stringResource(R.string.playstore_detach_enable_summary),
                        isChecked = enabled,
                        onChange = ::setEnabledState,
                    )
                }
                item {
                    ExpressiveSwitchRow(
                        titleText = stringResource(R.string.playstore_detach_show_system),
                        summaryText = stringResource(
                            R.string.playstore_detach_count_summary,
                            detachedPackages.size,
                        ),
                        isChecked = showSystemApps,
                        onChange = { showSystemApps = it },
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsSpace.small1),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    AppPickerSearchField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = stringResource(R.string.playstore_detach_search_hint),
                    )
                }
                FilledTonalButton(onClick = ::restartPlayStore) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.playstore_detach_restart_vending))
                }
            }

            Spacer(Modifier.height(SettingsSpace.small1))

            if (loading) {
                ExpressiveGroup {
                    item {
                        ExpressiveRow(title = stringResource(R.string.playstore_detach_loading))
                    }
                }
            } else if (filtered.isEmpty()) {
                ExpressiveGroup {
                    item {
                        ExpressiveRow(title = stringResource(R.string.playstore_detach_empty))
                    }
                }
            } else {
                ExpressiveGroup {
                    filtered.forEach { app ->
                        item(key = app.packageName) {
                            val checked = detachedPackages.contains(app.packageName)
                            ExpressiveRow(
                                title = app.label,
                                summary = app.packageName,
                                onClick = { togglePackage(app.packageName) },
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
                                        onCheckedChange = { togglePackage(app.packageName) },
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
