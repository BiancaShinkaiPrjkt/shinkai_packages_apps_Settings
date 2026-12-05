/*
 * SPDX-FileCopyrightText: 2026 Bianca Project
 * SPDX-License-Identifier: Apache-2.0
 */
@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.android.settings.system.spoofing

import android.security.hideapplist.HideAppListPolicy
import android.security.hideapplist.HideAppListPolicy.AppRule
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.android.settings.security.applock.ExpressiveAction
import com.android.settings.security.applock.ExpressiveActionRow
import com.android.settings.security.applock.ExpressiveConfirmDialog
import com.android.settings.security.applock.ExpressiveGroup
import com.android.settings.security.applock.ExpressiveNavRow
import com.android.settings.security.applock.ExpressiveRow
import com.android.settings.security.applock.ExpressiveScreen
import com.android.settings.security.applock.ExpressiveSwitchRow
import com.android.settings.security.applock.ExpressiveTone
import com.android.settingslib.spa.framework.theme.SettingsSpace

@Composable
fun HideAppListContent(
    ui: HmaUiState,
    onSelectTab: (HmaTab) -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    onToggleGlobal: (HmaGlobalToggle, Boolean) -> Unit,
    onSaveDefaultConfig: (AppRule?) -> Unit,
    onApplyMeowPreset: () -> Unit,
    onApplyPreset: (String, Set<String>) -> Unit,
    onSaveTemplate: (String?, String, Boolean, Set<String>) -> Unit,
    onDeleteTemplate: (String) -> Unit,
    onToggleAppQuick: (HmaAppItem, Boolean) -> Unit,
    onSaveAppRule: (String, AppRule) -> Unit,
    onDeleteAppRule: (String) -> Unit,
    onForceStopApp: (String) -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onResetAll: () -> Unit,
) {
    val activeRulesCount = ui.rules.values.count { it.enabled }

    if (ui.showResetConfirm) {
        ExpressiveConfirmDialog(
            title = stringResource(R.string.hide_applist_reset_title),
            message = stringResource(R.string.hide_applist_reset_message),
            confirmText = stringResource(R.string.hide_applist_reset_confirm),
            destructive = true,
            onConfirm = {
                ui.showResetConfirm = false
                onResetAll()
            },
            onDismiss = { ui.showResetConfirm = false },
        )
    }

    if (ui.showMeowPresetConfirm) {
        ExpressiveConfirmDialog(
            title = stringResource(R.string.hide_applist_meow_confirm_title),
            message = stringResource(R.string.hide_applist_meow_confirm_message),
            confirmText = stringResource(R.string.hide_applist_meow_confirm_action),
            onConfirm = {
                ui.showMeowPresetConfirm = false
                onApplyMeowPreset()
            },
            onDismiss = { ui.showMeowPresetConfirm = false },
        )
    }

    if (ui.showDefaultConfigDialog) {
        DefaultConfigEditorDialog(
            initialRule = ui.defaultConfig,
            templates = ui.templates,
            onSave = { rule ->
                onSaveDefaultConfig(rule)
                ui.showDefaultConfigDialog = false
            },
            onDismiss = { ui.showDefaultConfigDialog = false },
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
            onDelete = oldName?.let {
                {
                    onDeleteTemplate(it)
                    ui.editingTemplateName = null
                }
            },
            onDismiss = {
                ui.showCreateTemplate = false
                ui.editingTemplateName = null
            },
        )
    }

    ui.editingApp?.let { app ->
        val existing = ui.rules[app.packageName]
        AppRuleEditorDialog(
            app = app,
            initialRule = existing,
            templates = ui.templates,
            installedApps = ui.installedApps,
            onSave = { rule, forceStop ->
                onSaveAppRule(app.packageName, rule)
                if (forceStop) onForceStopApp(app.packageName)
                ui.editingApp = null
            },
            onRemove = existing?.let {
                {
                    onDeleteAppRule(app.packageName)
                    ui.editingApp = null
                }
            },
            onDismiss = { ui.editingApp = null },
        )
    }

    ExpressiveScreen {
        item {
            HmaTabBar(
                selected = ui.selectedTab,
                scopedCount = activeRulesCount,
                templateCount = ui.templates.size,
                onSelect = onSelectTab,
            )
        }

        when (ui.selectedTab) {
            HmaTab.OVERVIEW -> renderOverviewTab(
                ui = ui,
                scopedCount = activeRulesCount,
                onToggleMaster = onToggleMaster,
                onToggleGlobal = onToggleGlobal,
                onOpenDefaultConfig = { ui.showDefaultConfigDialog = true },
                onClickMeow = { ui.showMeowPresetConfirm = true },
                onImport = onImport,
                onExport = onExport,
                onRequestReset = { ui.showResetConfirm = true },
            )
            HmaTab.APPS -> renderAppsTab(
                ui = ui,
                scopedCount = activeRulesCount,
                onToggleAppQuick = onToggleAppQuick,
            )
            HmaTab.TEMPLATES -> renderTemplatesTab(ui = ui)
            HmaTab.PRESETS -> renderPresetsTab(
                onClickMeow = { ui.showMeowPresetConfirm = true },
                onApplyPreset = onApplyPreset,
                onImport = onImport,
                onExport = onExport,
                onRequestReset = { ui.showResetConfirm = true },
            )
        }
    }
}

