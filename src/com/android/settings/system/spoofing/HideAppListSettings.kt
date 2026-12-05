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
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class HmaTab {
    OVERVIEW,
    APPS,
    TEMPLATES,
    PRESETS,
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
    var appDataIsoProp by mutableStateOf(true)
    var voldIsoProp by mutableStateOf(false)
    var fuseEnabled by mutableStateOf(false)

    var forceMountData by mutableStateOf(true)
    var disableActivityLaunchProtection by mutableStateOf(false)
    var altAppDataIsolation by mutableStateOf(false)
    var altVoldAppDataIsolation by mutableStateOf(false)
    var skipSystemAppDataIsolation by mutableStateOf(true)
    var defaultConfig by mutableStateOf<AppRule?>(null)

    var templates by mutableStateOf<Map<String, Template>>(emptyMap())
    var rules by mutableStateOf<Map<String, AppRule>>(emptyMap())
    var installedApps by mutableStateOf<List<HmaAppItem>>(emptyList())
    var loading by mutableStateOf(true)
    var searchQuery by mutableStateOf("")
    var showConfiguredOnly by mutableStateOf(false)
    var showSystemApps by mutableStateOf(false)
    var editingApp by mutableStateOf<HmaAppItem?>(null)
    var editingTemplateName by mutableStateOf<String?>(null)
    var showCreateTemplate by mutableStateOf(false)
    var showDefaultConfigDialog by mutableStateOf(false)
    var showMeowPresetConfirm by mutableStateOf(false)
    var showResetConfirm by mutableStateOf(false)
}

/**
 * Native Hide Applist (HMA-OSS v95) settings fragment hosting the 4-tab
 * Material 3 Expressive Compose UI.
 */
class HideAppListSettings : SettingsPreferenceFragment() {

