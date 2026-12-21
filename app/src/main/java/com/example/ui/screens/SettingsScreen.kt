package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Preview
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppLanguage
import com.example.data.AsrMethodOption
import com.example.data.CalcMethodOption
import com.example.ui.MainUiState

@Composable
fun SettingsScreen(
    state: MainUiState,
    onSelectCalcMethod: (CalcMethodOption) -> Unit,
    onSelectAsrMethod: (AsrMethodOption) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onOpenTheme: () -> Unit,
    onRefreshLocation: () -> Unit,
    onSaveManualLocation: (Double, Double) -> Unit,
    onOpenSetup: () -> Unit,
    onPreviewOverlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showCalcDialog by remember { mutableStateOf(false) }
    var showAsrDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showManualLocationDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }

        // Prayer calculation group
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    SettingsRow(
                        icon = Icons.Outlined.Calculate,
                        title = stringResource(R.string.settings_calculation_title),
                        subtitle = stringResource(state.settings.calcMethod.labelRes),
                        testTag = "settings_calc_method_row",
                        onClick = { showCalcDialog = true },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    SettingsRow(
                        icon = Icons.Outlined.Schedule,
                        title = stringResource(R.string.settings_asr_title),
                        subtitle = stringResource(state.settings.asrMethod.labelRes),
                        testTag = "settings_asr_method_row",
                        onClick = { showAsrDialog = true },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    SettingsRow(
                        icon = Icons.Outlined.Language,
                        title = stringResource(R.string.settings_language_title),
                        subtitle = if (state.settings.language == AppLanguage.SYSTEM) {
                            stringResource(R.string.language_system)
                        } else {
                            state.settings.language.nativeLabel
                        },
                        testTag = "settings_language_row",
                        onClick = { showLanguageDialog = true },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    SettingsRow(
                        icon = Icons.Outlined.Palette,
                        title = stringResource(R.string.settings_theme_title),
                        subtitle = stringResource(state.settings.theme.labelRes),
                        testTag = "settings_theme_row",
                        onClick = onOpenTheme,
                    )
                }
            }
        }

        // Location group
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !state.isRefreshingLocation) { onRefreshLocation() }
                            .padding(16.dp)
                            .testTag("settings_refresh_gps_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MyLocation,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.status_refresh_location),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val lat = state.settings.latitude
                            val lng = state.settings.longitude
                            Text(
                                text = if (lat != null && lng != null) {
                                    stringResource(R.string.settings_coordinates, lat, lng)
                                } else {
                                    stringResource(R.string.status_location_needed)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(R.string.settings_timezone, state.timeZoneId),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (state.isRefreshingLocation) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    SettingsRow(
                        icon = Icons.Outlined.LocationOn,
                        title = stringResource(R.string.settings_manual_location),
                        subtitle = null,
                        testTag = "settings_manual_location_row",
                        onClick = { showManualLocationDialog = true },
                    )
                }
            }
        }

        // Protection & Overlay group
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    SettingsRow(
                        icon = Icons.Outlined.Security,
                        title = stringResource(R.string.settings_rerun_setup),
                        subtitle = if (state.permissions.coreGranted) {
                            stringResource(R.string.setup_granted)
                        } else {
                            stringResource(R.string.status_setup_incomplete)
                        },
                        testTag = "settings_open_setup_row",
                        onClick = onOpenSetup,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    SettingsRow(
                        icon = Icons.Outlined.Preview,
                        title = stringResource(R.string.settings_preview_overlay),
                        subtitle = stringResource(R.string.settings_preview_overlay_desc),
                        testTag = "settings_preview_overlay_row",
                        onClick = onPreviewOverlay,
                    )
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.no_sound_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showCalcDialog) {
        AlertDialog(
            onDismissRequest = { showCalcDialog = false },
            title = { Text(stringResource(R.string.settings_calculation_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    CalcMethodOption.entries.forEach { method ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectCalcMethod(method)
                                    showCalcDialog = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = state.settings.calcMethod == method,
                                onClick = {
                                    onSelectCalcMethod(method)
                                    showCalcDialog = false
                                },
                            )
                            Text(
                                text = stringResource(method.labelRes),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCalcDialog = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    if (showAsrDialog) {
        AlertDialog(
            onDismissRequest = { showAsrDialog = false },
            title = { Text(stringResource(R.string.settings_asr_title)) },
            text = {
                Column {
                    AsrMethodOption.entries.forEach { method ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectAsrMethod(method)
                                    showAsrDialog = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = state.settings.asrMethod == method,
                                onClick = {
                                    onSelectAsrMethod(method)
                                    showAsrDialog = false
                                },
                            )
                            Text(
                                text = stringResource(method.labelRes),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAsrDialog = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(stringResource(R.string.settings_language_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    AppLanguage.entries.forEach { language ->
                        val label = if (language == AppLanguage.SYSTEM) {
                            stringResource(R.string.language_system)
                        } else {
                            language.nativeLabel
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectLanguage(language)
                                    showLanguageDialog = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = state.settings.language == language,
                                onClick = {
                                    onSelectLanguage(language)
                                    showLanguageDialog = false
                                },
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    if (showManualLocationDialog) {
        var latText by remember { mutableStateOf(state.settings.latitude?.toString().orEmpty()) }
        var lngText by remember { mutableStateOf(state.settings.longitude?.toString().orEmpty()) }
        var error by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showManualLocationDialog = false },
            title = { Text(stringResource(R.string.settings_manual_location)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it; error = false },
                        label = { Text(stringResource(R.string.settings_latitude)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = lngText,
                        onValueChange = { lngText = it; error = false },
                        label = { Text(stringResource(R.string.settings_longitude)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (error) {
                        Text(
                            text = stringResource(R.string.error_invalid_coords),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val lat = latText.trim().replace(',', '.').toDoubleOrNull()
                        val lng = lngText.trim().replace(',', '.').toDoubleOrNull()
                        if (lat != null && lng != null && lat in -90.0..90.0 && lng in -180.0..180.0) {
                            onSaveManualLocation(lat, lng)
                            showManualLocationDialog = false
                        } else {
                            error = true
                        }
                    }
                ) {
                    Text(stringResource(R.string.settings_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualLocationDialog = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}
