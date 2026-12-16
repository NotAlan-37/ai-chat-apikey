package project.alan.aichat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private enum class EditTarget { NONE, PROMPT, NAME }

@Composable
fun SettingsScreen(state: ChatState) {
    val p = ai()
    val context = LocalContext.current
    BackHandler { state.go("chat") }
    var edit by remember { mutableStateOf(EditTarget.NONE) }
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
                    NavRow(
                        "API key & model",
                        subtitle = prov.name + " · " + state.model.ifBlank { "belum dipilih" },
                        value = if (keyFilled) "Siap" else "Perlu API key",
                        showDivider = true,
                        onClick = { state.go("providers") }
                    )
                    SwitchRow(
                        "Uji semua model otomatis",
                        subtitle = "Setelah pengaturan provider disimpan, model diuji satu per satu.",
                        checked = state.autoTest,
                        onCheckedChange = { state.applyAutoTest(it) }
                    )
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
                        val tempMood = when {
                            state.temperature <= 0.35f -> "Akurat"
                            state.temperature <= 0.75f -> "Seimbang"
                            else -> "Kreatif"
                        }
                        Box(Modifier.clip(RoundedCornerShape(50)).background(p.accentSoft).padding(horizontal = 10.dp, vertical = 5.dp)) {
                            Text(tempMood + " · " + String.format(Locale.US, "%.1f", state.temperature), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = p.accent)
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
                        "Prompt sistem",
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
                        onCheckedChange = { state.applyReasoning(it) },
                        showDivider = true
                    )
                    SwitchRow(
                        "Blob teks & kode",
                        "Panel teks dengan tombol salin dan unduh",
                        checked = state.allowBlob,
                        onCheckedChange = { state.applyBlob(it) },
                        showDivider = true
                    )
                    SwitchRow(
                        "Canvas HTML",
                        "Halaman HTML tampil langsung di dalam chat",
                        checked = state.allowHtml,
                        onCheckedChange = { state.applyHtml(it) },
                        showDivider = true
                    )
                    SwitchRow(
                        "Widget interaktif",
                        "AI menyusun widget DIL yang bisa diketuk dan digeser",
                        checked = state.allowWidget,
                        onCheckedChange = { state.applyWidget(it) },
                        showDivider = true
                    )
                    SwitchRow(
                        "Cari di web",
                        "AI bisa mencari informasi terbaru saat menjawab",
                        checked = state.allowWebSearch,
                        onCheckedChange = { state.applyWebSearch(it) }
                    )
                }
            }

            item {
                SectionLabel("Pembaruan")
                GroupCard {
                    SwitchRow(
                        "Periksa pembaruan otomatis",
                        "Periksa rilis terbaru saat aplikasi dibuka.",
                        checked = state.updateAuto,
                        onCheckedChange = { state.applyUpdateAuto(it) },
                        showDivider = true
                    )
                    NavRow(
                        "Periksa pembaruan sekarang",
                        subtitle = if (state.updateChecking) "Memeriksa rilis terbaru…" else state.updateStatus.ifBlank { "Hanya versi terbaru yang ditawarkan." },
                        value = if (state.updateChecking) "…" else "",
                        showChevron = false,
                        onClick = { state.checkUpdate(context, true) }
                    )
                    val ready = state.updateReadyVersion
                    if (ready.isNotBlank()) {
                        NavRow(
                            "Pembaruan " + ready + " siap dipasang",
                            subtitle = "Ketuk untuk membuka pemasang",
                            value = "Pasang",
                            showDivider = true,
                            onClick = { Updates.install(context) }
                        )
                    }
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
                        Modifier.fillMaxWidth().bloomClickable(pressedScale = 0.985f) { themeOpen = !themeOpen }.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tema", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = p.ink, modifier = Modifier.weight(1f))
                        Text(themeLabel, fontSize = 13.5.sp, color = p.muted)
                    }
                    AnimatedVisibility(
                        visible = themeOpen,
                        enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                        exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
                    ) {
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
                            "Semua percakapan dan API key tersimpan di perangkat ini. Saat kamu bertanya, data dikirim hanya ke provider yang dipilih. Jika Cari di web aktif, kueri juga dikirim ke layanan pencarian dan situs terkait.",
                            fontSize = 12.sp, lineHeight = 18.sp, color = p.muted
                        )
                    }
                    HorizontalDivider(color = p.hair)
                    DestructiveRow("Hapus semua data") { confirmWipe = true }
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    "bloom " + versionName + " · dibuat untuk penggunaan pribadi",
                    fontSize = 11.5.sp, color = p.muted,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }

    when (edit) {
        EditTarget.PROMPT -> EditPromptDialog(state, onDismiss = { edit = EditTarget.NONE })
        EditTarget.NAME -> EditNameDialog(state, onDismiss = { edit = EditTarget.NONE })
        EditTarget.NONE -> {}
    }

    if (thinkingOpen) ThinkingDialog(state, onDismiss = { thinkingOpen = false })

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

private fun thinkingHint(prov: ProviderConfig): String = when (prov.reasoning) {
    "native" -> "DeepSeek menampilkan penalaran asli (coba deepseek-reasoner)"
    "anthropic" -> "Claude memakai anggaran berpikir sesuai level"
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
                    val interaction = remember(id) { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val rowBg by animateColorAsState(
                        when {
                            selected -> p.accentSoft
                            pressed -> p.fill
                            else -> p.surface
                        },
                        tween(180),
                        label = "thinkingBg"
                    )
                    val rowScale = rememberBloomPress(interaction, 0.985f)
                    Row(
                        Modifier.fillMaxWidth().graphicsLayer { scaleX = rowScale; scaleY = rowScale }
                            .clip(RoundedCornerShape(12.dp))
                            .background(rowBg)
                            .clickable(interactionSource = interaction, indication = null) { state.setThinking(id); onDismiss() }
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
                        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                            AnimatedVisibility(
                                visible = selected,
                                enter = fadeIn(tween(120)) + scaleIn(tween(160)),
                                exit = fadeOut(tween(100)) + scaleOut(tween(120))
                            ) {
                                Icon(
                                    ImageVector.vectorResource(R.drawable.ic_bloom_check),
                                    contentDescription = "Dipilih",
                                    tint = p.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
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
            val interaction = remember(id) { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val bg by animateColorAsState(if (selected) p.surface else Color.Transparent, tween(200), label = "themeSegBg")
            val fg by animateColorAsState(if (selected) p.ink else p.muted, tween(200), label = "themeSegFg")
            val scale by animateFloatAsState(if (pressed) 0.94f else 1f, tween(140), label = "themeSegScale")
            Box(
                Modifier.weight(1f)
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .then(if (selected && !p.dark) Modifier.shadow(2.dp, RoundedCornerShape(9.dp)) else Modifier)
                    .clip(RoundedCornerShape(9.dp))
                    .background(bg)
                    .clickable(interactionSource = interaction, indication = null) { onPick(id) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label, fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = fg
                )
            }
        }
    }
}

@Composable
private fun EditPromptDialog(state: ChatState, onDismiss: () -> Unit) {
    val p = ai()
    var text by remember { mutableStateOf(state.systemPrompt) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = p.surface,
        title = { Text("Prompt sistem", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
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