@Composable
private fun HmaTabBar(
    selected: HmaTab,
    scopedCount: Int,
    templateCount: Int,
    onSelect: (HmaTab) -> Unit,
) {
    val tabs = listOf(
        HmaTab.OVERVIEW to stringResource(R.string.hide_applist_tab_overview),
        HmaTab.APPS to stringResource(R.string.hide_applist_tab_apps, scopedCount),
        HmaTab.TEMPLATES to stringResource(R.string.hide_applist_tab_templates, templateCount),
        HmaTab.PRESETS to stringResource(R.string.hide_applist_tab_presets),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = SettingsSpace.small1, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tabs.forEach { (tab, label) ->
            val isSelected = selected == tab
            Surface(
                onClick = { onSelect(tab) },
                shape = CircleShape,
                color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    maxLines = 1,
                )
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.renderOverviewTab(
    ui: HmaUiState,
    scopedCount: Int,
    onToggleMaster: (Boolean) -> Unit,
    onToggleGlobal: (HmaGlobalToggle, Boolean) -> Unit,
    onOpenDefaultConfig: () -> Unit,
    onClickMeow: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onRequestReset: () -> Unit,
) {
    item {
        HmaOverviewStatusCard(
            enabled = ui.enabled,
            scopedCount = scopedCount,
            templateCount = ui.templates.size,
            blockedCount = ui.blockedCount,
            appDataIsoProp = ui.appDataIsoProp,
            voldIsoProp = ui.voldIsoProp,
            fuseEnabled = ui.fuseEnabled,
            onToggleMaster = onToggleMaster,
        )
    }

    item {
        SectionHeader(stringResource(R.string.hide_applist_new_installs_category))
    }
    item {
        val defaultCfg = ui.defaultConfig
        val defaultSummary = if (defaultCfg == null) {
            stringResource(R.string.hide_applist_default_config_off)
        } else {
            stringResource(
                R.string.hide_applist_default_config_on,
                stringResource(
                    if (defaultCfg.whitelist) R.string.hide_applist_mode_whitelist
                    else R.string.hide_applist_mode_blacklist
                ),
                defaultCfg.templates.size,
                defaultCfg.applyPresets.size,
            )
        }
        OverviewFeatureCard(
            icon = Icons.Rounded.AutoAwesome,
            iconBg = MaterialTheme.colorScheme.primaryContainer,
            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
            title = stringResource(R.string.hide_applist_default_config_title),
            summary = defaultSummary,
            trailingIcon = Icons.Rounded.Edit,
            onClick = onOpenDefaultConfig,
        )
    }

    item {
        SectionHeader(stringResource(R.string.hide_applist_presets_backup_category))
    }
    item {
        OverviewFeatureCard(
            icon = Icons.Rounded.Layers,
            iconBg = MaterialTheme.colorScheme.tertiaryContainer,
            iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
            title = stringResource(R.string.hide_applist_meow_title),
            summary = stringResource(R.string.hide_applist_meow_summary),
            trailingIcon = null,
            onClick = onClickMeow,
        )
    }
    item {
        ExpressiveActionRow(
            inset = true,
            actions = listOf(
                ExpressiveAction(stringResource(R.string.hide_applist_import), Icons.Rounded.FileDownload) {
                    onImport()
                },
                ExpressiveAction(stringResource(R.string.hide_applist_export), Icons.Rounded.FileUpload) {
                    onExport()
                },
                ExpressiveAction(stringResource(R.string.hide_applist_reset_title), Icons.Rounded.History) {
                    onRequestReset()
                },
            ),
        )
    }

    ExpressiveGroup(title = stringResource(R.string.hide_applist_isolation_category)) {
        item {
            ExpressiveSwitchRow(
                titleText = stringResource(R.string.hide_applist_force_mount_title),
                summaryText = stringResource(R.string.hide_applist_force_mount_summary),
                isChecked = ui.forceMountData,
                onChange = { onToggleGlobal(HmaGlobalToggle.FORCE_MOUNT_DATA, it) },
            )
        }
        item {
            ExpressiveSwitchRow(
                titleText = stringResource(R.string.hide_applist_disable_launch_prot_title),
                summaryText = stringResource(R.string.hide_applist_disable_launch_prot_summary),
                isChecked = ui.disableActivityLaunchProtection,
                onChange = { onToggleGlobal(HmaGlobalToggle.DISABLE_LAUNCH_PROTECTION, it) },
            )
        }
        item {
            ExpressiveSwitchRow(
                titleText = stringResource(R.string.hide_applist_propless_appdata_title),
                summaryText = stringResource(R.string.hide_applist_propless_appdata_summary),
                isChecked = ui.altAppDataIsolation,
                onChange = { onToggleGlobal(HmaGlobalToggle.PROPLESS_APP_DATA_ISOLATION, it) },
            )
        }
        item {
            ExpressiveSwitchRow(
                titleText = stringResource(R.string.hide_applist_propless_vold_title),
                summaryText = stringResource(R.string.hide_applist_propless_vold_summary),
                isChecked = ui.altVoldAppDataIsolation,
                onChange = { onToggleGlobal(HmaGlobalToggle.PROPLESS_VOLD_ISOLATION, it) },
            )
        }
        item {
            ExpressiveSwitchRow(
                titleText = stringResource(R.string.hide_applist_skip_system_vold_title),
                summaryText = stringResource(R.string.hide_applist_skip_system_vold_summary),
                isChecked = ui.skipSystemAppDataIsolation,
                onChange = { onToggleGlobal(HmaGlobalToggle.SKIP_SYSTEM_VOLD_ISOLATION, it) },
            )
        }
    }
}

@Composable
private fun HmaOverviewStatusCard(
    enabled: Boolean,
    scopedCount: Int,
    templateCount: Int,
    blockedCount: Long,
    appDataIsoProp: Boolean,
    voldIsoProp: Boolean,
    fuseEnabled: Boolean,
    onToggleMaster: (Boolean) -> Unit,
) {
    val containerColor = if (enabled) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceContainerHigh
    val contentColor = if (enabled) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurface
    val statCardColor = if (enabled) MaterialTheme.colorScheme.surface.copy(alpha = 0.28f)
    else MaterialTheme.colorScheme.surfaceContainerLow

    Surface(
        onClick = { onToggleMaster(!enabled) },
        shape = RoundedCornerShape(28.dp),
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsSpace.small1, vertical = 4.dp),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = contentColor.copy(alpha = 0.16f),
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.hide_applist_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor,
                    )
                    Text(
                        text = stringResource(
                            if (enabled) R.string.hide_applist_status_active
                            else R.string.hide_applist_status_inactive
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor.copy(alpha = 0.85f),
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = contentColor.copy(alpha = 0.22f),
                    modifier = Modifier.size(32.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (enabled) Icons.Rounded.Check else Icons.Rounded.Close,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatBox(
                    value = scopedCount.toString(),
                    label = stringResource(R.string.hide_applist_stat_scoped),
                    bgColor = statCardColor,
                    textColor = contentColor,
                    modifier = Modifier.weight(1f),
                )
                StatBox(
                    value = templateCount.toString(),
                    label = stringResource(R.string.hide_applist_stat_templates),
                    bgColor = statCardColor,
                    textColor = contentColor,
                    modifier = Modifier.weight(1f),
                )
                StatBox(
                    value = blockedCount.toString(),
                    label = stringResource(R.string.hide_applist_stat_blocked),
                    bgColor = statCardColor,
                    textColor = contentColor,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = stringResource(
                    R.string.hide_applist_schema_status,
                    HideAppListPolicy.SCHEMA_VERSION,
                    appDataIsoProp.toString(),
                    voldIsoProp.toString(),
                    fuseEnabled.toString(),
                ),
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                color = contentColor.copy(alpha = 0.82f),
            )
        }
    }
}

@Composable
private fun StatBox(
    value: String,
    label: String,
    bgColor: androidx.compose.ui.graphics.Color,
    textColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bgColor,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = textColor,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = textColor.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
    )
}

@Composable
private fun OverviewFeatureCard(
    icon: ImageVector,
    iconBg: androidx.compose.ui.graphics.Color,
    iconTint: androidx.compose.ui.graphics.Color,
    title: String,
    summary: String,
    trailingIcon: ImageVector?,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsSpace.small1, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = iconBg,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (trailingIcon != null) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.renderAppsTab(
    ui: HmaUiState,
    scopedCount: Int,
    onToggleAppQuick: (HmaAppItem, Boolean) -> Unit,
) {
    item {
        Box(modifier = Modifier.padding(horizontal = SettingsSpace.small1, vertical = 4.dp)) {
            AppPickerSearchField(
                query = ui.searchQuery,
                onQueryChange = { ui.searchQuery = it },
                placeholder = stringResource(R.string.hide_applist_search_hint),
            )
        }
    }
    item {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsSpace.small1, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = ui.showConfiguredOnly,
                onClick = { ui.showConfiguredOnly = !ui.showConfiguredOnly },
                label = {
                    Text(stringResource(R.string.hide_applist_configured_chip, scopedCount))
                },
            )
            FilterChip(
                selected = ui.showSystemApps,
                onClick = { ui.showSystemApps = !ui.showSystemApps },
                label = {
                    Text(stringResource(R.string.hide_applist_system_apps_chip))
                },
            )
        }
    }

    if (ui.loading) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
        return
    }

    item {
        val filteredApps = remember(
            ui.installedApps,
            ui.searchQuery,
            ui.showConfiguredOnly,
            ui.showSystemApps,
            ui.rules,
        ) {
            val q = ui.searchQuery.trim().lowercase()
            ui.installedApps
                .asSequence()
                .filter { item ->
                    val rule = ui.rules[item.packageName]
                    val isConfigured = rule != null && rule.enabled
                    (!ui.showConfiguredOnly || isConfigured) &&
                        (ui.showSystemApps || !item.isSystem || rule != null) &&
                        (q.isEmpty() ||
                            item.label.lowercase().contains(q) ||
                            item.packageName.lowercase().contains(q))
                }
                .sortedWith(
                    compareByDescending<HmaAppItem> { ui.rules[it.packageName]?.enabled == true }
                        .thenByDescending { ui.rules.containsKey(it.packageName) }
                        .thenBy { it.label.lowercase() }
                )
                .toList()
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsSpace.small1),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            filteredApps.forEach { app ->
                val rule = ui.rules[app.packageName]
                val isOn = rule != null && rule.enabled
                val modeLabel = if (rule?.whitelist == true) {
                    stringResource(R.string.hide_applist_mode_whitelist)
                } else {
                    stringResource(R.string.hide_applist_mode_blacklist)
                }
                val summaryText = if (isOn) {
                    stringResource(
                        R.string.hide_applist_app_on_summary,
                        "$modeLabel (${rule!!.resolvedApps.size})",
                    )
                } else {
                    stringResource(R.string.hide_applist_app_off_summary)
                }
                Surface(
                    onClick = { ui.editingApp = app },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        app.icon?.let { d ->
                            Image(
                                bitmap = d.toBitmap(96, 96).asImageBitmap(),
                                contentDescription = null,
                                modifier = Modifier.size(36.dp),
                            )
                        } ?: Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = app.packageName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = summaryText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isOn) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = isOn,
                            onCheckedChange = { checked -> onToggleAppQuick(app, checked) },
                        )
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.renderTemplatesTab(
    ui: HmaUiState,
) {
    ExpressiveGroup(title = stringResource(R.string.hide_applist_templates_category)) {
        item {
            ExpressiveNavRow(
                title = stringResource(R.string.hide_applist_create_template),
                summary = stringResource(R.string.hide_applist_create_template_summary),
                onClick = { ui.showCreateTemplate = true },
            )
        }
        ui.templates.keys.sorted().forEach { tplName ->
            val tpl = ui.templates[tplName] ?: return@forEach
            item {
                ExpressiveNavRow(
                    title = tpl.name,
                    summary = stringResource(
                        R.string.hide_applist_template_summary,
                        tpl.apps.size,
                    ),
                    chip = stringResource(
                        if (tpl.whitelist) R.string.hide_applist_mode_whitelist
                        else R.string.hide_applist_mode_blacklist
                    ),
                    chipTone = ExpressiveTone.Accent,
                    onClick = { ui.editingTemplateName = tpl.name },
                )
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.renderPresetsTab(
    onClickMeow: () -> Unit,
    onApplyPreset: (String, Set<String>) -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onRequestReset: () -> Unit,
) {
    item {
        SectionHeader(stringResource(R.string.hide_applist_presets_backup_category))
    }
    item {
        OverviewFeatureCard(
            icon = Icons.Rounded.Layers,
            iconBg = MaterialTheme.colorScheme.tertiaryContainer,
            iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
            title = stringResource(R.string.hide_applist_meow_title),
            summary = stringResource(R.string.hide_applist_meow_summary),
            trailingIcon = null,
            onClick = onClickMeow,
        )
    }

    ExpressiveGroup(title = stringResource(R.string.hide_applist_presets_category)) {
        item {
            val rootLabel = stringResource(R.string.hide_applist_preset_root)
            val xposedLabel = stringResource(R.string.hide_applist_preset_xposed)
            ExpressiveActionRow(
                inset = false,
                actions = listOf(
                    ExpressiveAction(rootLabel, Icons.Rounded.Shield) {
                        onApplyPreset(rootLabel, HideAppListPolicy.PRESET_ROOT_APPS)
                    },
                    ExpressiveAction(xposedLabel, Icons.Rounded.Add) {
                        onApplyPreset(xposedLabel, HideAppListPolicy.PRESET_XPOSED_APPS)
                    },
                ),
            )
        }
        item {
            val detectorLabel = stringResource(R.string.hide_applist_preset_detectors)
            val shizukuLabel = stringResource(R.string.hide_applist_preset_shizuku)
            ExpressiveActionRow(
                inset = false,
                actions = listOf(
                    ExpressiveAction(detectorLabel, Icons.Rounded.Shield) {
                        onApplyPreset(detectorLabel, HideAppListPolicy.PRESET_DETECTOR_APPS)
                    },
                    ExpressiveAction(shizukuLabel, Icons.Rounded.Add) {
                        onApplyPreset(shizukuLabel, HideAppListPolicy.PRESET_SHIZUKU_APPS)
                    },
                ),
            )
        }
        item {
            val susLabel = stringResource(R.string.hide_applist_preset_sus)
            val romLabel = stringResource(R.string.hide_applist_preset_rom)
            ExpressiveActionRow(
                inset = false,
                actions = listOf(
                    ExpressiveAction(susLabel, Icons.Rounded.Shield) {
                        onApplyPreset(susLabel, HideAppListPolicy.PRESET_SUSPICIOUS_APPS)
                    },
                    ExpressiveAction(romLabel, Icons.Rounded.Add) {
                        onApplyPreset(romLabel, HideAppListPolicy.PRESET_CUSTOM_ROM_APPS)
                    },
                ),
            )
        }
    }

    ExpressiveGroup(title = stringResource(R.string.hide_applist_backup_category)) {
        item {
            ExpressiveActionRow(
                inset = false,
                actions = listOf(
                    ExpressiveAction(stringResource(R.string.hide_applist_import), Icons.Rounded.FileDownload) {
                        onImport()
                    },
                    ExpressiveAction(stringResource(R.string.hide_applist_export), Icons.Rounded.FileUpload) {
                        onExport()
                    },
                    ExpressiveAction(stringResource(R.string.hide_applist_reset_title), Icons.Rounded.History) {
                        onRequestReset()
                    },
                ),
            )
        }
    }
}
