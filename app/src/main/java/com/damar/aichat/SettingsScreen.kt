package com.damar.aichat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private enum class EditTarget { NONE, KEY, BASE, MODEL, PROMPT, NAME }

@Composable
fun SettingsScreen(state: ChatState) {
    val p = ai()
    val context = LocalContext.current
    BackHandler { state.go("chat") }
    var edit by remember { mutableStateOf(EditTarget.NONE) }
    var showProviders by remember { mutableStateOf(false) }
    var confirmWipe by remember { mutableStateOf(false) }
    var themeOpen by remember { mutableStateOf(false) }
    var thinkingOpen by remember { mutableStateOf(false) }
    val versionName = remember {
        try { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.1.5" } catch (e: Exception) { "0.1.5" }
    }
    val prov = state.provider()
    val keyFilled = state.apiKey.isNotBlank() || !prov.requiresKey
    val themeLabel = when (state.themeMode) {
        "light" -> "Terang"
        "dark" -> "Gelap"
        else -> "Otomatis"
    }

    Column(Modifier.fillMaxSize().background(p.bg2)) {
        ScreenHeader("Pengaturan", onBack = { state.go("chat") })
        LazyColumn(
            Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp)
        ) {
            item {
                SectionLabel("Model & koneksi")
                GroupCard {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(p.accentSoft), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = p.accent, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(prov.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(2.dp))
                            Text(state.model + " · aktif", fontSize = 12.sp, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusPill(if (keyFilled) "Terhubung" else "Perlu key", keyFilled)
                    }
                    HorizontalDivider(color = p.hair, modifier = Modifier.padding(start = 16.dp))
                    NavRow("Provider", value = prov.name, showDivider = true, onClick = { showProviders = true })
                    NavRow("Model", value = state.model, showDivider = true, onClick = { edit = EditTarget.MODEL })
                    NavRow(
                        "API key",
                        subtitle = if (prov.requiresKey) "Terenkripsi di perangkat ini" else "Tidak wajib untuk server sendiri",
                        value = when {
                            !prov.requiresKey && state.apiKey.isBlank() -> "Tidak wajib"
                            state.apiKey.isBlank() -> "Belum diisi"
                            else -> maskKey(state.apiKey)
                        },
                        showDivider = prov.id == "custom",
                        onClick = { edit = EditTarget.KEY }
                    )
                    if (prov.id == "custom") {
                        NavRow("Base URL", value = state.baseUrl, showDivider = true, onClick = { edit = EditTarget.BASE })
                    }
                    NavRow(
                        "Tes koneksi",
                        subtitle = "Cek key dan model ke provider",
                        value = when {
                            state.testing -> "Menguji…"
                            state.testStatus.isBlank() -> "Coba"
                            state.testOk -> state.testStatus.removePrefix("Terhubung · ")
                            else -> "Gagal"
                        },
                        valueColor = when {
                            state.testing -> p.accent
                            state.testStatus.isBlank() -> p.accent
                            state.testOk -> p.ok
                            else -> p.err
                        },
                        showChevron = false,
                        onClick = { state.testConnection() },
                        trailing = {
                            if (state.testing) {
                                Spacer(Modifier.width(8.dp))
                                CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = p.accent)
                            }
                        }
                    )
                    AnimatedVisibility(state.testStatus.isNotBlank() && !state.testing) {
                        val ok = state.testOk
                        Row(
                            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (ok) p.okBg else p.errBg)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                state.testStatus,
                                fontSize = 12.5.sp, lineHeight = 18.sp,
                                color = if (ok) p.ok else p.err
                            )
                        }
                    }
                }
            }

            item {
                SectionLabel("Gaya jawaban")
                GroupCard {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Temperature", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = p.ink)
                            Spacer(Modifier.height(2.dp))
                            Text("Rendah = konsisten, tinggi = kreatif", fontSize = 12.sp, color = p.muted)
                        }
                        Box(Modifier.clip(RoundedCornerShape(8.dp)).background(p.fill).padding(horizontal = 9.dp, vertical = 4.dp)) {
                            Text(String.format(Locale.US, "%.1f", state.temperature), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = p.ink)
                        }
                    }
                    Slider(
                        value = state.temperature,
                        onValueChange = { state.setTemp(it) },
                        onValueChangeFinished = { state.commitTemp() },
                        valueRange = 0f..2f,
                        colors = SliderDefaults.colors(
                            thumbColor = p.surface,
                            activeTrackColor = p.accent,
                            inactiveTrackColor = p.fill2,
                            activeTickColor = Color.Transparent,
                            inactiveTickColor = Color.Transparent
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                    )
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Akurat", fontSize = 11.5.sp, color = p.muted)
                        Text("Seimbang", fontSize = 11.5.sp, color = p.muted)
                        Text("Kreatif", fontSize = 11.5.sp, color = p.muted)
                    }
                    HorizontalDivider(color = p.hair, modifier = Modifier.padding(start = 16.dp))
                    NavRow(
                        "System prompt",
                        value = if (state.systemPrompt.isBlank()) "Default" else state.systemPrompt.replace("\n", " "),
                        showChevron = true,
                        onClick = { edit = EditTarget.PROMPT }
                    )
                }
            }

            item {
                SectionLabel("Kemampuan AI")
                GroupCard {
                    NavRow(
                        "Mode berpikir",
                        subtitle = thinkingHint(prov),
                        value = thinkingLabel(state.thinkingLevel),
                        showDivider = true,
                        onClick = { thinkingOpen = true }
                    )
                    SwitchRow(
                        "Panel proses berpikir",
                        "Tampilkan penalaran model sebelum jawaban",
                        checked = state.showReasoning,
                        onCheckedChange = { state.setShowReasoning(it) },
                        showDivider = true
                    )
                    SwitchRow(
                        "Blob teks & kode",
                        "Panel teks dengan tombol salin dan unduh",
                        checked = state.allowBlob,
                        onCheckedChange = { state.setAllowBlob(it) },
                        showDivider = true
                    )
                    SwitchRow(
                        "Canvas HTML",
                        "Halaman HTML tampil langsung di dalam chat",
                        checked = state.allowHtml,
                        onCheckedChange = { state.setAllowHtml(it) },
                        showDivider = true
                    )
                    SwitchRow(
                        "Widget interaktif",
                        "AI menyusun widget DIL yang bisa diketuk dan digeser",
                        checked = state.allowWidget,
                        onCheckedChange = { state.setAllowWidget(it) }
                    )
                }
            }

            item {
                SectionLabel("Aplikasi")
                GroupCard {
                    NavRow("Nama kamu", value = state.userNameTxt.ifBlank { "Belum diisi" }, showDivider = true, onClick = { edit = EditTarget.NAME })
                    SwitchRow(
                        "Streaming jawaban",
                        "Muncul kata per kata",
                        checked = state.streamingOn,
                        onCheckedChange = { state.applyStreaming(it) },
                        showDivider = true
                    )
                    Row(
                        Modifier.fillMaxWidth().clickable { themeOpen = !themeOpen }.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tema", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = p.ink, modifier = Modifier.weight(1f))
                        Text(themeLabel, fontSize = 13.5.sp, color = p.muted)
                    }
                    AnimatedVisibility(themeOpen) {
                        ThemeSegmented(state.themeMode) { state.setTheme(it) }
                    }
                    NavRow("Versi", value = versionName, showChevron = false)
                }
            }

            item {
                SectionLabel("Data")
                GroupCard {
                    NavRow(
                        "Riwayat tersimpan",
                        value = state.conversations.size.toString() + " percakapan",
                        showDivider = true,
                        onClick = { state.go("history") }
                    )
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "Semua percakapan dan API key tersimpan di perangkat ini. Tidak ada data yang dikirim ke server selain provider pilihanmu.",
                            fontSize = 12.sp, lineHeight = 18.sp, color = p.muted
                        )
                    }
                    HorizontalDivider(color = p.hair)
                    DestructiveRow("Hapus semua data") { confirmWipe = true }
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    "AI Chat " + versionName + " · dibuat untuk dipakai sendiri",
                    fontSize = 11.5.sp, color = p.muted,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }

    when (edit) {
        EditTarget.KEY -> EditKeyDialog(state, onDismiss = { edit = EditTarget.NONE })
        EditTarget.BASE -> EditBaseDialog(state, onDismiss = { edit = EditTarget.NONE })
        EditTarget.MODEL -> ModelPickerDialog(state, onDismiss = { edit = EditTarget.NONE })
        EditTarget.PROMPT -> EditPromptDialog(state, onDismiss = { edit = EditTarget.NONE })
        EditTarget.NAME -> EditNameDialog(state, onDismiss = { edit = EditTarget.NONE })
        EditTarget.NONE -> {}
    }

    if (thinkingOpen) ThinkingDialog(state, onDismiss = { thinkingOpen = false })

    if (showProviders) {
        ProviderPickerDialog(state, onDismiss = { showProviders = false })
    }

    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = p.surface,
            title = { Text("Hapus semua data?", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
            text = { Text("Semua percakapan, API key, dan pengaturan di perangkat ini akan dihapus permanen.", fontSize = 14.5.sp, lineHeight = 21.sp, color = p.ink2) },
            confirmButton = {
                TextButton(onClick = { confirmWipe = false; state.wipe() }) { Text("Hapus semua", color = p.err, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { confirmWipe = false }) { Text("Batal", color = p.muted) } }
        )
    }
}

