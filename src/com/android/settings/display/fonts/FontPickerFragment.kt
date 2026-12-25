/*
 * SPDX-FileCopyrightText: 2026 Bianca Project
 * SPDX-FileCopyrightText: Evolution X
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.display.fonts

import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.internal.logging.nano.MetricsProto.MetricsEvent
import com.android.settings.R
import com.android.settings.SettingsPreferenceFragment
import com.android.settings.security.applock.ExpressiveTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FontPickerFragment : SettingsPreferenceFragment() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requireActivity().title = getString(R.string.font_picker_title)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = ComposeView(requireContext()).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            ExpressiveTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    FontPickerScreen()
                }
            }
        }
    }

    override fun getMetricsCategory(): Int = MetricsEvent.VIEW_UNKNOWN
}

@Composable
private fun FontPickerScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val installer = remember(context) { ExternalFontInstaller(context) }
    val repository = remember(context) { OnlineFontRepository(context) }

    var activeFontName by remember { mutableStateOf(installer.getInstalledFontName()) }
    var activeTypeface by remember { mutableStateOf(installer.loadInstalledTypeface()) }

    var families by remember { mutableStateOf<List<OnlineFont>>(emptyList()) }
    var savedFonts by remember { mutableStateOf<List<SavedFont>>(emptyList()) }
    var loadingCatalog by remember { mutableStateOf(true) }
    var catalogError by remember { mutableStateOf<String?>(null) }

    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(OnlineFontCategory.ALL) }
    var busy by remember { mutableStateOf(false) }

    var selectedOnlineFont by remember { mutableStateOf<OnlineFont?>(null) }
    var pendingLocalUri by remember { mutableStateOf<Uri?>(null) }
    var pendingLocalTypeface by remember { mutableStateOf<Typeface?>(null) }
    var rebootPromptFont by remember { mutableStateOf<String?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val tf = installer.loadTypefaceFromUri(uri)
            busy = false
            if (tf == null) {
                Toast.makeText(
                    context,
                    ExternalFontInstaller.errorMessage(context, ExternalFontInstaller.RESULT_UNREADABLE),
                    Toast.LENGTH_LONG
                ).show()
            } else {
                pendingLocalUri = uri
                pendingLocalTypeface = tf
            }
        }
    }

    fun refreshCatalog(forceNetwork: Boolean = false) {
        scope.launch {
            loadingCatalog = true
            catalogError = null
            savedFonts = repository.saved()
            val cached = if (!forceNetwork) repository.savedFamilies() else null
            if (!cached.isNullOrEmpty()) {
                families = cached
                loadingCatalog = false
            }
            if (forceNetwork || cached.isNullOrEmpty() || repository.familiesStale()) {
                runCatching { repository.fetchFamilies() }
                    .onSuccess { fetched ->
                        families = fetched
                        catalogError = null
                    }
                    .onFailure { err ->
                        if (families.isEmpty()) {
                            catalogError = err.message ?: context.getString(R.string.font_catalog_load_error)
                        }
                    }
                loadingCatalog = false
            }
        }
    }

    LaunchedEffect(Unit) { refreshCatalog(false) }

    val savedByFamily = remember(savedFonts) { savedFonts.associateBy { it.font.family } }

    val filteredFonts = remember(families, savedFonts, selectedCategory, query) {
        val base = when (selectedCategory) {
            OnlineFontCategory.SAVED -> savedFonts.map { it.font }
            OnlineFontCategory.ALL -> families
            else -> families.filter { it.category.equals(selectedCategory.apiName, ignoreCase = true) }
        }
        val q = query.trim()
        if (q.isEmpty()) base else base.filter { it.family.contains(q, ignoreCase = true) }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(2) }) {
            ActiveFontPreviewCard(
                activeFontName = activeFontName,
                activeTypeface = activeTypeface,
                busy = busy,
                onImportClick = {
                    filePicker.launch(arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream", "*/*"))
                },
                onResetClick = {
                    scope.launch {
                        busy = true
                        withContext(Dispatchers.IO) { installer.resetFontUpdates() }
                        activeFontName = installer.getInstalledFontName()
                        activeTypeface = null
                        busy = false
                        rebootPromptFont = context.getString(R.string.font_default_label)
                    }
                },
            )
        }

        item(span = { GridItemSpan(2) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    placeholder = { Text(stringResource(R.string.font_search_hint)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, contentDescription = null)
                            }
                        } else {
                            IconButton(onClick = { refreshCatalog(true) }) {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                            }
                        }
                    },
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OnlineFontCategory.entries.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { selectedCategory = category },
                            label = { Text(stringResource(category.labelRes)) },
                        )
                    }
                }
            }
        }

        if (loadingCatalog && families.isEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
        } else if (catalogError != null && filteredFonts.isEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(catalogError!!, style = MaterialTheme.typography.bodyMedium)
                        FilledTonalButton(onClick = { refreshCatalog(true) }) {
                            Text(stringResource(R.string.font_retry))
                        }
                    }
                }
            }
        } else if (filteredFonts.isEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.font_empty_results),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(filteredFonts, key = { it.family }) { font ->
                OnlineFontCard(
                    font = font,
                    repository = repository,
                    isSaved = savedByFamily.containsKey(font.family),
                    isActive = activeFontName?.contains(font.family.replace(" ", ""), ignoreCase = true) == true,
                    onClick = { selectedOnlineFont = font },
                )
            }
        }
    }

    // Local .ttf / .otf preview & install dialog
    val localUri = pendingLocalUri
    if (localUri != null) {
        AlertDialog(
            onDismissRequest = {
                if (!busy) {
                    pendingLocalUri = null
                    pendingLocalTypeface = null
                }
            },
            title = { Text(stringResource(R.string.font_import_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val ff = pendingLocalTypeface?.let { FontFamily(it) } ?: FontFamily.Default
                    Text(
                        text = stringResource(R.string.font_preview_headline),
                        fontFamily = ff,
                        fontSize = 22.sp,
                    )
                    Text(
                        text = stringResource(R.string.font_preview_body),
                        fontFamily = ff,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = !busy,
                    onClick = {
                        scope.launch {
                            busy = true
                            val res = installer.installFontFromUri(localUri)
                            busy = false
                            when (res) {
                                is InstallResult.Installed -> {
                                    activeFontName = installer.getInstalledFontName() ?: res.postScriptName
                                    activeTypeface = installer.loadInstalledTypeface()
                                    pendingLocalUri = null
                                    pendingLocalTypeface = null
                                    rebootPromptFont = res.postScriptName
                                }
                                is InstallResult.Failed -> {
                                    Toast.makeText(
                                        context,
                                        ExternalFontInstaller.errorMessage(context, res.code),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.font_apply))
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        pendingLocalUri = null
                        pendingLocalTypeface = null
                    },
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    // Google Font variant preview & install dialog
    val onlineFont = selectedOnlineFont
    if (onlineFont != null) {
        OnlineFontDetailDialog(
            font = onlineFont,
            repository = repository,
            savedVariants = savedByFamily[onlineFont.family]?.variants.orEmpty(),
            installer = installer,
            onDismiss = { selectedOnlineFont = null },
            onApplied = { label, updatedSaved ->
                savedFonts = updatedSaved
                activeFontName = installer.getInstalledFontName() ?: label
                activeTypeface = installer.loadInstalledTypeface()
                selectedOnlineFont = null
                rebootPromptFont = label
            },
            onDeleted = { updatedSaved ->
                savedFonts = updatedSaved
            },
        )
    }

    // Reboot prompt after applying or resetting font
    val promptFont = rebootPromptFont
    if (promptFont != null) {
        AlertDialog(
            onDismissRequest = { rebootPromptFont = null },
            title = { Text(stringResource(R.string.font_reboot_title)) },
            text = { Text(stringResource(R.string.font_reboot_message, promptFont)) },
            confirmButton = {
                Button(onClick = {
                    rebootPromptFont = null
                    ExternalFontInstaller.rebootDevice()
                }) {
                    Text(stringResource(R.string.font_reboot_now))
                }
            },
            dismissButton = {
                TextButton(onClick = { rebootPromptFont = null }) {
                    Text(stringResource(R.string.font_reboot_later))
                }
            },
        )
    }
}

@Composable
private fun ActiveFontPreviewCard(
    activeFontName: String?,
    activeTypeface: Typeface?,
    busy: Boolean,
    onImportClick: () -> Unit,
    onResetClick: () -> Unit,
) {
    val previewFamily = remember(activeTypeface) {
        activeTypeface?.let { FontFamily(it) } ?: FontFamily.Default
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = activeFontName ?: stringResource(R.string.font_default_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.font_preview_headline),
                fontFamily = previewFamily,
                fontSize = 24.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.font_preview_body),
                fontFamily = previewFamily,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onImportClick,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.font_import_file), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (activeFontName != null) {
                    OutlinedButton(
                        onClick = onResetClick,
                        enabled = !busy,
                    ) {
                        Text(stringResource(R.string.font_reset_default))
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineFontCard(
    font: OnlineFont,
    repository: OnlineFontRepository,
    isSaved: Boolean,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    var typeface by remember(font.family) { mutableStateOf(repository.cachedPreview(font)) }

    LaunchedEffect(font.family) {
        if (typeface == null) {
            typeface = repository.preview(font)
        }
    }

    val previewFamily = remember(typeface) {
        typeface?.let { FontFamily(it) } ?: FontFamily.Default
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        border = if (isActive) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = font.family,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isActive || isSaved) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    )
                }
            }
            Text(
                text = stringResource(R.string.font_sample_glyphs),
                fontFamily = previewFamily,
                fontSize = 20.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = font.category,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun OnlineFontDetailDialog(
    font: OnlineFont,
    repository: OnlineFontRepository,
    savedVariants: Set<String>,
    installer: ExternalFontInstaller,
    onDismiss: () -> Unit,
    onApplied: (String, List<SavedFont>) -> Unit,
    onDeleted: (List<SavedFont>) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedVariant by remember(font.family) { mutableStateOf(font.defaultVariant) }
    var previewTypeface by remember(font.family) { mutableStateOf(repository.cachedPreview(font)) }
    var working by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(font.family, selectedVariant) {
        val tf = repository.preview(font)
        if (tf != null) previewTypeface = tf
    }

    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text(font.family) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val ff = previewTypeface?.let { FontFamily(it) } ?: FontFamily.Default
                Text(
                    text = stringResource(R.string.font_preview_headline),
                    fontFamily = ff,
                    fontSize = 22.sp,
                )
                Text(
                    text = stringResource(R.string.font_preview_body),
                    fontFamily = ff,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    font.variants.forEach { variant ->
                        FilterChip(
                            selected = selectedVariant == variant,
                            onClick = { if (!working) selectedVariant = variant },
                            label = { Text(formatVariantLabel(variant)) },
                        )
                    }
                }
                if (working) {
                    if (progress > 0f && progress < 1f) {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !working,
                onClick = {
                    scope.launch {
                        working = true
                        progress = 0f
                        val downloaded: File? = runCatching {
                            repository.download(font, selectedVariant) { p -> progress = p }
                        }.onFailure { err ->
                            Toast.makeText(
                                context,
                                err.message ?: context.getString(R.string.font_download_failed),
                                Toast.LENGTH_LONG
                            ).show()
                        }.getOrNull()

                        if (downloaded != null) {
                            val updatedSaved = repository.save(font, selectedVariant, downloaded)
                            val res = installer.installFontFromFile(downloaded)
                            working = false
                            when (res) {
                                is InstallResult.Installed -> {
                                    onApplied("${font.family} (${formatVariantLabel(selectedVariant)})", updatedSaved)
                                }
                                is InstallResult.Failed -> {
                                    Toast.makeText(
                                        context,
                                        ExternalFontInstaller.errorMessage(context, res.code),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        } else {
                            working = false
                        }
                    }
                },
            ) {
                Text(stringResource(R.string.font_apply))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (selectedVariant in savedVariants) {
                    IconButton(
                        enabled = !working,
                        onClick = {
                            scope.launch {
                                val updated = repository.unsave(font, selectedVariant)
                                onDeleted(updated)
                            }
                        },
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                    }
                }
                TextButton(enabled = !working, onClick = onDismiss) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        },
    )
}

private fun formatVariantLabel(variant: String): String {
    val weight = variant.weight()
    val name = when (weight) {
        100 -> "Thin"
        200 -> "ExtraLight"
        300 -> "Light"
        400 -> "Regular"
        500 -> "Medium"
        600 -> "SemiBold"
        700 -> "Bold"
        800 -> "ExtraBold"
        900 -> "Black"
        else -> weight.toString()
    }
    return if (variant.isItalic()) "$name Italic" else name
}
