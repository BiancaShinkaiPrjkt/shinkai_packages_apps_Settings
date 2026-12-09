/*
 * SPDX-FileCopyrightText: 2026 Bianca Project
 * SPDX-License-Identifier: Apache-2.0
 */
@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.android.settings.system.spoofing

import android.security.hideapplist.HideAppListPolicy
import android.security.hideapplist.HideAppListPolicy.AppRule
import android.security.hideapplist.HideAppListPolicy.SettingOverride
import android.security.hideapplist.HideAppListPolicy.Template
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.android.settings.R
import com.android.settings.security.applock.AppPickerSearchField
import com.android.settings.security.applock.ExpressiveConfirmDialog

private val PRESET_IDS = listOf(
    HideAppListPolicy.PRESET_ID_ROOT,
    HideAppListPolicy.PRESET_ID_XPOSED,
    HideAppListPolicy.PRESET_ID_DETECTORS,
    HideAppListPolicy.PRESET_ID_SHIZUKU,
    HideAppListPolicy.PRESET_ID_SUSPICIOUS,
    HideAppListPolicy.PRESET_ID_CUSTOM_ROM,
    HideAppListPolicy.PRESET_ID_ACCESSIBILITY,
)

@Composable
fun HideAppListContent(
    ui: HmaUiState,
    onSelectTab: (HmaTab) -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    onToggleGlobal: (HmaGlobalToggle, Boolean) -> Unit,
    onSaveDefaultConfig: (AppRule?) -> Unit,
    onApplyMeowPreset: () -> Unit,
    onRescanPresets: () -> Unit,
    onUpdateIgnoredPresets: (Set<String>) -> Unit,
    onApplyPreset: (String, Set<String>) -> Unit,
    onSaveTemplate: (String?, String, Boolean, Set<String>) -> Unit,
    onDeleteTemplate: (String) -> Unit,
    onSaveSettingsTemplate: (String?, String, List<SettingOverride>) -> Unit,
    onDeleteSettingsTemplate: (String) -> Unit,
    onToggleAppQuick: (HmaAppItem, Boolean) -> Unit,
    onSaveAppRule: (String, AppRule) -> Unit,
    onDeleteAppRule: (String) -> Unit,
    onForceStopApp: (String) -> Unit,
    onClearStats: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onResetAll: () -> Unit,
) {
    // Full-screen AppPolicyEditorScreen (Lunaris style) for either a target app or defaultConfig
    if (ui.editingDefaultConfig) {
        AppPolicyEditorScreen(
            title = stringResource(R.string.hide_applist_default_config_title),
            subtitle = stringResource(R.string.hide_applist_default_config_editor_sub),
            initialRule = ui.defaultConfig,
            templates = ui.templates,
            settingsTemplates = ui.settingsTemplates,
            installedApps = ui.installedApps,
            onBack = { ui.editingDefaultConfig = false },
            onSave = { rule ->
                onSaveDefaultConfig(rule)
                ui.editingDefaultConfig = false
            },
            onDelete = if (ui.defaultConfig != null) {
                {
                    onSaveDefaultConfig(null)
                    ui.editingDefaultConfig = false
                }
            } else null,
            onForceStop = null,
        )
        return
    }

    ui.editingApp?.let { app ->
        AppPolicyEditorScreen(
            title = app.label,
            subtitle = app.packageName,
            initialRule = ui.rules[app.packageName],
            templates = ui.templates,
            settingsTemplates = ui.settingsTemplates,
            installedApps = ui.installedApps,
            onBack = { ui.editingApp = null },
            onSave = { rule ->
                onSaveAppRule(app.packageName, rule)
                ui.editingApp = null
            },
            onDelete = if (ui.rules.containsKey(app.packageName)) {
                {
                    onDeleteAppRule(app.packageName)
                    ui.editingApp = null
                }
            } else null,
            onForceStop = { onForceStopApp(app.packageName) },
        )
        return
    }

    if (ui.showResetConfirm) {
        ExpressiveConfirmDialog(
            title = stringResource(R.string.hide_applist_reset_title),
            message = stringResource(R.string.hide_applist_reset_message),
            confirmText = stringResource(R.string.hide_applist_reset_confirm),
            destructive = true,
            onConfirm = { ui.showResetConfirm = false; onResetAll() },
            onDismiss = { ui.showResetConfirm = false },
        )
    }

    if (ui.showMeowPresetConfirm) {
        ExpressiveConfirmDialog(
            title = stringResource(R.string.hide_applist_meow_confirm_title),
            message = stringResource(R.string.hide_applist_meow_confirm_message),
            confirmText = stringResource(R.string.hide_applist_meow_confirm_action),
            onConfirm = { ui.showMeowPresetConfirm = false; onApplyMeowPreset() },
            onDismiss = { ui.showMeowPresetConfirm = false },
        )
    }

    if (ui.showCreateTemplate || ui.editingTemplateName != null) {
        val oldName = ui.editingTemplateName
        val existing = oldName?.let { ui.templates[it] }
        TemplateEditorDialog(
            initialName = oldName ?: "",
            initialWhitelist = existing?.whitelist ?: false,
            initialApps = existing?.apps ?: emptySet(),
            installedApps = ui.installedApps,
            onSave = { name, wl, apps ->
                onSaveTemplate(oldName, name, wl, apps)
                ui.showCreateTemplate = false
                ui.editingTemplateName = null
            },
            onDelete = oldName?.let { { onDeleteTemplate(it); ui.editingTemplateName = null } },
            onDismiss = { ui.showCreateTemplate = false; ui.editingTemplateName = null },
        )
    }

    if (ui.showCreateSettingsTemplate || ui.editingSettingsTemplateName != null) {
        val oldName = ui.editingSettingsTemplateName
        val existing = oldName?.let { ui.settingsTemplates[it] }
        SettingsTemplateEditorDialog(
            initialName = oldName ?: "",
            initialItems = existing ?: emptyList(),
            onSave = { name, items ->
                onSaveSettingsTemplate(oldName, name, items)
                ui.showCreateSettingsTemplate = false
                ui.editingSettingsTemplateName = null
            },
            onDelete = oldName?.let {
                { onDeleteSettingsTemplate(it); ui.editingSettingsTemplateName = null }
            },
            onDismiss = {
                ui.showCreateSettingsTemplate = false
                ui.editingSettingsTemplateName = null
            },
        )
    }

    if (ui.showIgnoredPresetsPicker) {
        AppMultiPickerDialog(
            title = stringResource(R.string.hide_applist_ignored_presets_title),
            initialSelected = ui.ignoredPackagesForPresets,
            installedApps = ui.installedApps,
            onSave = { pkgs ->
                onUpdateIgnoredPresets(pkgs)
                ui.showIgnoredPresetsPicker = false
            },
            onDismiss = { ui.showIgnoredPresetsPicker = false },
        )
    }

    val activeRulesCount = ui.rules.values.count { it.enabled }
    val tabs = listOf(
        HmaTab.OVERVIEW to stringResource(R.string.app_hide_tab_overview),
        HmaTab.APPS to "${stringResource(R.string.app_hide_tab_apps)} ($activeRulesCount)",
        HmaTab.TEMPLATES to "${stringResource(R.string.app_hide_tab_templates)} (${ui.templates.size + ui.settingsTemplates.size})",
        HmaTab.PRESETS to stringResource(R.string.app_hide_tab_presets),
        HmaTab.STATS to stringResource(R.string.app_hide_tab_stats),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(HmaDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(HmaDimens.SectionGap),
    ) {
        HmaPillTabs(
            tabs = tabs,
            selected = ui.selectedTab,
            onSelect = onSelectTab,
        )

        when (ui.selectedTab) {
            HmaTab.OVERVIEW -> OverviewTab(
                ui = ui,
                activeRulesCount = activeRulesCount,
                onToggleMaster = onToggleMaster,
                onToggleGlobal = onToggleGlobal,
                onEditDefaultConfig = { ui.editingDefaultConfig = true },
                onApplyMeow = { ui.showMeowPresetConfirm = true },
                onImport = onImport,
                onExport = onExport,
                onReset = { ui.showResetConfirm = true },
            )
            HmaTab.APPS -> ScopedAppsTab(
                ui = ui,
                onToggleAppQuick = onToggleAppQuick,
                onEditApp = { ui.editingApp = it },
            )
            HmaTab.TEMPLATES -> TemplatesTab(
                ui = ui,
                onCreateAppTemplate = { ui.showCreateTemplate = true },
                onEditAppTemplate = { ui.editingTemplateName = it },
                onCreateSettingsTemplate = { ui.showCreateSettingsTemplate = true },
                onEditSettingsTemplate = { ui.editingSettingsTemplateName = it },
            )
            HmaTab.PRESETS -> PresetsTab(
                ui = ui,
                onEditIgnored = { ui.showIgnoredPresetsPicker = true },
                onRescan = onRescanPresets,
                onApplyPreset = onApplyPreset,
            )
            HmaTab.STATS -> StatsTab(
                ui = ui,
                onClearStats = onClearStats,
            )
        }
    }
}

@Composable
private fun OverviewTab(
    ui: HmaUiState,
    activeRulesCount: Int,
    onToggleMaster: (Boolean) -> Unit,
    onToggleGlobal: (HmaGlobalToggle, Boolean) -> Unit,
    onEditDefaultConfig: () -> Unit,
    onApplyMeow: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onReset: () -> Unit,
) {
    val heroBg by animateColorAsState(
        targetValue = if (ui.enabled) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(220),
        label = "hmaHeroBg",
    )
    val heroFg = if (ui.enabled) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    HmaCard(containerColor = heroBg, contentColor = heroFg) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HmaIconBadge(
                icon = Icons.Rounded.Shield,
                containerColor = if (ui.enabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                },
                iconTint = if (ui.enabled) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
                },
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_hide_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = if (ui.enabled) {
                        "Active · built into the ROM"
                    } else {
                        "Paused · apps see everything"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = heroFg.copy(alpha = 0.8f),
                )
            }
            Switch(checked = ui.enabled, onCheckedChange = onToggleMaster)
        }

        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HmaStatTile(
                value = activeRulesCount.toString(),
                label = stringResource(R.string.hide_applist_stat_scoped),
                modifier = Modifier.weight(1f),
            )
            HmaStatTile(
                value = (ui.templates.size + ui.settingsTemplates.size).toString(),
                label = stringResource(R.string.hide_applist_stat_templates),
                modifier = Modifier.weight(1f),
            )
            HmaStatTile(
                value = ui.blockedCount.toString(),
                label = stringResource(R.string.hide_applist_stat_blocked),
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = "Schema v${HideAppListPolicy.SCHEMA_VERSION} · AppDataIsoProp=${ui.appDataIsoProp} · VoldIsoProp=${ui.voldIsoProp} · FUSE=${ui.fuseEnabled}",
            style = MaterialTheme.typography.labelSmall,
            color = heroFg.copy(alpha = 0.72f),
        )
    }

    HmaSectionHeader(title = stringResource(R.string.hide_applist_new_installs_category))
    Column(verticalArrangement = Arrangement.spacedBy(HmaDimens.GroupGap)) {
        val def = ui.defaultConfig
        HmaGroupRow(index = 0, count = 1, onClick = onEditDefaultConfig) {
            HmaIconBadge(icon = Icons.Rounded.Tune, size = 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.hide_applist_default_config_title),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = if (def != null && def.enabled) {
                        "Active · ${def.templates.size} templates, ${def.applyPresets.size} presets"
                    } else {
                        stringResource(R.string.hide_applist_default_config_off)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null)
        }
    }

    HmaSectionHeader(title = stringResource(R.string.hide_applist_presets_backup_category))
    Column(verticalArrangement = Arrangement.spacedBy(HmaDimens.GroupGap)) {
        ActionGroupRow(
            index = 0, count = 4,
            icon = Icons.Rounded.AutoAwesome,
            title = stringResource(R.string.hide_applist_meow_title),
            subtitle = stringResource(R.string.hide_applist_meow_summary),
            onClick = onApplyMeow,
        )
        ActionGroupRow(
            index = 1, count = 4,
            icon = Icons.Rounded.FileDownload,
            title = stringResource(R.string.app_hide_import_json),
            subtitle = "HMA-OSS v${HideAppListPolicy.SCHEMA_VERSION} JSON",
            onClick = onImport,
        )
        ActionGroupRow(
            index = 2, count = 4,
            icon = Icons.Rounded.FileUpload,
            title = stringResource(R.string.app_hide_export_json),
            subtitle = "HMA-OSS v${HideAppListPolicy.SCHEMA_VERSION} JSON",
            onClick = onExport,
        )
        ActionGroupRow(
            index = 3, count = 4,
            icon = Icons.Rounded.History,
            title = stringResource(R.string.app_hide_reset_config),
            subtitle = stringResource(R.string.hide_applist_reset_summary),
            onClick = onReset,
        )
    }

    HmaSectionHeader(title = stringResource(R.string.hide_applist_isolation_category))
    Column(verticalArrangement = Arrangement.spacedBy(HmaDimens.GroupGap)) {
        GlobalToggleRow(
            index = 0, count = 5,
            title = stringResource(R.string.hide_applist_force_mount_title),
            subtitle = stringResource(R.string.hide_applist_force_mount_summary),
            checked = ui.forceMountData,
            onChange = { onToggleGlobal(HmaGlobalToggle.FORCE_MOUNT_DATA, it) },
        )
        GlobalToggleRow(
            index = 1, count = 5,
            title = stringResource(R.string.hide_applist_disable_launch_prot_title),
            subtitle = stringResource(R.string.hide_applist_disable_launch_prot_summary),
            checked = ui.disableActivityLaunchProtection,
            onChange = { onToggleGlobal(HmaGlobalToggle.DISABLE_LAUNCH_PROTECTION, it) },
        )
        GlobalToggleRow(
            index = 2, count = 5,
            title = stringResource(R.string.hide_applist_propless_appdata_title),
            subtitle = stringResource(R.string.hide_applist_propless_appdata_summary),
            checked = ui.altAppDataIsolation,
            onChange = { onToggleGlobal(HmaGlobalToggle.PROPLESS_APP_DATA_ISOLATION, it) },
        )
        GlobalToggleRow(
            index = 3, count = 5,
            title = stringResource(R.string.hide_applist_propless_vold_title),
            subtitle = stringResource(R.string.hide_applist_propless_vold_summary),
            checked = ui.altVoldAppDataIsolation,
            onChange = { onToggleGlobal(HmaGlobalToggle.PROPLESS_VOLD_ISOLATION, it) },
        )
        GlobalToggleRow(
            index = 4, count = 5,
            title = stringResource(R.string.hide_applist_skip_system_vold_title),
            subtitle = stringResource(R.string.hide_applist_skip_system_vold_summary),
            checked = ui.skipSystemAppDataIsolation,
            onChange = { onToggleGlobal(HmaGlobalToggle.SKIP_SYSTEM_VOLD_ISOLATION, it) },
        )
    }
}