private fun thinkingLabel(level: String): String = when (level) {
    "low" -> "Rendah"
    "medium" -> "Sedang"
    "high" -> "Tinggi"
    else -> "Otomatis"
}

private fun thinkingHint(prov: ProviderDef): String = when (prov.reasoning) {
    "native" -> "DeepSeek menampilkan penalaran asli (coba deepseek-reasoner)"
    "anthropic" -> "Claude memakai thinking budget sesuai level"
    "effort" -> "Dikirim sebagai reasoning_effort ke model yang mendukung"
    else -> "Model diberi instruksi berpikir bertahap sebelum menjawab"
}

@Composable
private fun ThinkingDialog(state: ChatState, onDismiss: () -> Unit) {
    val p = ai()
    val options = listOf(
        "auto" to ("Otomatis" to "Serahkan ke model, tanpa pengaturan tambahan"),
        "low" to ("Rendah" to "Cepat, penalaran singkat"),
        "medium" to ("Sedang" to "Seimbang antara cepat dan teliti"),
        "high" to ("Tinggi" to "Paling teliti, lebih lambat")
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = p.surface,
        title = { Text("Mode berpikir", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
        text = {
            Column {
                Text(
                    "Semakin tinggi, semakin banyak pertimbangan sebelum menjawab.",
                    fontSize = 13.sp, lineHeight = 19.sp, color = p.muted
                )
                Spacer(Modifier.height(12.dp))
                for ((id, item) in options) {
                    val selected = state.thinkingLevel == id
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(if (selected) p.accentSoft else p.surface)
                            .clickable { state.setThinking(id); onDismiss() }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.first, fontSize = 14.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) p.accentInk else p.ink
                            )
                            Text(item.second, fontSize = 11.5.sp, color = p.muted)
                        }
                        if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.height(2.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup", color = p.muted) } }
    )
}

@Composable
private fun ThemeSegmented(current: String, onPick: (String) -> Unit) {
    val p = ai()
    val options = listOf("system" to "Otomatis", "light" to "Terang", "dark" to "Gelap")
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
            .clip(RoundedCornerShape(12.dp)).background(p.fill).padding(4.dp)
    ) {
        for ((id, label) in options) {
            val selected = current == id
            Box(
                Modifier.weight(1f)
                    .then(if (selected && !p.dark) Modifier.shadow(2.dp, RoundedCornerShape(9.dp)) else Modifier)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) p.surface else Color.Transparent)
                    .clickable { onPick(id) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label, fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) p.ink else p.muted
                )
            }
        }
    }
}

