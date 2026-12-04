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

data class HmaAppItem(
    val packageName: String,
    val label: String,
    val icon: Drawable?,
    val isSystem: Boolean,
)

class HmaUiState {
    var enabled by mutableStateOf(false)
    var templates by mutableStateOf<Map<String, Template>>(emptyMap())
    var rules by mutableStateOf<Map<String, AppRule>>(emptyMap())
    var installedApps by mutableStateOf<List<HmaAppItem>>(emptyList())
    var loading by mutableStateOf(true)
    var searchQuery by mutableStateOf("")
    var showSystemApps by mutableStateOf(false)
    var editingApp by mutableStateOf<HmaAppItem?>(null)
    var editingTemplateName by mutableStateOf<String?>(null)
    var showCreateTemplate by mutableStateOf(false)
    var showResetConfirm by mutableStateOf(false)
}

/**
 * Native Hide My Applist settings fragment hosting the Material 3 Expressive Compose UI.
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
                    ui.templates = parsed.templates
                    ui.rules = parsed.apps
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
                    val json = HideAppListPolicy.toJson(
                        Snapshot(ui.enabled, ui.templates, ui.rules)
                    )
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
                    onToggleMaster = ::setMasterEnabled,
                    onApplyPreset = ::applyPresetTemplate,
                    onSaveTemplate = ::saveTemplate,
                    onDeleteTemplate = ::deleteTemplate,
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
        loadInstalledApps()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    private fun loadFromSettings() {
        val resolver = requireContext().contentResolver
        val enabled = Settings.Secure.getIntForUser(
            resolver, Settings.Secure.SPOOF_HIDE_APPLIST_ENABLED, 0, UserHandle.USER_SYSTEM
        ) != 0
        val raw = Settings.Secure.getStringForUser(
            resolver, Settings.Secure.SPOOF_HIDE_APPLIST_CONFIG, UserHandle.USER_SYSTEM
        )
        val snap = HideAppListPolicy.parse(enabled, raw)
        ui.enabled = snap.enabled
        ui.templates = snap.templates
        ui.rules = snap.apps
    }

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

    private fun persistConfig() {
        val snap = Snapshot(ui.enabled, ui.templates, ui.rules)
        val json = HideAppListPolicy.toJson(snap)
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
                    updatedRules[pkg] = AppRule(
                        rule.enabled, rule.whitelist, rule.excludeSystemApps,
                        rule.enforceDataIsolation, rule.hideDevSettings,
                        rule.hideAccessibility, rule.hideIme,
                        newTpls, rule.extraApps, emptySet(),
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
                updatedRules[pkg] = AppRule(
                    rule.enabled, rule.whitelist, rule.excludeSystemApps,
                    rule.enforceDataIsolation, rule.hideDevSettings,
                    rule.hideAccessibility, rule.hideIme,
                    newTpls, rule.extraApps, emptySet(),
                )
            }
        }
        ui.templates = updatedTemplates
        ui.rules = updatedRules
        persistConfig()
    }

    private fun saveAppRule(packageName: String, rule: AppRule) {
        val updated = ui.rules.toMutableMap()
        updated[packageName] = rule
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
            putExtra(Intent.EXTRA_TITLE, "hide_my_applist_config.json")
        }
        exportLauncher.launch(intent)
    }

    private fun toast(msg: String) {
        val ctx: Context = context ?: return
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    }

    override fun getMetricsCategory(): Int = MetricsProto.MetricsEvent.VIEW_UNKNOWN
}
