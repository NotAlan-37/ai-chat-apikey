package com.damar.aichat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private enum class EditTarget { NONE, KEY, BASE, MODEL, PROMPT, NAME }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(state: ChatState) {
    var edit by remember { mutableStateOf(EditTarget.NONE) }
    var confirmWipe by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.0"
    }
    val p = state.provider()
    val keyFilled = state.apiKey.isNotBlank() || !p.requiresKey

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
    ) {
        TopBar("Pengaturan", onBack = { state.go("chat") })
        Column(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(18.dp))

            GroupLabel("Provider")
            GroupCard {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(9.dp).background(
                                if (keyFilled) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                CircleShape
                            )
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(
                            p.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(10.dp))
                        Spacer(Modifier.weight(1f))
                        StatusPill(if (keyFilled) "Siap" else "Tanpa key", keyFilled)
                    }
                    Spacer(Modifier.height(14.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Providers.list.forEach { prov ->
                            PillChip(prov.name, prov.id == state.providerId) {
                                state.selectProvider(prov.id)
                                edit = EditTarget.NONE
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            GroupCard {
                Column {
                    NavRow(
                        title = "Model",
                        value = state.model.ifBlank { "Belum dipilih" },
                        onClick = { edit = EditTarget.MODEL }
                    )
                    NavRow(
                        title = "API key",
                        value = when {
                            !p.requiresKey -> "Tidak wajib"
                            state.apiKey.isBlank() -> "Belum diisi"
                            else -> maskKey(state.apiKey)
                        },
                        showDivider = p.id == "custom",
                        onClick = { edit = EditTarget.KEY }
                    )
                    if (p.id == "custom") {
                        NavRow(
                            title = "Base URL",
                            value = state.baseUrl,
                            showDivider = false,
                            onClick = { edit = EditTarget.BASE }
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            val testing = state.testing
            Button(
                onClick = { state.testConnection() },
                enabled = !testing,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = androidx.compose.ui.graphics.Color.White
                )
            ) {
                if (testing) {
                    CircularProgressIndicator(
                        color = androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier.size(17.dp), strokeWidth = 2.2.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Menghubungi…", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                } else {
                    Text("Tes koneksi", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (state.testStatus.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                val ok = state.testOk
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (ok) MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)
                            else MaterialTheme.colorScheme.errorContainer
                        )
                        .padding(13.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        if (ok) Icons.Filled.Check else Icons.Filled.Info,
                        contentDescription = null,
                        tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(18.dp).padding(top = 1.dp)
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        state.testStatus, fontSize = 13.sp, lineHeight = 18.sp,
                        color = if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            GroupLabel("Gaya jawaban")
            GroupCard {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Temperature", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.weight(1f))
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(50)) {
                            Text(
                                String.format(Locale.US, "%.1f", state.temperature),
                                fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Makin rendah makin konsisten, makin tinggi makin kreatif.",
                        fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 17.sp
                    )
                    Slider(
                        value = state.temperature,
                        onValueChange = { state.setTemp(it) },
                        onValueChangeFinished = { state.commitTemp() },
                        valueRange = 0f..2f,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Akurat", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Seimbang", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Kreatif", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Box(
                    Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                )
                NavRow(
                    title = "System prompt",
                    value = if (state.systemPrompt.isBlank()) "Kosong" else state.systemPrompt,
                    showDivider = false,
                    onClick = { edit = EditTarget.PROMPT }
                )
            }

            Spacer(Modifier.height(24.dp))
            GroupLabel("Aplikasi")
            GroupCard {
                Column {
                    NavRow(
                        title = "Nama kamu",
                        value = state.userNameTxt.ifBlank { "Belum diisi" },
                        onClick = { edit = EditTarget.NAME }
                    )
                    SwitchRow(
                        title = "Streaming jawaban",
                        label = "Jawaban muncul sedikit demi sedikit saat diterima.",
                        checked = state.streamingOn,
                        onCheckedChange = { state.applyStreaming(it) }
                    )
                    ThemeRow(state)
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Versi", color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f)
                        )
                        Text(
                            versionName, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp, maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            GroupLabel("Data")
            GroupCard {
                Column {
                    NavRow(
                        title = "Riwayat tersimpan",
                        value = state.conversations.size.toString() + " chat",
                        onClick = { state.go("history") }
                    )
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "API key disimpan terenkripsi di perangkat dan hanya dikirim ke provider yang kamu pilih. Tidak ada server perantara.",
                            fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 18.sp
                        )
                        Spacer(Modifier.height(14.dp))
                        OutlinedButton(
                            onClick = { confirmWipe = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Hapus semua data", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Text(
                "AI Chat · com.damar.aichat",
                fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }

    when (edit) {
        EditTarget.KEY -> EditKeyDialog(state) { edit = EditTarget.NONE }
        EditTarget.BASE -> EditBaseDialog(state) { edit = EditTarget.NONE }
        EditTarget.MODEL -> ModelPickerDialog(state) { edit = EditTarget.NONE }
        EditTarget.PROMPT -> EditPromptDialog(state) { edit = EditTarget.NONE }
        EditTarget.NAME -> EditNameDialog(state) { edit = EditTarget.NONE }
        EditTarget.NONE -> {}
    }

    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            shape = RoundedCornerShape(22.dp),
            title = { Text("Hapus semua data?", fontWeight = FontWeight.Bold) },
            text = { Text("Semua percakapan, API key, dan pengaturan di perangkat ini akan dihapus permanen dan tidak bisa dikembalikan.") },
            confirmButton = {
                TextButton(onClick = { confirmWipe = false; state.wipe() }) {
                    Text("Hapus semua", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = { TextButton(onClick = { confirmWipe = false }) { Text("Batal") } }
        )
    }
}

private fun maskKey(k: String): String =
    if (k.length <= 8) "••••" else k.take(4) + "••••••" + k.takeLast(4)

@Composable
private fun SwitchRow(title: String, label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(2.dp))
            Text(label, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 17.sp)
        }
        Spacer(Modifier.width(14.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = androidx.compose.ui.graphics.Color.White,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
    Box(
        Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
    )
}

@Composable
private fun ThemeRow(state: ChatState) {
    val options = listOf("system" to "Otomatis", "light" to "Terang", "dark" to "Gelap")
    var expanded by remember { mutableStateOf(false) }
    Column {
        NavRow(
            title = "Tema",
            value = options.firstOrNull { it.first == state.themeMode }?.second ?: "Otomatis",
            showDivider = false,
            onClick = { expanded = !expanded }
        )
        androidx.compose.animation.AnimatedVisibility(expanded) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    options.forEach { (key, label) ->
                        val sel = state.themeMode == key
                        Box(
                            Modifier.weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) MaterialTheme.colorScheme.surface else androidx.compose.ui.graphics.Color.Transparent)
                                .clickable { state.setTheme(key) }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                label, fontSize = 13.sp,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
    Box(
        Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
    )
}

@Composable
private fun EditKeyDialog(state: ChatState, onDismiss: () -> Unit) {
    var show by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(state.apiKey) }
    val p = state.provider()
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = { Text("API key " + p.name, fontWeight = FontWeight.Bold, fontSize = 18.sp) },
        text = {
            Column {
                Text(
                    if (p.requiresKey) "Disimpan terenkripsi di perangkat. Hanya dikirim ke " + p.name + "."
                    else "Server lokal biasanya tidak butuh key. Boleh dikosongkan.",
                    fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 17.sp
                )
                Spacer(Modifier.height(12.dp))
                AiTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = "tempel API key",
                    secret = true,
                    reveal = show,
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
                    trailing = {
                        TextButton(onClick = { show = !show }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Text(if (show) "Sembunyi" else "Lihat", fontSize = 12.5.sp)
                        }
                    }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { state.setKeyField(text.trim()); onDismiss() }) {
                Text("Simpan", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun EditBaseDialog(state: ChatState, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(state.baseUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Base URL", fontWeight = FontWeight.Bold, fontSize = 18.sp) },
        text = {
            Column {
                Text(
                    "Alamat server OpenAI-compatible. Untuk perangkat lain di jaringan rumah, pakai http://IP:11434/v1 dan sambungkan ke Wi-Fi yang sama.",
                    fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 17.sp
                )
                Spacer(Modifier.height(12.dp))
                AiTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = "https://…/v1",
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { state.setBaseField(text.trim()); onDismiss() }) { Text("Simpan", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun EditPromptDialog(state: ChatState, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(state.systemPrompt) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = { Text("System prompt", fontWeight = FontWeight.Bold, fontSize = 18.sp) },
        text = {
            Column {
                Text(
                    "Instruksi tetap di awal setiap percakapan. Contoh: \"Jawab singkat dan pakai bahasa santai.\"",
                    fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 17.sp
                )
                Spacer(Modifier.height(12.dp))
                AiTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = "Kamu adalah asisten…",
                    singleLine = false,
                    minLines = 5,
                    maxLines = 8
                )
                if (text != state.systemPrompt) {
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        onClick = { text = Providers.DEFAULT_SYSTEM_PROMPT },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                    ) { Text("Kembalikan ke bawaan", fontSize = 12.5.sp) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { state.setSys(text); onDismiss() }) { Text("Simpan", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun EditNameDialog(state: ChatState, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(state.userNameTxt) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Nama kamu", fontWeight = FontWeight.Bold, fontSize = 18.sp) },
        text = {
            Column {
                Text(
                    "Dipakai untuk sapaan di layar chat. Tidak dikirim ke provider.",
                    fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 17.sp
                )
                Spacer(Modifier.height(12.dp))
                AiTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = "Nama panggilan",
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { state.setUserName(text.trim()); onDismiss() }) { Text("Simpan", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}