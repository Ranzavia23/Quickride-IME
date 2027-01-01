package com.quickride.ime.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quickride.ime.data.ImePreferences
import com.quickride.ime.data.KeyboardThemeMode
import com.quickride.ime.data.QuickRideRepository
import com.quickride.ime.data.QuickTemplate
import com.quickride.ime.ime.ImeActivationStatus
import com.quickride.ime.ui.theme.LocalQuickRideColors

@Composable
fun QuickRideScreen(
    uiState: QuickRideUiState,
    onOpenImeSettings: () -> Unit,
    onShowImePicker: () -> Unit,
    onAddTemplate: (label: String, message: String) -> Boolean,
    onUpdateTemplate: (id: String, label: String, message: String) -> Boolean,
    onDeleteTemplate: (id: String) -> Unit,
    onMoveTemplateUp: (id: String) -> Unit,
    onMoveTemplateDown: (id: String) -> Unit,
    onRestoreDefaults: () -> Unit,
    onAutoSendChange: (Boolean) -> Unit,
    onAutoSwitchChange: (Boolean) -> Unit,
    onHapticFeedbackChange: (Boolean) -> Unit,
    onThemeModeChange: (KeyboardThemeMode) -> Unit,
    onRetryLoad: () -> Unit,
    onDismissError: () -> Unit,
) {
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var editingTemplateId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var testInputText by rememberSaveable { mutableStateOf("") }
    var lastTestSentMessage by rememberSaveable { mutableStateOf<String?>(null) }

    val editingTemplate = editingTemplateId?.let { id ->
        uiState.templates.firstOrNull { it.id == id }
    }
    val deletingTemplate = pendingDeleteId?.let { id ->
        uiState.templates.firstOrNull { it.id == id }
    }

    val semanticColors = LocalQuickRideColors.current

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
            ) {
                item(key = "masthead") {
                    EditorialMasthead()
                    Spacer(modifier = Modifier.height(20.dp))
                }

                if (uiState.errorMessage != null) {
                    item(key = "error_banner") {
                        ErrorBanner(
                            message = uiState.errorMessage,
                            onRetry = onRetryLoad,
                            onDismiss = onDismissError,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }

                if (uiState.isLoading) {
                    item(key = "loading_state") {
                        LoadingPanel()
                    }
                } else {
                    item(key = "activation_card") {
                        ActivationStatusPanel(
                            status = uiState.status,
                            onOpenImeSettings = onOpenImeSettings,
                            onShowImePicker = onShowImePicker,
                        )
                        Spacer(modifier = Modifier.height(32.dp))
                    }

                    item(key = "templates_header") {
                        TemplatesSectionHeader(
                            templateCount = uiState.templates.size,
                            onAddClick = { showAddDialog = true },
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(
                            thickness = 1.5.dp,
                            color = semanticColors.strongRule,
                        )
                    }

                    if (uiState.templates.isEmpty()) {
                        item(key = "templates_empty") {
                            EmptyTemplatesPanel(
                                onAddClick = { showAddDialog = true },
                                onRestoreDefaults = onRestoreDefaults,
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = uiState.templates,
                            key = { _, template -> template.id },
                        ) { index, template ->
                            if (index > 0 && index % QuickRideRepository.TEMPLATES_PER_PAGE == 0) {
                                PageBreakMarker(
                                    pageNumber = (index / QuickRideRepository.TEMPLATES_PER_PAGE) + 1,
                                )
                            }
                            TemplateEditorialRow(
                                index = index,
                                totalCount = uiState.templates.size,
                                template = template,
                                onMoveUp = { onMoveTemplateUp(template.id) },
                                onMoveDown = { onMoveTemplateDown(template.id) },
                                onEdit = { editingTemplateId = template.id },
                                onDelete = { pendingDeleteId = template.id },
                            )
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = semanticColors.subtleRule,
                            )
                        }
                    }

                    item(key = "behavior_section") {
                        Spacer(modifier = Modifier.height(32.dp))
                        BehaviorSettingsSection(
                            preferences = uiState.preferences,
                            onAutoSendChange = onAutoSendChange,
                            onAutoSwitchChange = onAutoSwitchChange,
                            onHapticFeedbackChange = onHapticFeedbackChange,
                            onThemeModeChange = onThemeModeChange,
                        )
                    }

                    item(key = "keyboard_sandbox") {
                        Spacer(modifier = Modifier.height(32.dp))
                        KeyboardTestSection(
                            inputText = testInputText,
                            lastSentMessage = lastTestSentMessage,
                            onInputChange = { testInputText = it },
                            onSendTriggered = {
                                val trimmed = testInputText.trim()
                                if (trimmed.isNotEmpty()) {
                                    lastTestSentMessage = trimmed
                                    testInputText = ""
                                }
                            },
                            onClearResult = {
                                testInputText = ""
                                lastTestSentMessage = null
                            },
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        TemplateEditorDialog(
            title = "Tambah Template",
            confirmLabel = "Simpan Template",
            initialLabel = "",
            initialMessage = "",
            onDismiss = { showAddDialog = false },
            onConfirm = { label, message ->
                if (onAddTemplate(label, message)) {
                    showAddDialog = false
                }
            },
        )
    }

    if (editingTemplate != null) {
        TemplateEditorDialog(
            title = "Ubah Template",
            confirmLabel = "Simpan Perubahan",
            initialLabel = editingTemplate.label,
            initialMessage = editingTemplate.message,
            onDismiss = { editingTemplateId = null },
            onConfirm = { label, message ->
                if (onUpdateTemplate(editingTemplate.id, label, message)) {
                    editingTemplateId = null
                }
            },
        )
    }

    if (deletingTemplate != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = {
                Text(
                    text = "Hapus Template",
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(
                    text = "Template \"${deletingTemplate.label}\" akan dihapus dari keyboard.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTemplate(deletingTemplate.id)
                        pendingDeleteId = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteId = null },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text("Batal")
                }
            },
        )
    }
}

@Composable
private fun EditorialMasthead() {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "QuickRide IME",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Keyboard balasan cepat satu ketuk untuk driver, berjalan lokal tanpa koneksi internet.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LoadingPanel() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(22.dp),
            strokeWidth = 2.5.dp,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = "Memuat template dan pengaturan keyboard...",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun ErrorBanner(
    message: String,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val semanticColors = LocalQuickRideColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = semanticColors.statusInactiveContainer,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = semanticColors.statusInactiveContent,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onRetry,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, semanticColors.statusInactiveContent),
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                ) {
                    Text(
                        text = "Muat Ulang",
                        color = semanticColors.statusInactiveContent,
                    )
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                ) {
                    Text(
                        text = "Tutup",
                        color = semanticColors.statusInactiveContent,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivationStatusPanel(
    status: ImeActivationStatus,
    onOpenImeSettings: () -> Unit,
    onShowImePicker: () -> Unit,
) {
    val semanticColors = LocalQuickRideColors.current

    val (badgeText, description, badgeBg, badgeFg) = when {
        status.isEnabled && status.isSelected -> Quad(
            "Aktif dan Terpilih",
            "QuickRide IME siap dipakai di aplikasi chat pelanggan.",
            semanticColors.statusActiveContainer,
            semanticColors.statusActiveContent,
        )
        status.isEnabled -> Quad(
            "Aktif, Belum Dipilih",
            "Keyboard sudah diizinkan di sistem. Ketuk Pilih Keyboard untuk mulai memakai.",
            semanticColors.statusWarningContainer,
            semanticColors.statusWarningContent,
        )
        else -> Quad(
            "Belum Diaktifkan",
            "Aktifkan QuickRide IME di setelan sistem Android, lalu pilih sebagai keyboard aktif.",
            semanticColors.statusInactiveContainer,
            semanticColors.statusInactiveContent,
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.5.dp, semanticColors.strongRule),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Status Aktivasi",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(badgeBg)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(badgeFg, RoundedCornerShape(2.dp)),
                        )
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelMedium,
                            color = badgeFg,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!status.isEnabled) {
                    Button(
                        onClick = onOpenImeSettings,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 50.dp),
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = "Aktifkan Keyboard",
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = onShowImePicker,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 50.dp),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.5.dp, semanticColors.controlBorder),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = "Pilih Keyboard",
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onOpenImeSettings,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 50.dp),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.5.dp, semanticColors.controlBorder),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = "Aktifkan Keyboard",
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Button(
                        onClick = onShowImePicker,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 50.dp),
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = "Pilih Keyboard",
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplatesSectionHeader(
    templateCount: Int,
    onAddClick: () -> Unit,
) {
    val pageCount = QuickRideRepository.pageCount(templateCount)
    val countSummary = if (pageCount > 1) {
        "$templateCount template, dibagi ke $pageCount halaman"
    } else {
        "$templateCount template, tampil langsung tanpa scroll"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Template Pesan",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = countSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Button(
            onClick = onAddClick,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Text("Tambah")
        }
    }
}

@Composable
private fun PageBreakMarker(pageNumber: Int) {
    val semanticColors = LocalQuickRideColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(semanticColors.mutedSurface)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Halaman $pageNumber di keyboard",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun TemplateEditorialRow(
    index: Int,
    totalCount: Int,
    template: QuickTemplate,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val semanticColors = LocalQuickRideColors.current
    val numberLabel = (index + 1).toString().padStart(2, '0')

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                text = numberLabel,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(34.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = template.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = template.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 34.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompactActionButton(
                label = "Naik",
                enabled = index > 0,
                borderColor = semanticColors.controlBorder,
                textColor = MaterialTheme.colorScheme.onBackground,
                onClick = onMoveUp,
                modifier = Modifier.weight(1f),
            )
            CompactActionButton(
                label = "Turun",
                enabled = index < totalCount - 1,
                borderColor = semanticColors.controlBorder,
                textColor = MaterialTheme.colorScheme.onBackground,
                onClick = onMoveDown,
                modifier = Modifier.weight(1f),
            )
            CompactActionButton(
                label = "Ubah",
                enabled = true,
                borderColor = semanticColors.controlBorder,
                textColor = MaterialTheme.colorScheme.onBackground,
                onClick = onEdit,
                modifier = Modifier.weight(1f),
            )
            CompactActionButton(
                label = "Hapus",
                enabled = true,
                borderColor = MaterialTheme.colorScheme.error,
                textColor = MaterialTheme.colorScheme.error,
                onClick = onDelete,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CompactActionButton(
    label: String,
    enabled: Boolean,
    borderColor: Color,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalQuickRideColors.current
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.defaultMinSize(minHeight = 44.dp),
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) borderColor else semanticColors.subtleRule,
        ),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) textColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EmptyTemplatesPanel(
    onAddClick: () -> Unit,
    onRestoreDefaults: () -> Unit,
) {
    val semanticColors = LocalQuickRideColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
    ) {
        Text(
            text = "Daftar template kosong.",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Keyboard tidak menampilkan tombol pesan cepat sampai minimal satu template ditambahkan.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onAddClick,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text("Tambah Template")
            }
            OutlinedButton(
                onClick = onRestoreDefaults,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.5.dp, semanticColors.controlBorder),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text(
                    text = "Pulihkan Bawaan",
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
    }
}

@Composable
private fun BehaviorSettingsSection(
    preferences: ImePreferences,
    onAutoSendChange: (Boolean) -> Unit,
    onAutoSwitchChange: (Boolean) -> Unit,
    onHapticFeedbackChange: (Boolean) -> Unit,
    onThemeModeChange: (KeyboardThemeMode) -> Unit,
) {
    val semanticColors = LocalQuickRideColors.current

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Perilaku Keyboard",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(thickness = 1.5.dp, color = semanticColors.strongRule)

        PreferenceToggleRow(
            title = "Auto-Send",
            description = "Langsung mengirim pesan pada aplikasi chat yang mendukung aksi kirim keyboard.",
            checked = preferences.autoSend,
            onCheckedChange = onAutoSendChange,
        )
        HorizontalDivider(thickness = 1.dp, color = semanticColors.subtleRule)

        PreferenceToggleRow(
            title = "Auto-Switch ke QWERTY setelah kirim",
            description = "Berpindah ke mode QWERTY internal sekitar 150 md setelah pesan template diketuk.",
            checked = preferences.autoSwitchToQwerty,
            onCheckedChange = onAutoSwitchChange,
        )
        HorizontalDivider(thickness = 1.dp, color = semanticColors.subtleRule)

        PreferenceToggleRow(
            title = "Getaran Tombol (Haptic Feedback)",
            description = "Aktifkan getaran ringan saat mengetuk tombol keyboard.",
            checked = preferences.hapticFeedbackEnabled,
            onCheckedChange = onHapticFeedbackChange,
        )
        HorizontalDivider(thickness = 1.dp, color = semanticColors.subtleRule)

        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "Tema Keyboard",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Perubahan tema langsung aktif saat keyboard dibuka kembali.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            KeyboardThemeOptionTile(
                title = "High-Contrast Dark",
                subtitle = "Bawaan untuk minim silau",
                selected = preferences.themeMode == KeyboardThemeMode.HIGH_CONTRAST_DARK,
                previewBg = Color(0xFF0A0B0D),
                previewKeyBg = Color(0xFF1A1D22),
                previewKeyBorder = Color(0xFF6B7486),
                previewKeyText = Color(0xFFFFFFFF),
                previewSendBg = Color(0xFF4ADE80),
                previewSendText = Color(0xFF071F14),
                onClick = { onThemeModeChange(KeyboardThemeMode.HIGH_CONTRAST_DARK) },
                modifier = Modifier.weight(1f),
            )
            KeyboardThemeOptionTile(
                title = "High-Contrast Light",
                subtitle = "Khusus terik matahari siang",
                selected = preferences.themeMode == KeyboardThemeMode.HIGH_CONTRAST_LIGHT,
                previewBg = Color(0xFFEAE8E1),
                previewKeyBg = Color(0xFFFFFFFF),
                previewKeyBorder = Color(0xFF1C1C1C),
                previewKeyText = Color(0xFF0B0C0E),
                previewSendBg = Color(0xFF0B5D38),
                previewSendText = Color(0xFFFFFFFF),
                onClick = { onThemeModeChange(KeyboardThemeMode.HIGH_CONTRAST_LIGHT) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PreferenceToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurface,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                uncheckedBorderColor = LocalQuickRideColors.current.controlBorder,
            ),
        )
    }
}

@Composable
private fun KeyboardThemeOptionTile(
    title: String,
    subtitle: String,
    selected: Boolean,
    previewBg: Color,
    previewKeyBg: Color,
    previewKeyBorder: Color,
    previewKeyText: Color,
    previewSendBg: Color,
    previewSendText: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalQuickRideColors.current
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        semanticColors.controlBorder
    }

    Surface(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton,
            ),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(previewBg)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(26.dp)
                            .background(previewKeyBg, RoundedCornerShape(5.dp))
                            .border(1.dp, previewKeyBorder, RoundedCornerShape(5.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Otw",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = previewKeyText,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(26.dp)
                            .background(previewKeyBg, RoundedCornerShape(5.dp))
                            .border(1.dp, previewKeyBorder, RoundedCornerShape(5.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Sampai",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = previewKeyText,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .background(previewSendBg, RoundedCornerShape(5.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Kirim",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = previewSendText,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (selected) "Aktif" else "Pilih tema",
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
private fun KeyboardTestSection(
    inputText: String,
    lastSentMessage: String?,
    onInputChange: (String) -> Unit,
    onSendTriggered: () -> Unit,
    onClearResult: () -> Unit,
) {
    val semanticColors = LocalQuickRideColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Uji Coba Keyboard",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(thickness = 1.5.dp, color = semanticColors.strongRule)
        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "Ketuk kolom di bawah untuk menguji template 1-ketuk, tombol Hapus, Auto-Send, dan perpindahan mode ABC/123.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = inputText,
            onValueChange = onInputChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Kolom uji pesan") },
            placeholder = { Text("Ketuk di sini lalu tekan tombol template...") },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSendTriggered() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = semanticColors.controlBorder,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            ),
        )

        if (lastSentMessage != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(semanticColors.statusActiveContainer)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Terkirim lewat aksi Kirim:",
                        style = MaterialTheme.typography.labelMedium,
                        color = semanticColors.statusActiveContent,
                    )
                    Text(
                        text = lastSentMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = semanticColors.statusActiveContent,
                    )
                }
                TextButton(
                    onClick = onClearResult,
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                ) {
                    Text(
                        text = "Bersihkan",
                        color = semanticColors.statusActiveContent,
                    )
                }
            }
        }
    }
}

