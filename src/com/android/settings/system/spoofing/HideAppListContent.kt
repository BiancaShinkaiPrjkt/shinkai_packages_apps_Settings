/*
 * SPDX-FileCopyrightText: 2026 Bianca Project
 * SPDX-License-Identifier: Apache-2.0
 */
@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.android.settings.system.spoofing

import android.security.hideapplist.HideAppListPolicy
import android.security.hideapplist.HideAppListPolicy.AppRule
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.android.settings.R
import com.android.settings.security.applock.AppPickerActions
import com.android.settings.security.applock.ExpressiveAction
import com.android.settings.security.applock.ExpressiveActionRow
import com.android.settings.security.applock.ExpressiveChoiceRow
import com.android.settings.security.applock.ExpressiveConfirmDialog
import com.android.settings.security.applock.ExpressiveDialog
import com.android.settings.security.applock.ExpressiveGroup
import com.android.settings.security.applock.ExpressiveNavRow
import com.android.settings.security.applock.ExpressiveRow
import com.android.settings.security.applock.ExpressiveScreen
import com.android.settings.security.applock.ExpressiveStatusChip
import com.android.settings.security.applock.ExpressiveSwitchRow
import com.android.settings.security.applock.ExpressiveTextField
import com.android.settings.security.applock.ExpressiveTone
import com.android.settingslib.spa.framework.theme.SettingsSpace

