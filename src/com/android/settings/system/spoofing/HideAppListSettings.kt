/*
 * SPDX-FileCopyrightText: 2026 Bianca Project
 * SPDX-License-Identifier: Apache-2.0
 */
@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.android.settings.system.spoofing

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.SystemProperties
import android.os.UserHandle
import android.provider.Settings
import android.security.hideapplist.HideAppListPolicy
import android.security.hideapplist.HideAppListPolicy.AppRule
import android.security.hideapplist.HideAppListPolicy.SettingOverride
import android.security.hideapplist.HideAppListPolicy.Snapshot
import android.security.hideapplist.HideAppListPolicy.Template
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.android.internal.logging.nano.MetricsProto
import com.android.settings.R
import com.android.settings.SettingsPreferenceFragment
import com.android.settings.security.applock.ExpressiveTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.nio.charset.StandardCharsets

enum class HmaTab {
    OVERVIEW,
    APPS,
    TEMPLATES,
    PRESETS,
    STATS,
}

enum class HmaGlobalToggle {
    FORCE_MOUNT_DATA,
    DISABLE_LAUNCH_PROTECTION,
    PROPLESS_APP_DATA_ISOLATION,
    PROPLESS_VOLD_ISOLATION,
    SKIP_SYSTEM_VOLD_ISOLATION,
}

data class HmaAppItem(
    val packageName: String,
    val label: String,
    val icon: Drawable?,
    val isSystem: Boolean,
)

class HmaUiState {
    var selectedTab by mutableStateOf(HmaTab.OVERVIEW)
    var enabled by mutableStateOf(false)
    var blockedCount by mutableStateOf(0L)
    var filterStats by mutableStateOf<Map<String, Long>>(emptyMap())
    var appDataIsoProp by mutableStateOf(true)
    var voldIsoProp by mutableStateOf(false)
    var fuseEnabled by mutableStateOf(false)

    var forceMountData by mutableStateOf(true)
    var disableActivityLaunchProtection by mutableStateOf(false)
    var altAppDataIsolation by mutableStateOf(false)
    var altVoldAppDataIsolation by mutableStateOf(false)
    var skipSystemAppDataIsolation by mutableStateOf(true)
    var defaultConfig by mutableStateOf<AppRule?>(null)

    var ignoredPackagesForPresets by mutableStateOf<Set<String>>(emptySet())
    var templates by mutableStateOf<Map<String, Template>>(emptyMap())
    var settingsTemplates by mutableStateOf<Map<String, List<SettingOverride>>>(emptyMap())
    var rules by mutableStateOf<Map<String, AppRule>>(emptyMap())
    var presetPackages by mutableStateOf<Map<String, Set<String>>>(emptyMap())
    var installedApps by mutableStateOf<List<HmaAppItem>>(emptyList())
    var loading by mutableStateOf(true)
    var rescanningPresets by mutableStateOf(false)
    var searchQuery by mutableStateOf("")
    var showConfiguredOnly by mutableStateOf(false)
    var showSystemApps by mutableStateOf(false)

    // Full-screen editor targets (either editing an app OR editing defaultConfig)
    var editingApp by mutableStateOf<HmaAppItem?>(null)
    var editingDefaultConfig by mutableStateOf(false)

    // Dialog states
    var editingTemplateName by mutableStateOf<String?>(null)
    var showCreateTemplate by mutableStateOf(false)
    var editingSettingsTemplateName by mutableStateOf<String?>(null)
    var showCreateSettingsTemplate by mutableStateOf(false)
    var showIgnoredPresetsPicker by mutableStateOf(false)
    var showMeowPresetConfirm by mutableStateOf(false)
    var showResetConfirm by mutableStateOf(false)
}

/**
 * Native Hide Applist (HMA-OSS v95) settings fragment hosting the 5-tab
 * Lunaris-parity Material 3 Expressive Compose UI backed by GitHub HMA-OSS features.
 */
class HideAppListSettings : SettingsPreferenceFragment() {