@Composable
private fun ScopedAppsTab(
    ui: HmaUiState,
    onToggleAppQuick: (HmaAppItem, Boolean) -> Unit,
    onEditApp: (HmaAppItem) -> Unit,
) {
    val configuredCount = ui.rules.size
    val filteredApps = remember(
        ui.installedApps,
        ui.searchQuery,
        ui.showConfiguredOnly,
        ui.showSystemApps,
        ui.rules,
    ) {
        val q = ui.searchQuery.trim().lowercase()
        ui.installedApps.filter { app ->
            val hasRule = ui.rules.containsKey(app.packageName)
            (!ui.showConfiguredOnly || hasRule) &&
                (ui.showSystemApps || !app.isSystem || hasRule) &&
                (q.isEmpty() ||
                    app.label.lowercase().contains(q) ||
                    app.packageName.lowercase().contains(q))
        }
    }

    AppPickerSearchField(
        query = ui.searchQuery,
        onQueryChange = { ui.searchQuery = it },
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = ui.showConfiguredOnly,
            onClick = { ui.showConfiguredOnly = !ui.showConfiguredOnly },
            label = { Text("Configured ($configuredCount)") },
        )
        FilterChip(
            selected = ui.showSystemApps,
            onClick = { ui.showSystemApps = !ui.showSystemApps },
            label = { Text(stringResource(R.string.hide_applist_system_apps_chip)) },
        )
    }

    if (ui.loading) {
        Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(HmaDimens.GroupGap)) {
        filteredApps.forEachIndexed { idx, app ->
            val rule = ui.rules[app.packageName]
            val summary = buildAppSummary(rule)
            val matchedPresets = remember(app.packageName, ui.presetPackages) {
                ui.presetPackages.filterValues { app.packageName in it }.keys
            }
            HmaGroupRow(
                index = idx,
                count = filteredApps.size,
                onClick = { onEditApp(app) },
            ) {
                val bmp = remember(app.packageName) {
                    runCatching { app.icon?.toBitmap(72, 72)?.asImageBitmap() }.getOrNull()
                }
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = null,
                        modifier = Modifier.size(38.dp).clip(CircleShape),
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (rule?.enabled == true) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (matchedPresets.isNotEmpty()) {
                        Text(
                            text = "Hidden from scoped apps via: ${matchedPresets.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Switch(
                    checked = rule?.enabled == true,
                    onCheckedChange = { onToggleAppQuick(app, it) },
                )
            }
        }
    }
}