@Composable
fun HideAppListContent(
    ui: HmaUiState,
    onToggleMaster: (Boolean) -> Unit,
    onApplyPreset: (String, Set<String>) -> Unit,
    onSaveTemplate: (String?, String, Boolean, Set<String>) -> Unit,
    onDeleteTemplate: (String) -> Unit,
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

    val filteredApps = remember(ui.installedApps, ui.searchQuery, ui.showSystemApps, ui.rules) {
        val q = ui.searchQuery.trim().lowercase()
        ui.installedApps
            .asSequence()
            .filter { item ->
                val hasRule = ui.rules.containsKey(item.packageName)
                (ui.showSystemApps || !item.isSystem || hasRule) &&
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

    ExpressiveScreen {
        ExpressiveGroup(title = stringResource(R.string.hide_applist_status_category)) {
            item {
                ExpressiveSwitchRow(
                    titleText = stringResource(R.string.hide_applist_master_title),
                    summaryText = stringResource(
                        R.string.hide_applist_master_summary,
                        activeRulesCount,
                        ui.templates.size,
                    ),
                    isChecked = ui.enabled,
                    onChange = onToggleMaster,
                )
            }
            item {
                ExpressiveRow(
                    title = stringResource(R.string.hide_applist_engine_title),
                    summary = stringResource(R.string.hide_applist_engine_summary),
                    trailing = {
                        ExpressiveStatusChip(
                            text = stringResource(
                                if (ui.enabled) R.string.hide_applist_state_active
                                else R.string.hide_applist_state_inactive
                            ),
                            tone = if (ui.enabled) ExpressiveTone.Good else ExpressiveTone.Neutral,
                        )
                    },
                )
            }
        }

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

        val rootLabel = stringResource(R.string.hide_applist_preset_root)
        val xposedLabel = stringResource(R.string.hide_applist_preset_xposed)
        val detectorLabel = stringResource(R.string.hide_applist_preset_detectors)
        val shizukuLabel = stringResource(R.string.hide_applist_preset_shizuku)
        ExpressiveGroup(title = stringResource(R.string.hide_applist_presets_category)) {
            item {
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
                            ui.showResetConfirm = true
                        },
                    ),
                )
            }
        }

        ExpressiveGroup(title = stringResource(R.string.hide_applist_apps_category)) {
            item {
                Column(modifier = Modifier.padding(horizontal = SettingsSpace.small1, vertical = 6.dp)) {
                    ExpressiveTextField(
                        value = ui.searchQuery,
                        onValueChange = { ui.searchQuery = it },
                        label = stringResource(R.string.hide_applist_search_hint),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    AppPickerActions(
                        showSystemApps = ui.showSystemApps,
                        onToggleSystemApps = { ui.showSystemApps = !ui.showSystemApps },
                        onSelectAll = {},
                        onReset = { ui.searchQuery = "" },
                        inset = false,
                    )
                }
            }
            if (ui.loading) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                filteredApps.forEach { app ->
                    val rule = ui.rules[app.packageName]
                    item {
                        ExpressiveRow(
                            title = app.label,
                            summary = formatRuleSummary(app.packageName, rule),
                            leading = { AppIconView(app) },
                            trailing = {
                                if (rule != null && rule.enabled) {
                                    ExpressiveStatusChip(
                                        text = stringResource(
                                            if (rule.whitelist) R.string.hide_applist_mode_whitelist
                                            else R.string.hide_applist_mode_blacklist
                                        ),
                                        tone = ExpressiveTone.Good,
                                    )
                                }
                            },
                            onClick = { ui.editingApp = app },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppIconView(app: HmaAppItem) {
    val bmp = remember(app.packageName) {
        runCatching { app.icon?.toBitmap(72, 72)?.asImageBitmap() }.getOrNull()
    }
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = app.label,
            modifier = Modifier.size(36.dp),
        )
    } else {
        Icon(
            imageVector = Icons.Rounded.Shield,
            contentDescription = app.label,
            modifier = Modifier.size(32.dp),
        )
    }
}

@Composable
private fun formatRuleSummary(pkg: String, rule: AppRule?): String {
    if (rule == null || !rule.enabled) return pkg
    val tags = mutableListOf<String>()
    if (rule.templates.isNotEmpty()) tags.add("${rule.templates.size} tpl")
    if (rule.extraApps.isNotEmpty()) tags.add("+${rule.extraApps.size} apps")
    if (rule.enforceDataIsolation) tags.add(stringResource(R.string.hide_applist_tag_isolated))
    if (rule.hideDevSettings) tags.add(stringResource(R.string.hide_applist_tag_dev))
    if (rule.hideAccessibility) tags.add(stringResource(R.string.hide_applist_tag_a11y))
    if (rule.hideIme) tags.add(stringResource(R.string.hide_applist_tag_ime))
    return if (tags.isEmpty()) pkg else "$pkg · ${tags.joinToString(" · ")}"
}

@Composable
private fun TemplateEditorDialog(
    initialName: String,
    initialWhitelist: Boolean,
    initialApps: Set<String>,
    installedApps: List<HmaAppItem>,
    onSave: (String, Boolean, Set<String>) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var whitelist by remember { mutableStateOf(initialWhitelist) }
    var selected by remember { mutableStateOf(initialApps) }
    var search by remember { mutableStateOf("") }

    val visibleApps = remember(installedApps, search) {
        val q = search.trim().lowercase()
        installedApps.filter {
            q.isEmpty() || it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    ExpressiveDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (initialName.isEmpty()) R.string.hide_applist_create_template
                    else R.string.hide_applist_edit_template
                )
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                ExpressiveTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = stringResource(R.string.hide_applist_template_name),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.hide_applist_mode_whitelist))
                    Switch(checked = whitelist, onCheckedChange = { whitelist = it })
                }
                Spacer(Modifier.height(8.dp))
                ExpressiveTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = stringResource(R.string.hide_applist_search_hint),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
                    items(visibleApps, key = { it.packageName }) { item ->
                        val checked = selected.contains(item.packageName)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { on ->
                                    selected = if (on) selected + item.packageName else selected - item.packageName
                                },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    item.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.trim().isNotEmpty(),
                onClick = { onSave(name.trim(), whitelist, selected) },
            ) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = null)
                        Spacer(Modifier.size(4.dp))
                        Text(stringResource(R.string.hide_applist_delete))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        },
    )
}