    private val ui = HmaUiState()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                runCatching {
                    val raw = requireContext().contentResolver.openInputStream(uri)?.use {
                        it.bufferedReader(StandardCharsets.UTF_8).readText()
                    } ?: ""
                    val parsed = HideAppListPolicy.parse(ui.enabled, raw)
                    applySnapshotToUi(parsed)
                    persistConfig()
                }.onSuccess {
                    Toast.makeText(
                        requireContext(),
                        R.string.hide_applist_import_success,
                        Toast.LENGTH_SHORT,
                    ).show()
                }.onFailure {
                    Toast.makeText(
                        requireContext(),
                        R.string.hide_applist_import_failed,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                runCatching {
                    val json = HideAppListPolicy.toJson(buildSnapshot())
                    requireContext().contentResolver.openOutputStream(uri)?.use {
                        it.write(json.toByteArray(StandardCharsets.UTF_8))
                    }
                }.onSuccess {
                    Toast.makeText(
                        requireContext(),
                        R.string.hide_applist_export_success,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    override fun getMetricsCategory(): Int = MetricsProto.MetricsEvent.VIEW_UNKNOWN

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        loadFromSettings()
        loadInstalledApps()

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                ExpressiveTheme {
                    HideAppListContent(
                        ui = ui,
                        onSelectTab = { ui.selectedTab = it },
                        onToggleMaster = { enabled ->
                            ui.enabled = enabled
                            Settings.Secure.putIntForUser(
                                requireContext().contentResolver,
                                Settings.Secure.SPOOF_HIDE_APPLIST_ENABLED,
                                if (enabled) 1 else 0,
                                UserHandle.USER_SYSTEM,
                            )
                        },
                        onToggleGlobal = { toggle, value ->
                            when (toggle) {
                                HmaGlobalToggle.FORCE_MOUNT_DATA -> ui.forceMountData = value
                                HmaGlobalToggle.DISABLE_LAUNCH_PROTECTION ->
                                    ui.disableActivityLaunchProtection = value
                                HmaGlobalToggle.PROPLESS_APP_DATA_ISOLATION ->
                                    ui.altAppDataIsolation = value
                                HmaGlobalToggle.PROPLESS_VOLD_ISOLATION ->
                                    ui.altVoldAppDataIsolation = value
                                HmaGlobalToggle.SKIP_SYSTEM_VOLD_ISOLATION ->
                                    ui.skipSystemAppDataIsolation = value
                            }
                            persistConfig()
                        },
                        onSaveDefaultConfig = { rule ->
                            ui.defaultConfig = rule?.let {
                                HideAppListPolicy.resolveRule(
                                    it,
                                    ui.templates,
                                    ui.ignoredPackagesForPresets,
                                )
                            }
                            persistConfig()
                        },
                        onApplyMeowPreset = {
                            val installedSet = ui.installedApps.map { it.packageName }.toSet()
                            val meow = HideAppListPolicy.createMeowV10Preset(ui.enabled, installedSet)
                            applySnapshotToUi(meow)
                            persistConfig()
                            Toast.makeText(
                                requireContext(),
                                getString(R.string.hide_applist_meow_applied, ui.rules.size),
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        onRescanPresets = { rescanPresets() },
                        onUpdateIgnoredPresets = { pkgs ->
                            ui.ignoredPackagesForPresets = pkgs
                            persistConfig()
                            rescanPresets()
                        },
                        onApplyPreset = { presetId, apps ->
                            val tplName = "Preset: $presetId"
                            val updatedTpls = ui.templates.toMutableMap()
                            updatedTpls[tplName] = Template(tplName, false, apps)
                            ui.templates = updatedTpls
                            persistConfig()
                            Toast.makeText(
                                requireContext(),
                                getString(R.string.hide_applist_preset_saved_tpl, tplName),
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        onSaveTemplate = { oldName, name, whitelist, apps ->
                            val next = ui.templates.toMutableMap()
                            if (oldName != null && oldName != name) {
                                next.remove(oldName)
                            }
                            next[name] = Template(name, whitelist, apps)
                            ui.templates = next
                            persistConfig()
                        },
                        onDeleteTemplate = { name ->
                            val next = ui.templates.toMutableMap()
                            next.remove(name)
                            ui.templates = next
                            persistConfig()
                        },
                        onSaveSettingsTemplate = { oldName, name, items ->
                            val next = ui.settingsTemplates.toMutableMap()
                            if (oldName != null && oldName != name) {
                                next.remove(oldName)
                            }
                            next[name] = items
                            ui.settingsTemplates = next
                            persistConfig()
                        },
                        onDeleteSettingsTemplate = { name ->
                            val next = ui.settingsTemplates.toMutableMap()
                            next.remove(name)
                            ui.settingsTemplates = next
                            persistConfig()
                        },
                        onToggleAppQuick = { app, enable ->
                            val next = ui.rules.toMutableMap()
                            val existing = next[app.packageName]
                            val base = existing ?: ui.defaultConfig ?: AppRule(
                                enabled = enable,
                                whitelist = false,
                                excludeSystemApps = true,
                                enforceDataIsolation = false,
                                hideDevSettings = false,
                                hideAccessibility = false,
                                hideIme = false,
                                templates = emptySet(),
                                extraApps = emptySet(),
                                resolvedApps = emptySet(),
                            )
                            next[app.packageName] = HideAppListPolicy.resolveRule(
                                base.withEnabled(enable),
                                ui.templates,
                                ui.ignoredPackagesForPresets,
                            )
                            ui.rules = next
                            persistConfig()
                        },
                        onSaveAppRule = { pkg, rule ->
                            val next = ui.rules.toMutableMap()
                            next[pkg] = HideAppListPolicy.resolveRule(
                                rule,
                                ui.templates,
                                ui.ignoredPackagesForPresets,
                            )
                            ui.rules = next
                            persistConfig()
                        },
                        onDeleteAppRule = { pkg ->
                            val next = ui.rules.toMutableMap()
                            next.remove(pkg)
                            ui.rules = next
                            persistConfig()
                        },
                        onForceStopApp = { pkg ->
                            runCatching {
                                val am = requireContext().getSystemService(Context.ACTIVITY_SERVICE)
                                    as ActivityManager
                                am.forceStopPackage(pkg)
                            }
                            Toast.makeText(
                                requireContext(),
                                getString(R.string.hide_applist_force_stopped, pkg),
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        onClearStats = {
                            ui.blockedCount = 0L
                            ui.filterStats = emptyMap()
                            Settings.Secure.putLongForUser(
                                requireContext().contentResolver,
                                "hide_applist_stats_reset",
                                System.currentTimeMillis(),
                                UserHandle.USER_SYSTEM,
                            )
                            Toast.makeText(
                                requireContext(),
                                R.string.app_hide_stats_cleared,
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        onImport = {
                            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "*/*"
                            }
                            importLauncher.launch(intent)
                        },
                        onExport = {
                            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "application/json"
                                putExtra(Intent.EXTRA_TITLE, "hma-oss-config.json")
                            }
                            exportLauncher.launch(intent)
                        },
                        onResetAll = {
                            applySnapshotToUi(Snapshot.EMPTY)
                            persistConfig()
                        },
                    )
                }
            }
        }
    }

    override fun onDestroyView() {
        scope.cancel()
        super.onDestroyView()
    }

    private fun loadFromSettings() {
        val cr = requireContext().contentResolver
        ui.enabled = Settings.Secure.getIntForUser(
            cr, Settings.Secure.SPOOF_HIDE_APPLIST_ENABLED, 0, UserHandle.USER_SYSTEM,
        ) != 0
        ui.blockedCount = Settings.Secure.getLongForUser(
            cr, Settings.Secure.SPOOF_HIDE_APPLIST_BLOCKED_COUNT, 0L, UserHandle.USER_SYSTEM,
        )
        ui.filterStats = parseFilterStats(
            Settings.Secure.getStringForUser(cr, "hide_applist_filter_stats", UserHandle.USER_SYSTEM),
        )
        ui.appDataIsoProp = SystemProperties.getBoolean("persist.zygote.app_data_isolation", true)
        ui.voldIsoProp = SystemProperties.getBoolean("persist.sys.vold_app_data_isolation_enabled", false)
        ui.fuseEnabled = SystemProperties.getBoolean("persist.sys.fuse", false)
        val raw = Settings.Secure.getStringForUser(
            cr, Settings.Secure.SPOOF_HIDE_APPLIST_CONFIG, UserHandle.USER_SYSTEM,
        )
        applySnapshotToUi(HideAppListPolicy.parse(ui.enabled, raw))
    }

    private fun parseFilterStats(raw: String?): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optLong(k, 0L)
                    if (v > 0L) put(k, v)
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun applySnapshotToUi(snap: Snapshot) {
        ui.forceMountData = snap.forceMountData
        ui.disableActivityLaunchProtection = snap.disableActivityLaunchProtection
        ui.altAppDataIsolation = snap.altAppDataIsolation
        ui.altVoldAppDataIsolation = snap.altVoldAppDataIsolation
        ui.skipSystemAppDataIsolation = snap.skipSystemAppDataIsolation
        ui.defaultConfig = snap.defaultConfig
        ui.ignoredPackagesForPresets = snap.ignoredPackagesForPresets
        ui.templates = snap.templates
        ui.settingsTemplates = snap.settingsTemplates
        ui.rules = snap.apps
    }

    private fun buildSnapshot(): Snapshot = Snapshot(
        ui.enabled,
        HideAppListPolicy.SCHEMA_VERSION,
        ui.forceMountData,
        ui.disableActivityLaunchProtection,
        ui.altAppDataIsolation,
        ui.altVoldAppDataIsolation,
        ui.skipSystemAppDataIsolation,
        ui.defaultConfig,
        ui.templates,
        ui.rules,
        ui.ignoredPackagesForPresets,
        ui.settingsTemplates,
    )

    private fun persistConfig() {
        val snap = buildSnapshot()
        val resolvedRules = snap.apps.mapValues { (_, rule) ->
            HideAppListPolicy.resolveRule(rule, snap.templates, snap.ignoredPackagesForPresets)
        }
        val resolvedSnap = Snapshot(
            snap.enabled,
            snap.configVersion,
            snap.forceMountData,
            snap.disableActivityLaunchProtection,
            snap.altAppDataIsolation,
            snap.altVoldAppDataIsolation,
            snap.skipSystemAppDataIsolation,
            snap.defaultConfig?.let {
                HideAppListPolicy.resolveRule(it, snap.templates, snap.ignoredPackagesForPresets)
            },
            snap.templates,
            resolvedRules,
            snap.ignoredPackagesForPresets,
            snap.settingsTemplates,
        )
        ui.rules = resolvedSnap.apps
        ui.defaultConfig = resolvedSnap.defaultConfig
        Settings.Secure.putStringForUser(
            requireContext().contentResolver,
            Settings.Secure.SPOOF_HIDE_APPLIST_CONFIG,
            HideAppListPolicy.toJson(resolvedSnap),
            UserHandle.USER_SYSTEM,
        )
    }

    private fun rescanPresets() {
        val ctx = context ?: return
        ui.rescanningPresets = true
        scope.launch {
            val scanned = withContext(Dispatchers.IO) {
                HideAppListPresetScanner.scanInstalledPresets(
                    ctx,
                    ui.installedApps,
                    ui.ignoredPackagesForPresets,
                )
            }
            ui.presetPackages = scanned
            ui.rescanningPresets = false
        }
    }

    private fun loadInstalledApps() {
        val ctx = context ?: return
        scope.launch {
            val apps = withContext(Dispatchers.IO) {
                val pm = ctx.packageManager
                pm.getInstalledApplications(PackageManager.GET_META_DATA)
                    .map { info ->
                        val isSys = (info.flags and
                            (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
                        val label = runCatching { pm.getApplicationLabel(info).toString() }
                            .getOrDefault(info.packageName)
                        val icon = runCatching { info.loadIcon(pm) }.getOrNull()
                        HmaAppItem(info.packageName, label, icon, isSys)
                    }
                    .sortedWith(compareBy({ it.isSystem }, { it.label.lowercase() }))
            }
            ui.installedApps = apps
            ui.presetPackages = withContext(Dispatchers.IO) {
                HideAppListPresetScanner.scanInstalledPresets(
                    ctx,
                    apps,
                    ui.ignoredPackagesForPresets,
                )
            }
            ui.loading = false
        }
    }
}