private fun buildAppSummary(rule: AppRule?): String {
    if (rule == null) return "HMA OFF · Sees normal apps (tap to configure)"
    if (rule.unrestricted) return "HMA OFF · Unrestricted (sees all apps, bypasses ROM hide)"
    if (!rule.enabled) return "HMA OFF · Sees normal apps (tap to configure)"
    val mode = if (rule.whitelist) "Whitelist" else "Blacklist"
    val parts = mutableListOf("HMA ON", mode)
    if (rule.templates.isNotEmpty()) parts.add("${rule.templates.size} tpl")
    if (rule.hideDevSettings || rule.hideAccessibility || rule.hideIme ||
        rule.applySettingTemplates.isNotEmpty() || rule.extraSettings.isNotEmpty()
    ) {
        parts.add("Settings")
    }
    if (rule.hideInstallationSource || rule.hideSystemInstallationSource) parts.add("Installer")
    if (rule.restrictedZygotePermissions.isNotEmpty()) {
        parts.add("GIDs:${rule.restrictedZygotePermissions.size}")
    }
    return parts.joinToString(" · ")
}

@Composable
private fun TemplatesTab(
    ui: HmaUiState,
    onCreateAppTemplate: () -> Unit,
    onEditAppTemplate: (String) -> Unit,
    onCreateSettingsTemplate: () -> Unit,
    onEditSettingsTemplate: (String) -> Unit,
) {
    HmaSectionHeader(
        title = "App Templates (${ui.templates.size})",
        trailing = {
            FilledTonalButton(onClick = onCreateAppTemplate) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.hide_applist_template_create))
            }
        },
    )

    if (ui.templates.isEmpty()) {
        HmaCard {
            Text(
                text = "No blacklist or whitelist templates created yet",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        val entries = ui.templates.entries.toList()
        Column(verticalArrangement = Arrangement.spacedBy(HmaDimens.GroupGap)) {
            entries.forEachIndexed { idx, (name, tpl) ->
                HmaGroupRow(
                    index = idx,
                    count = entries.size,
                    onClick = { onEditAppTemplate(name) },
                ) {
                    HmaIconBadge(icon = Icons.Rounded.Layers, size = 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            text = "${if (tpl.whitelist) "Whitelist" else "Blacklist"} · ${tpl.apps.size} packages",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                }
            }
        }
    }

    HmaSectionHeader(
        title = "Settings Templates (${ui.settingsTemplates.size})",
        trailing = {
            FilledTonalButton(onClick = onCreateSettingsTemplate) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.hide_applist_stpl_create))
            }
        },
    )

    if (ui.settingsTemplates.isEmpty()) {
        HmaCard {
            Text(
                text = "No settings templates created yet",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        val stEntries = ui.settingsTemplates.entries.toList()
        Column(verticalArrangement = Arrangement.spacedBy(HmaDimens.GroupGap)) {
            stEntries.forEachIndexed { idx, (name, items) ->
                HmaGroupRow(
                    index = idx,
                    count = stEntries.size,
                    onClick = { onEditSettingsTemplate(name) },
                ) {
                    HmaIconBadge(icon = Icons.Rounded.Tune, size = 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            text = "${items.size} overrides",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun PresetsTab(
    ui: HmaUiState,
    onEditIgnored: () -> Unit,
    onRescan: () -> Unit,
    onApplyPreset: (String, Set<String>) -> Unit,
) {
    HmaCard {
        Text(
            text = "Ignored Packages for Presets",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = onEditIgnored, modifier = Modifier.weight(1f)) {
                Text("Ignored (${ui.ignoredPackagesForPresets.size})")
            }
            FilledTonalButton(
                onClick = onRescan,
                enabled = !ui.rescanningPresets,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    if (ui.rescanningPresets) {
                        stringResource(R.string.app_hide_presets_reloading)
                    } else {
                        stringResource(R.string.app_hide_reload_presets)
                    },
                )
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(HmaDimens.GroupGap)) {
        PRESET_IDS.forEachIndexed { idx, presetId ->
            val matched = ui.presetPackages[presetId] ?: emptySet()
            HmaGroupRow(
                index = idx,
                count = PRESET_IDS.size,
                onClick = { onApplyPreset(presetId, matched) },
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = presetId,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "${matched.size} installed packages matched",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(R.string.hide_applist_preset_save_tpl),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun StatsTab(
    ui: HmaUiState,
    onClearStats: () -> Unit,
) {
    HmaCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
        Text(
            text = "Total Filtered Queries: ${ui.blockedCount}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(
            text = "${ui.filterStats.size} active caller packages recorded",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
        )
        Spacer(Modifier.height(10.dp))
        FilledTonalButton(onClick = onClearStats) {
            Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.hide_applist_clear_stats))
        }
    }

    if (ui.filterStats.isNotEmpty()) {
        val sorted = ui.filterStats.entries.sortedByDescending { it.value }
        Column(verticalArrangement = Arrangement.spacedBy(HmaDimens.GroupGap)) {
            sorted.forEachIndexed { idx, (pkg, count) ->
                HmaGroupRow(index = idx, count = sorted.size) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pkg,
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppPolicyEditorScreen(
    title: String,
    subtitle: String,
    initialRule: AppRule?,
    templates: Map<String, Template>,
    settingsTemplates: Map<String, List<SettingOverride>>,
    installedApps: List<HmaAppItem>,
    onBack: () -> Unit,
    onSave: (AppRule) -> Unit,
    onDelete: (() -> Unit)?,
    onForceStop: (() -> Unit)?,
) {
    var enabled by remember { mutableStateOf(initialRule?.enabled ?: true) }
    var unrestricted by remember { mutableStateOf(initialRule?.unrestricted ?: false) }
    var whitelist by remember { mutableStateOf(initialRule?.whitelist ?: false) }
    var excludeSystemApps by remember { mutableStateOf(initialRule?.excludeSystemApps ?: true) }
    var hideInstallSource by remember { mutableStateOf(initialRule?.hideInstallationSource ?: false) }
    var hideSysInstallSource by remember { mutableStateOf(initialRule?.hideSystemInstallationSource ?: false) }
    var excludeTargetInstallSource by remember { mutableStateOf(initialRule?.excludeTargetInstallationSource ?: false) }
    var invertLaunchProt by remember { mutableStateOf(initialRule?.invertActivityLaunchProtection ?: false) }
    var excludeVoldIso by remember { mutableStateOf(initialRule?.excludeVoldIsolation ?: false) }
    var hideDevSettings by remember { mutableStateOf(initialRule?.hideDevSettings ?: false) }
    var hideA11y by remember { mutableStateOf(initialRule?.hideAccessibility ?: false) }
    var hideIme by remember { mutableStateOf(initialRule?.hideIme ?: false) }
    var selectedTpls by remember { mutableStateOf(initialRule?.templates ?: emptySet()) }
    var selectedPresets by remember { mutableStateOf(initialRule?.applyPresets ?: emptySet()) }
    var selectedSettingTpls by remember { mutableStateOf(initialRule?.applySettingTemplates ?: emptySet()) }
    var extraSettings by remember { mutableStateOf(initialRule?.extraSettings ?: emptyList()) }
    var extraApps by remember { mutableStateOf(initialRule?.extraApps ?: emptySet()) }
    var extraOppositeApps by remember { mutableStateOf(initialRule?.extraOppositeApps ?: emptySet()) }
    var restrictedGids by remember { mutableStateOf(initialRule?.restrictedZygotePermissions ?: emptyList()) }

    var showExtraPicker by remember { mutableStateOf(false) }
    var showOppositePicker by remember { mutableStateOf(false) }
    var showAddSettingOverride by remember { mutableStateOf(false) }

    fun buildRule(): AppRule = AppRule(
        enabled,
        whitelist,
        excludeSystemApps,
        false,
        excludeVoldIso,
        invertLaunchProt,
        hideInstallSource,
        hideSysInstallSource,
        excludeTargetInstallSource,
        hideDevSettings,
        hideA11y,
        hideIme,
        selectedTpls,
        selectedPresets,
        extraApps,
        extraOppositeApps,
        emptySet(),
        unrestricted,
        restrictedGids,
        selectedSettingTpls,
        extraSettings,
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    if (onForceStop != null) {
                        IconButton(onClick = onForceStop) {
                            Icon(Icons.Rounded.StopCircle, contentDescription = null)
                        }
                    }
                    if (onDelete != null) {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Rounded.Delete, contentDescription = null)
                        }
                    }
                    IconButton(onClick = { onSave(buildRule()) }) {
                        Icon(Icons.Rounded.Save, contentDescription = null)
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(HmaDimens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(HmaDimens.GroupGap)) {
                GlobalToggleRow(
                    index = 0, count = 2,
                    title = "Enable HMA for this app",
                    subtitle = "ON = hide selected apps/settings from this app · OFF = this app can see other apps",
                    checked = enabled,
                    onChange = { enabled = it },
                )
                GlobalToggleRow(
                    index = 1, count = 2,
                    title = "Bypass built-in ROM hide (see all apps)",
                    subtitle = null,
                    checked = unrestricted,
                    onChange = { unrestricted = it },
                )
            }

            HmaSectionHeader(title = "Package Visibility Mode")
            Column(verticalArrangement = Arrangement.spacedBy(HmaDimens.GroupGap)) {
                GlobalToggleRow(
                    index = 0, count = 2,
                    title = "Whitelist mode",
                    subtitle = if (whitelist) {
                        "Hides everything EXCEPT selected templates & apps"
                    } else {
                        "Hides ONLY selected templates, presets & apps"
                    },
                    checked = whitelist,
                    onChange = { whitelist = it },
                )
                GlobalToggleRow(
                    index = 1, count = 2,
                    title = "Exclude system apps",
                    subtitle = "Keep system packages visible in whitelist mode",
                    checked = excludeSystemApps,
                    onChange = { excludeSystemApps = it },
                )
            }

            HmaSectionHeader(title = "App Templates")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                templates.filterValues { it.whitelist == whitelist }.keys.forEach { tplName ->
                    val sel = tplName in selectedTpls
                    FilterChip(
                        selected = sel,
                        onClick = {
                            selectedTpls = if (sel) selectedTpls - tplName else selectedTpls + tplName
                        },
                        label = { Text(tplName) },
                    )
                }
            }

            HmaSectionHeader(title = "Dynamic App Presets")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PRESET_IDS.forEach { pid ->
                    val sel = pid in selectedPresets
                    FilterChip(
                        selected = sel,
                        onClick = {
                            selectedPresets = if (sel) selectedPresets - pid else selectedPresets + pid
                        },
                        label = { Text(pid) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = { showExtraPicker = true },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Extra (${extraApps.size})")
                }
                OutlinedButton(
                    onClick = { showOppositePicker = true },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Opposite (${extraOppositeApps.size})")
                }
            }

            HmaSectionHeader(title = "Installer, Launch & Isolation")
            Column(verticalArrangement = Arrangement.spacedBy(HmaDimens.GroupGap)) {
                GlobalToggleRow(
                    index = 0, count = 5,
                    title = "Spoof installation source",
                    subtitle = "Reports com.android.vending + Play Store signature for user apps",
                    checked = hideInstallSource,
                    onChange = { hideInstallSource = it },
                )
                GlobalToggleRow(
                    index = 1, count = 5,
                    title = "Spoof system app install source",
                    subtitle = "Reports null / preload for system apps",
                    checked = hideSysInstallSource,
                    onChange = { hideSysInstallSource = it },
                )
                GlobalToggleRow(
                    index = 2, count = 5,
                    title = "Exclude self from install source spoof",
                    subtitle = "App sees its own genuine installer",
                    checked = excludeTargetInstallSource,
                    onChange = { excludeTargetInstallSource = it },
                )
                GlobalToggleRow(
                    index = 3, count = 5,
                    title = "Invert activity launch protection",
                    subtitle = "Flips the global activity/broadcast blocking flag for this app",
                    checked = invertLaunchProt,
                    onChange = { invertLaunchProt = it },
                )
                GlobalToggleRow(
                    index = 4, count = 5,
                    title = "Exclude from Vold storage isolation",
                    subtitle = "Skips FUSE Android/data isolation for this app",
                    checked = excludeVoldIso,
                    onChange = { excludeVoldIso = it },
                )
            }

            HmaSectionHeader(title = "Restricted Zygote Permissions (GIDs)")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                HideAppListPolicy.ZYGOTE_GID_MAP.forEach { (gidName, gidVal) ->
                    val sel = gidVal in restrictedGids
                    FilterChip(
                        selected = sel,
                        onClick = {
                            restrictedGids = if (sel) restrictedGids - gidVal else restrictedGids + gidVal
                        },
                        label = { Text("$gidName ($gidVal)") },
                    )
                }
            }

            HmaSectionHeader(title = "Settings Spoofing")
            Column(verticalArrangement = Arrangement.spacedBy(HmaDimens.GroupGap)) {
                GlobalToggleRow(
                    index = 0, count = 3,
                    title = "Hide Developer Options",
                    subtitle = "adb_enabled, adb_wifi_enabled, development_settings_enabled, hidden_api_policy, mock_location",
                    checked = hideDevSettings,
                    onChange = { hideDevSettings = it },
                )
                GlobalToggleRow(
                    index = 1, count = 3,
                    title = "Hide Accessibility Services",
                    subtitle = "accessibility_enabled, enabled_accessibility_services",
                    checked = hideA11y,
                    onChange = { hideA11y = it },
                )
                GlobalToggleRow(
                    index = 2, count = 3,
                    title = "Hide Input Method & TTS",
                    subtitle = "default_input_method, tts_default_synth",
                    checked = hideIme,
                    onChange = { hideIme = it },
                )
            }

            if (settingsTemplates.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    settingsTemplates.keys.forEach { stName ->
                        val sel = stName in selectedSettingTpls
                        FilterChip(
                            selected = sel,
                            onClick = {
                                selectedSettingTpls = if (sel) {
                                    selectedSettingTpls - stName
                                } else {
                                    selectedSettingTpls + stName
                                }
                            },
                            label = { Text("set:$stName") },
                        )
                    }
                }
            }

            FilledTonalButton(
                onClick = { showAddSettingOverride = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.hide_applist_add_setting_override))
            }

            extraSettings.forEach { item ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${item.database}:${item.name}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                            )
                            Text(
                                text = item.value ?: "<null>",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { extraSettings = extraSettings - item }) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Button(
                onClick = { onSave(buildRule()) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(android.R.string.ok))
            }
        }
    }

    if (showExtraPicker) {
        AppMultiPickerDialog(
            title = "Extra Apps",
            initialSelected = extraApps,
            installedApps = installedApps,
            onSave = { extraApps = it; showExtraPicker = false },
            onDismiss = { showExtraPicker = false },
        )
    }

    if (showOppositePicker) {
        AppMultiPickerDialog(
            title = "Extra Opposite Apps",
            initialSelected = extraOppositeApps,
            installedApps = installedApps,
            onSave = { extraOppositeApps = it; showOppositePicker = false },
            onDismiss = { showOppositePicker = false },
        )
    }

    if (showAddSettingOverride) {
        AddSettingOverrideDialog(
            onAdd = { item -> extraSettings = extraSettings + item; showAddSettingOverride = false },
            onDismiss = { showAddSettingOverride = false },
        )
    }
}

@Composable
private fun ActionGroupRow(
    index: Int,
    count: Int,
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    HmaGroupRow(index = index, count = count, onClick = onClick) {
        HmaIconBadge(icon = icon, size = 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null)
    }
}

@Composable
private fun GlobalToggleRow(
    index: Int,
    count: Int,
    title: String,
    subtitle: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    HmaGroupRow(index = index, count = count, onClick = { onChange(!checked) }) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