    private val ui = HmaUiState()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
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
                    toast(getString(R.string.hide_applist_imported))
                }.onFailure {
                    toast(getString(R.string.hide_applist_import_failed))
                }
            }
        }
    }

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                runCatching {
                    val json = HideAppListPolicy.toJson(currentSnapshot())
                    requireContext().contentResolver.openOutputStream(uri)?.use {
                        it.write(json.toByteArray(StandardCharsets.UTF_8))
                    }
                    toast(getString(R.string.hide_applist_exported))
                }.onFailure {
                    toast(getString(R.string.hide_applist_export_failed))
                }
            }
        }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requireActivity().title = getString(R.string.hide_applist_title)
        loadFromSettings()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = ComposeView(requireContext()).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            ExpressiveTheme {
                HideAppListContent(
                    ui = ui,
                    onSelectTab = { ui.selectedTab = it },
                    onToggleMaster = ::setMasterEnabled,
                    onToggleGlobal = ::setGlobalToggle,
                    onSaveDefaultConfig = ::saveDefaultConfig,
                    onApplyMeowPreset = ::applyMeowPreset,
                    onApplyPreset = ::applyPresetTemplate,
                    onSaveTemplate = ::saveTemplate,
                    onDeleteTemplate = ::deleteTemplate,
                    onToggleAppQuick = ::toggleAppQuick,
                    onSaveAppRule = ::saveAppRule,
                    onDeleteAppRule = ::deleteAppRule,
                    onForceStopApp = ::forceStopPackage,
                    onImport = ::launchImport,
                    onExport = ::launchExport,
                    onResetAll = ::resetAll,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshRuntimeStatus()
        loadInstalledApps()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    private fun refreshRuntimeStatus() {
        val resolver = requireContext().contentResolver
        ui.appDataIsoProp = SystemProperties.getBoolean("persist.zygote.app_data_isolation", true)
        ui.voldIsoProp = SystemProperties.getBoolean(
            "persist.sys.vold_app_data_isolation_enabled", false
        )
        ui.fuseEnabled = SystemProperties.getBoolean("persist.sys.fuse", false)
        ui.blockedCount = Settings.Secure.getLongForUser(
            resolver, Settings.Secure.SPOOF_HIDE_APPLIST_BLOCKED_COUNT, 0L, UserHandle.USER_SYSTEM
        )
    }

    private fun loadFromSettings() {
        val resolver = requireContext().contentResolver
        val enabled = Settings.Secure.getIntForUser(
            resolver, Settings.Secure.SPOOF_HIDE_APPLIST_ENABLED, 0, UserHandle.USER_SYSTEM
        ) != 0
        val raw = Settings.Secure.getStringForUser(
            resolver, Settings.Secure.SPOOF_HIDE_APPLIST_CONFIG, UserHandle.USER_SYSTEM
        )
        applySnapshotToUi(HideAppListPolicy.parse(enabled, raw))
        refreshRuntimeStatus()
    }

    private fun applySnapshotToUi(snap: Snapshot) {
        ui.enabled = snap.enabled
        ui.forceMountData = snap.forceMountData
        ui.disableActivityLaunchProtection = snap.disableActivityLaunchProtection
        ui.altAppDataIsolation = snap.altAppDataIsolation
        ui.altVoldAppDataIsolation = snap.altVoldAppDataIsolation
        ui.skipSystemAppDataIsolation = snap.skipSystemAppDataIsolation
        ui.defaultConfig = snap.defaultConfig
        ui.templates = snap.templates
        ui.rules = snap.apps
    }

    private fun currentSnapshot(): Snapshot = Snapshot(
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
    )

    private fun loadInstalledApps() {
        val pm = requireContext().packageManager
        val selfPkg = requireContext().packageName
        scope.launch {
            ui.loading = true
            val list = withContext(Dispatchers.IO) {
                pm.getInstalledApplications(PackageManager.MATCH_ALL)
                    .asSequence()
                    .filter { it.packageName != "android" && it.packageName != selfPkg }
                    .map { info ->
                        HmaAppItem(
                            packageName = info.packageName,
                            label = info.loadLabel(pm).toString(),
                            icon = runCatching { info.loadIcon(pm) }.getOrNull(),
                            isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                        )
                    }
                    .sortedWith(compareBy<HmaAppItem> { it.label.lowercase() }.thenBy { it.packageName })
                    .toList()
            }
            ui.installedApps = list
            ui.loading = false
        }
    }

    private fun setMasterEnabled(enabled: Boolean) {
        ui.enabled = enabled
        Settings.Secure.putIntForUser(
            requireContext().contentResolver,
            Settings.Secure.SPOOF_HIDE_APPLIST_ENABLED,
            if (enabled) 1 else 0,
            UserHandle.USER_SYSTEM,
        )
    }

    private fun setGlobalToggle(toggle: HmaGlobalToggle, value: Boolean) {
        when (toggle) {
            HmaGlobalToggle.FORCE_MOUNT_DATA -> ui.forceMountData = value
            HmaGlobalToggle.DISABLE_LAUNCH_PROTECTION -> ui.disableActivityLaunchProtection = value
            HmaGlobalToggle.PROPLESS_APP_DATA_ISOLATION -> ui.altAppDataIsolation = value
            HmaGlobalToggle.PROPLESS_VOLD_ISOLATION -> ui.altVoldAppDataIsolation = value
            HmaGlobalToggle.SKIP_SYSTEM_VOLD_ISOLATION -> ui.skipSystemAppDataIsolation = value
        }
        persistConfig()
    }

    private fun saveDefaultConfig(rule: AppRule?) {
        ui.defaultConfig = rule?.let { HideAppListPolicy.resolveRule(it, ui.templates) }
        persistConfig()
    }

    private fun applyMeowPreset() {
        val installedSet = ui.installedApps.map { it.packageName }.toSet()
        val preset = HideAppListPolicy.createMeowV10Preset(true, installedSet)
        val merged = Snapshot(
            true,
            HideAppListPolicy.SCHEMA_VERSION,
            ui.forceMountData,
            ui.disableActivityLaunchProtection,
            ui.altAppDataIsolation,
            ui.altVoldAppDataIsolation,
            ui.skipSystemAppDataIsolation,
            preset.defaultConfig,
            preset.templates,
            preset.apps,
        )
        applySnapshotToUi(merged)
        setMasterEnabled(true)
        persistConfig()
        toast(getString(R.string.hide_applist_meow_applied, merged.apps.size))
    }

    private fun persistConfig() {
        val json = HideAppListPolicy.toJson(currentSnapshot())
        Settings.Secure.putStringForUser(
            requireContext().contentResolver,
            Settings.Secure.SPOOF_HIDE_APPLIST_CONFIG,
            json,
            UserHandle.USER_SYSTEM,
        )
    }

    private fun applyPresetTemplate(name: String, presetPackages: Set<String>) {
        val installedSet = ui.installedApps.map { it.packageName }.toSet()
        val matched = presetPackages.intersect(installedSet).ifEmpty { presetPackages }
        val updated = ui.templates.toMutableMap()
        updated[name] = Template(name, false, matched)
        ui.templates = updated
        persistConfig()
        toast(getString(R.string.hide_applist_preset_saved, name, matched.size))
    }

    private fun saveTemplate(oldName: String?, name: String, whitelist: Boolean, apps: Set<String>) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val updatedTemplates = ui.templates.toMutableMap()
        if (oldName != null && oldName != trimmed) {
            updatedTemplates.remove(oldName)
        }
        updatedTemplates[trimmed] = Template(trimmed, whitelist, apps)
        ui.templates = updatedTemplates

        if (oldName != null && oldName != trimmed) {
            val updatedRules = ui.rules.toMutableMap()
            updatedRules.forEach { (pkg, rule) ->
                if (rule.templates.contains(oldName)) {
                    val newTpls = rule.templates.toMutableSet().apply {
                        remove(oldName)
                        add(trimmed)
                    }
                    updatedRules[pkg] = HideAppListPolicy.resolveRule(
                        AppRule(
                            rule.enabled, rule.whitelist, rule.excludeSystemApps,
                            rule.enforceDataIsolation, rule.excludeVoldIsolation,
                            rule.invertActivityLaunchProtection, rule.hideInstallationSource,
                            rule.hideSystemInstallationSource, rule.excludeTargetInstallationSource,
                            rule.hideDevSettings, rule.hideAccessibility, rule.hideIme,
                            newTpls, rule.applyPresets, rule.extraApps,
                            rule.extraOppositeApps, emptySet(),
                        ),
                        updatedTemplates,
                    )
                }
            }
            ui.rules = updatedRules
        }
        persistConfig()
    }

    private fun deleteTemplate(name: String) {
        val updatedTemplates = ui.templates.toMutableMap().apply { remove(name) }
        val updatedRules = ui.rules.toMutableMap()
        updatedRules.forEach { (pkg, rule) ->
            if (rule.templates.contains(name)) {
                val newTpls = rule.templates.toMutableSet().apply { remove(name) }
                updatedRules[pkg] = HideAppListPolicy.resolveRule(
                    AppRule(
                        rule.enabled, rule.whitelist, rule.excludeSystemApps,
                        rule.enforceDataIsolation, rule.excludeVoldIsolation,
                        rule.invertActivityLaunchProtection, rule.hideInstallationSource,
                        rule.hideSystemInstallationSource, rule.excludeTargetInstallationSource,
                        rule.hideDevSettings, rule.hideAccessibility, rule.hideIme,
                        newTpls, rule.applyPresets, rule.extraApps,
                        rule.extraOppositeApps, emptySet(),
                    ),
                    updatedTemplates,
                )
            }
        }
        ui.templates = updatedTemplates
        ui.rules = updatedRules
        persistConfig()
    }

    private fun toggleAppQuick(app: HmaAppItem, enable: Boolean) {
        val existing = ui.rules[app.packageName]
        val nextRule = if (existing != null) {
            existing.withEnabled(enable)
        } else if (enable) {
            val base = ui.defaultConfig
            if (base != null) {
                base.withEnabled(true)
            } else {
                val defaultTpl = ui.templates.entries
                    .firstOrNull { !it.value.whitelist }?.key
                    ?.let { setOf(it) } ?: emptySet()
                HideAppListPolicy.resolveRule(
                    AppRule(
                        true, false, true, false, false, false,
                        true, true, false, true, true, true,
                        defaultTpl,
                        setOf(
                            HideAppListPolicy.PRESET_ID_ROOT,
                            HideAppListPolicy.PRESET_ID_XPOSED,
                            HideAppListPolicy.PRESET_ID_DETECTORS,
                        ),
                        emptySet(), emptySet(), emptySet(),
                    ),
                    ui.templates,
                )
            }
        } else {
            return
        }
        saveAppRule(app.packageName, nextRule)
    }

    private fun saveAppRule(packageName: String, rule: AppRule) {
        val updated = ui.rules.toMutableMap()
        updated[packageName] = HideAppListPolicy.resolveRule(rule, ui.templates)
        ui.rules = updated
        persistConfig()
    }

    private fun deleteAppRule(packageName: String) {
        val updated = ui.rules.toMutableMap().apply { remove(packageName) }
        ui.rules = updated
        persistConfig()
    }

    private fun forceStopPackage(packageName: String) {
        runCatching {
            requireContext().getSystemService(ActivityManager::class.java)
                ?.forceStopPackage(packageName)
            toast(getString(R.string.hide_applist_app_stopped, packageName))
        }
    }

    private fun resetAll() {
        ui.templates = emptyMap()
        ui.rules = emptyMap()
        ui.defaultConfig = null
        ui.forceMountData = true
        ui.disableActivityLaunchProtection = false
        ui.altAppDataIsolation = false
        ui.altVoldAppDataIsolation = false
        ui.skipSystemAppDataIsolation = true
        ui.blockedCount = 0L
        Settings.Secure.putLongForUser(
            requireContext().contentResolver,
            Settings.Secure.SPOOF_HIDE_APPLIST_BLOCKED_COUNT,
            0L,
            UserHandle.USER_SYSTEM,
        )
        HideAppListPolicy.setBlockedCount(0L)
        setMasterEnabled(false)
        persistConfig()
        toast(getString(R.string.hide_applist_reset_done))
    }

    private fun launchImport() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "*/*"))
        }
        importLauncher.launch(intent)
    }

    private fun launchExport() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "hide_my_applist_v95_config.json")
        }
        exportLauncher.launch(intent)
    }

    private fun toast(msg: String) {
        val ctx: Context = context ?: return
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    }

    override fun getMetricsCategory(): Int = MetricsProto.MetricsEvent.VIEW_UNKNOWN
}