@Composable
private fun ProviderPickerDialog(state: ChatState, onDismiss: () -> Unit) {
    val p = ai()
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = p.surface,
        title = { Text("Pilih provider", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                items(Providers.list.size) { idx ->
                    val prov = Providers.list[idx]
                    val selected = prov.id == state.providerId
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(if (selected) p.accentSoft else p.surface)
                            .clickable { state.selectProvider(prov.id); onDismiss() }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                prov.name, fontSize = 14.5.sp, color = if (selected) p.accentInk else p.ink,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                            Text(
                                if (prov.requiresKey) "Butuh API key" else "Tanpa API key",
                                fontSize = 11.5.sp, color = p.muted
                            )
                        }
                        if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup", color = p.muted) } }
    )
}

@Composable
private fun EditKeyDialog(state: ChatState, onDismiss: () -> Unit) {
    val p = ai()
    var text by remember { mutableStateOf(state.apiKey) }
    var reveal by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = p.surface,
        title = { Text("API key " + state.provider().name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
        text = {
            Column {
                Text(
                    if (state.provider().requiresKey) "Disimpan terenkripsi di perangkat ini dan hanya dikirim ke provider yang dipilih."
                    else "Boleh kosong untuk server lokal.",
                    fontSize = 13.sp, lineHeight = 19.sp, color = p.muted
                )
                Spacer(Modifier.height(12.dp))
                AiTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = "Tempel API key di sini",
                    secret = true,
                    reveal = reveal,
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                    trailing = {
                        TextButton(onClick = { reveal = !reveal }) {
                            Text(if (reveal) "Sembunyi" else "Lihat", fontSize = 12.5.sp, color = p.accent)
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
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = p.muted) } }
    )
}

@Composable
private fun EditBaseDialog(state: ChatState, onDismiss: () -> Unit) {
    val p = ai()
    var text by remember { mutableStateOf(state.baseUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = p.surface,
        title = { Text("Base URL", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
        text = {
            Column {
                Text("Alamat server OpenAI-compatible milikmu, termasuk /v1.", fontSize = 13.sp, lineHeight = 19.sp, color = p.muted)
                Spacer(Modifier.height(12.dp))
                AiTextField(value = text, onValueChange = { text = it }, placeholder = "https://api.example.com/v1", keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done)
            }
        },
        confirmButton = {
            TextButton(onClick = { state.setBaseField(text.trim()); onDismiss() }) { Text("Simpan", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = p.muted) } }
    )
}

@Composable
private fun EditPromptDialog(state: ChatState, onDismiss: () -> Unit) {
    val p = ai()
    var text by remember { mutableStateOf(state.systemPrompt) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = p.surface,
        title = { Text("System prompt", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
        text = {
            Column {
                Text("Instruksi tetap yang ikut di setiap percakapan.", fontSize = 13.sp, lineHeight = 19.sp, color = p.muted)
                Spacer(Modifier.height(12.dp))
                AiTextField(value = text, onValueChange = { text = it }, placeholder = "Kamu adalah asisten AI yang membantu…", singleLine = false, minLines = 4, maxLines = 8)
            }
        },
        confirmButton = {
            TextButton(onClick = { state.setSys(text); onDismiss() }) { Text("Simpan", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = p.muted) } }
    )
}

@Composable
private fun EditNameDialog(state: ChatState, onDismiss: () -> Unit) {
    val p = ai()
    var text by remember { mutableStateOf(state.userNameTxt) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = p.surface,
        title = { Text("Nama kamu", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
        text = {
            Column {
                Text("Dipakai untuk sapaan di layar chat.", fontSize = 13.sp, lineHeight = 19.sp, color = p.muted)
                Spacer(Modifier.height(12.dp))
                AiTextField(value = text, onValueChange = { text = it }, placeholder = "Nama kamu", imeAction = ImeAction.Done)
            }
        },
        confirmButton = {
            TextButton(onClick = { state.setUserName(text.trim()); onDismiss() }) { Text("Simpan", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = p.muted) } }
    )
}
