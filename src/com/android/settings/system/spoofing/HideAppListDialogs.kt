/*
 * SPDX-FileCopyrightText: 2026 Bianca Project
 * SPDX-License-Identifier: Apache-2.0
 */
@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.android.settings.system.spoofing

import android.security.hideapplist.HideAppListPolicy
import android.security.hideapplist.HideAppListPolicy.AppRule
import android.security.hideapplist.HideAppListPolicy.Template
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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.settings.R
import com.android.settings.security.applock.ExpressiveChoiceRow
import com.android.settings.security.applock.ExpressiveDialog
import com.android.settings.security.applock.ExpressiveTextField

@Composable
internal fun TemplateEditorDialog(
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
    var query by remember { mutableStateOf("") }

    val filtered = remember(installedApps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) installedApps
        else installedApps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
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
                    placeholder = stringResource(R.string.hide_applist_template_name),
                )
                Spacer(Modifier.height(8.dp))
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
                Spacer(Modifier.height(8.dp))
                ExpressiveTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(R.string.hide_applist_search_hint),
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
                    items(filtered, key = { it.packageName }) { item ->
                        val checked = selected.contains(item.packageName)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { on ->
                                    selected = if (on) selected + item.packageName
                                    else selected - item.packageName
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
internal fun AppRuleEditorDialog(
    app: HmaAppItem,
    initialRule: AppRule?,
    templates: Map<String, Template>,
    installedApps: List<HmaAppItem>,
    onSave: (AppRule, Boolean) -> Unit,
    onRemove: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var enabled by remember { mutableStateOf(initialRule?.enabled ?: true) }
    var whitelist by remember { mutableStateOf(initialRule?.whitelist ?: false) }
    var excludeSystem by remember { mutableStateOf(initialRule?.excludeSystemApps ?: true) }
    var isolateData by remember { mutableStateOf(initialRule?.enforceDataIsolation ?: false) }
    var excludeVold by remember { mutableStateOf(initialRule?.excludeVoldIsolation ?: false) }
    var invertLaunch by remember {
        mutableStateOf(initialRule?.invertActivityLaunchProtection ?: false)
    }
    var hideInstallSrc by remember { mutableStateOf(initialRule?.hideInstallationSource ?: false) }
    var hideDev by remember { mutableStateOf(initialRule?.hideDevSettings ?: false) }
    var hideA11y by remember { mutableStateOf(initialRule?.hideAccessibility ?: false) }
    var hideIme by remember { mutableStateOf(initialRule?.hideIme ?: false) }
    var selectedTpls by remember { mutableStateOf(initialRule?.templates ?: emptySet()) }
    var selectedPresets by remember { mutableStateOf(initialRule?.applyPresets ?: emptySet()) }
    var extraApps by remember { mutableStateOf(initialRule?.extraApps ?: emptySet()) }
    var extraOppositeApps by remember {
        mutableStateOf(initialRule?.extraOppositeApps ?: emptySet())
    }
    var showExtraPicker by remember { mutableStateOf(false) }
    var showOppositePicker by remember { mutableStateOf(false) }

    if (showExtraPicker) {
        ExtraAppsPickerDialog(
            title = stringResource(R.string.hide_applist_extra_apps_title),
            initialSelected = extraApps,
            installedApps = installedApps.filter { it.packageName != app.packageName },
            onConfirm = {
                extraApps = it
                showExtraPicker = false
            },
            onDismiss = { showExtraPicker = false },
        )
    }

    if (showOppositePicker) {
        ExtraAppsPickerDialog(
            title = stringResource(R.string.hide_applist_opposite_apps_title),
            initialSelected = extraOppositeApps,
            installedApps = installedApps.filter { it.packageName != app.packageName },
            onConfirm = {
                extraOppositeApps = it
                showOppositePicker = false
            },
            onDismiss = { showOppositePicker = false },
        )
    }

    ExpressiveDialog(
        onDismissRequest = onDismiss,
        title = { Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp)) {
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
                    DialogToggleRow(
                        stringResource(R.string.hide_applist_isolate_data),
                        isolateData,
                    ) { isolateData = it }
                    DialogToggleRow(
                        stringResource(R.string.hide_applist_exclude_vold),
                        excludeVold,
                    ) { excludeVold = it }
                    DialogToggleRow(
                        stringResource(R.string.hide_applist_invert_launch),
                        invertLaunch,
                    ) { invertLaunch = it }
                    DialogToggleRow(
                        stringResource(R.string.hide_applist_hide_install_src),
                        hideInstallSrc,
                    ) { hideInstallSrc = it }
                    DialogToggleRow(
                        stringResource(R.string.hide_applist_hide_dev),
                        hideDev,
                    ) { hideDev = it }
                    DialogToggleRow(
                        stringResource(R.string.hide_applist_hide_a11y),
                        hideA11y,
                    ) { hideA11y = it }
                    DialogToggleRow(
                        stringResource(R.string.hide_applist_hide_ime),
                        hideIme,
                    ) { hideIme = it }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.hide_applist_templates_category),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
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
                                selectedTpls = if (on) selectedTpls + tplName
                                else selectedTpls - tplName
                            },
                        )
                        Text(tplName, modifier = Modifier.weight(1f))
                    }
                }
                item {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.hide_applist_apply_presets_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                items(presetOptions()) { (presetId, labelRes) ->
                    val checked = selectedPresets.contains(presetId)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { on ->
                                selectedPresets = if (on) selectedPresets + presetId
                                else selectedPresets - presetId
                            },
                        )
                        Text(stringResource(labelRes), modifier = Modifier.weight(1f))
                    }
                }
                item {
                    TextButton(onClick = { showExtraPicker = true }) {
                        Text(stringResource(R.string.hide_applist_pick_extra_apps, extraApps.size))
                    }
                    TextButton(onClick = { showOppositePicker = true }) {
                        Text(
                            stringResource(
                                R.string.hide_applist_pick_opposite_apps,
                                extraOppositeApps.size,
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val rule = HideAppListPolicy.resolveRule(
                        AppRule(
                            enabled,
                            whitelist,
                            excludeSystem,
                            isolateData,
                            excludeVold,
                            invertLaunch,
                            hideInstallSrc,
                            hideInstallSrc,
                            false,
                            hideDev,
                            hideA11y,
                            hideIme,
                            selectedTpls,
                            selectedPresets,
                            extraApps,
                            extraOppositeApps,
                            emptySet(),
                        ),
                        templates,
                    )
                    onSave(rule, true)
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
internal fun DefaultConfigEditorDialog(
    initialRule: AppRule?,
    templates: Map<String, Template>,
    onSave: (AppRule?) -> Unit,
    onDismiss: () -> Unit,
) {
    var enabled by remember { mutableStateOf(initialRule != null) }
    var whitelist by remember { mutableStateOf(initialRule?.whitelist ?: false) }
    var excludeSystem by remember { mutableStateOf(initialRule?.excludeSystemApps ?: true) }
    var hideInstallSrc by remember { mutableStateOf(initialRule?.hideInstallationSource ?: true) }
    var hideDev by remember { mutableStateOf(initialRule?.hideDevSettings ?: true) }
    var hideA11y by remember { mutableStateOf(initialRule?.hideAccessibility ?: true) }
    var hideIme by remember { mutableStateOf(initialRule?.hideIme ?: true) }
    var selectedTpls by remember { mutableStateOf(initialRule?.templates ?: emptySet()) }
    var selectedPresets by remember {
        mutableStateOf(
            initialRule?.applyPresets ?: setOf(
                HideAppListPolicy.PRESET_ID_ROOT,
                HideAppListPolicy.PRESET_ID_XPOSED,
                HideAppListPolicy.PRESET_ID_DETECTORS,
            )
        )
    }

    ExpressiveDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.hide_applist_default_config_title)) },
        text = {
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                item {
                    DialogToggleRow(
                        stringResource(R.string.hide_applist_enable_default_config),
                        enabled,
                    ) { enabled = it }
                    if (enabled) {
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
                        DialogToggleRow(
                            stringResource(R.string.hide_applist_hide_install_src),
                            hideInstallSrc,
                        ) { hideInstallSrc = it }
                        DialogToggleRow(
                            stringResource(R.string.hide_applist_hide_dev),
                            hideDev,
                        ) { hideDev = it }
                        DialogToggleRow(
                            stringResource(R.string.hide_applist_hide_a11y),
                            hideA11y,
                        ) { hideA11y = it }
                        DialogToggleRow(
                            stringResource(R.string.hide_applist_hide_ime),
                            hideIme,
                        ) { hideIme = it }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.hide_applist_templates_category),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (enabled) {
                    items(templates.keys.sorted()) { tplName ->
                        val checked = selectedTpls.contains(tplName)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { on ->
                                    selectedTpls = if (on) selectedTpls + tplName
                                    else selectedTpls - tplName
                                },
                            )
                            Text(tplName, modifier = Modifier.weight(1f))
                        }
                    }
                    item {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.hide_applist_apply_presets_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    items(presetOptions()) { (presetId, labelRes) ->
                        val checked = selectedPresets.contains(presetId)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { on ->
                                    selectedPresets = if (on) selectedPresets + presetId
                                    else selectedPresets - presetId
                                },
                            )
                            Text(stringResource(labelRes), modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (!enabled) {
                        onSave(null)
                    } else {
                        onSave(
                            AppRule(
                                true,
                                whitelist,
                                excludeSystem,
                                false,
                                false,
                                false,
                                hideInstallSrc,
                                hideInstallSrc,
                                false,
                                hideDev,
                                hideA11y,
                                hideIme,
                                selectedTpls,
                                selectedPresets,
                                emptySet(),
                                emptySet(),
                                emptySet(),
                            )
                        )
                    }
                },
            ) {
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

@Composable
private fun ExtraAppsPickerDialog(
    title: String,
    initialSelected: Set<String>,
    installedApps: List<HmaAppItem>,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember { mutableStateOf(initialSelected) }
    var query by remember { mutableStateOf("") }
    val filtered = remember(installedApps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) installedApps
        else installedApps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    ExpressiveDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                ExpressiveTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(R.string.hide_applist_search_hint),
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    items(filtered, key = { it.packageName }) { item ->
                        val checked = selected.contains(item.packageName)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { on ->
                                    selected = if (on) selected + item.packageName
                                    else selected - item.packageName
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

@Composable
private fun DialogToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun presetOptions(): List<Pair<String, Int>> = listOf(
    HideAppListPolicy.PRESET_ID_ROOT to R.string.hide_applist_preset_root,
    HideAppListPolicy.PRESET_ID_XPOSED to R.string.hide_applist_preset_xposed,
    HideAppListPolicy.PRESET_ID_DETECTORS to R.string.hide_applist_preset_detectors,
    HideAppListPolicy.PRESET_ID_SHIZUKU to R.string.hide_applist_preset_shizuku,
    HideAppListPolicy.PRESET_ID_SUSPICIOUS to R.string.hide_applist_preset_sus,
    HideAppListPolicy.PRESET_ID_CUSTOM_ROM to R.string.hide_applist_preset_rom,
)