@Composable
private fun TemplateEditorDialog(
    title: String,
    confirmLabel: String,
    initialLabel: String,
    initialMessage: String,
    onDismiss: () -> Unit,
    onConfirm: (label: String, message: String) -> Unit,
) {
    var label by rememberSaveable(initialLabel) { mutableStateOf(initialLabel) }
    var message by rememberSaveable(initialMessage) { mutableStateOf(initialMessage) }
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }

    val semanticColors = LocalQuickRideColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = {
                        label = it
                        validationError = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Label tombol") },
                    placeholder = { Text("Contoh: Parkir depan") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = semanticColors.controlBorder,
                    ),
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = {
                        message = it
                        validationError = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Isi pesan chat") },
                    placeholder = { Text("Contoh: Saya tunggu di gerbang depan ya kak") },
                    minLines = 2,
                    maxLines = 4,
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = semanticColors.controlBorder,
                    ),
                )
                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedLabel = label.trim()
                    val trimmedMessage = message.trim()
                    when {
                        trimmedLabel.isEmpty() -> {
                            validationError = "Label tombol wajib diisi."
                        }
                        trimmedMessage.isEmpty() -> {
                            validationError = "Isi pesan chat wajib diisi."
                        }
                        else -> onConfirm(trimmedLabel, trimmedMessage)
                    }
                },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text("Batal")
            }
        },
    )
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
)