@Composable
private fun AppRuleEditorDialog(
    app: HmaAppItem,
    initialRule: AppRule?,
    templates: Map<String, HideAppListPolicy.Template>,
    installedApps: List<HmaAppItem>,
    onSave: (AppRule, Boolean) -> Unit,
    onRemove: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var enabled by remember { mutableStateOf(initialRule?.enabled ?: true) }
    var whitelist by remember { mutableStateOf(initialRule?.whitelist ?: false) }
    var excludeSystem by remember { mutableStateOf(initialRule?.excludeSystemApps ?: true) }
    var isolateData by remember { mutableStateOf(initialRule?.enforceDataIsolation ?: false) }
    var hideDev by remember { mutableStateOf(initialRule?.hideDevSettings ?: false) }
    var hideA11y by remember { mutableStateOf(initialRule?.hideAccessibility ?: false) }
    var hideIme by remember { mutableStateOf(initialRule?.hideIme ?: false) }
    var selectedTpls by remember { mutableStateOf(initialRule?.templates ?: emptySet()) }
    var extraApps by remember { mutableStateOf(initialRule?.extraApps ?: emptySet()) }
    var showExtraPicker by remember { mutableStateOf(false) }

    if (showExtraPicker) {
        ExtraAppsPickerDialog(
            initialSelected = extraApps,
            installedApps = installedApps.filter { it.packageName != app.packageName },
            onConfirm = {
                extraApps = it
                showExtraPicker = false
            },
            onDismiss = { showExtraPicker = false },
        )
    }

    ExpressiveDialog(
        onDismissRequest = onDismiss,
        title = { Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                item {
                    DialogToggleRow(stringResource(R.string.hide_applist_enable_rule), enabled) {
                        enabled = it
                    }
                    ExpressiveChoiceRow(
                        title = stringResource(R.string.hide_applist_mode_blacklist),
                        selected = !whitelist,
                        onClick = { whitelist = false },
                    )
                    ExpressiveChoiceRow(
                        title = stringResource(R.string.hide_applist_mode_whitelist),
                        selected = whitelist,
                        onClick = { whitelist = true },
                    )
                    if (whitelist) {
                        DialogToggleRow(
                            stringResource(R.string.hide_applist_exclude_system),
                            excludeSystem,
                        ) { excludeSystem = it }
                    }
                    DialogToggleRow(stringResource(R.string.hide_applist_isolate_data), isolateData) {
                        isolateData = it
                    }
                    DialogToggleRow(stringResource(R.string.hide_applist_hide_dev), hideDev) {
                        hideDev = it
                    }
                    DialogToggleRow(stringResource(R.string.hide_applist_hide_a11y), hideA11y) {
                        hideA11y = it
                    }
                    DialogToggleRow(stringResource(R.string.hide_applist_hide_ime), hideIme) {
                        hideIme = it
                    }
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = { showExtraPicker = true }) {
                        Text(stringResource(R.string.hide_applist_pick_extra_apps, extraApps.size))
                    }
                }
                if (templates.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.hide_applist_templates_category),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    items(templates.keys.sorted()) { tplName ->
                        val checked = selectedTpls.contains(tplName)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { on ->
                                    selectedTpls = if (on) selectedTpls + tplName else selectedTpls - tplName
                                },
                            )
                            Text(tplName)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        AppRule(
                            enabled, whitelist, excludeSystem, isolateData,
                            hideDev, hideA11y, hideIme,
                            selectedTpls, extraApps, emptySet(),
                        ),
                        true,
                    )
                },
            ) {
                Text(stringResource(R.string.hide_applist_save_apply))
            }
        },
        dismissButton = {
            Row {
                if (onRemove != null) {
                    TextButton(onClick = onRemove) {
                        Text(stringResource(R.string.hide_applist_delete))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        },
    )
}

@Composable
private fun DialogToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ExtraAppsPickerDialog(
    initialSelected: Set<String>,
    installedApps: List<HmaAppItem>,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember { mutableStateOf(initialSelected) }
    var search by remember { mutableStateOf("") }
    val visible = remember(installedApps, search) {
        val q = search.trim().lowercase()
        installedApps.filter {
            q.isEmpty() || it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }
    ExpressiveDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.hide_applist_extra_apps_title)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                ExpressiveTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = stringResource(R.string.hide_applist_search_hint),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
                    items(visible, key = { it.packageName }) { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = selected.contains(item.packageName),
                                onCheckedChange = { on ->
                                    selected = if (on) selected + item.packageName else selected - item.packageName
                                },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    item.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected) }) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}
