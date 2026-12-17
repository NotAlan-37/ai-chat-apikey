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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
    // Hanya satu accordion terbuka; hilang otomatis saat layar Pengaturan ditinggalkan.
    var openKey by remember { mutableStateOf<String?>(null) }
    var edit by remember { mutableStateOf(EditTarget.NONE) }
    var confirmWipe by remember { mutableStateOf(false) }
    var socialOpen by remember { mutableStateOf(false) }
    BackHandler { openKey = null; state.go("chat") }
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
        ScreenHeader("Pengaturan", onBack = { openKey = null; state.go("chat") })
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
                        onClick = { openKey = null; state.go("providers") }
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
                    val tempMood = when {
                        state.temperature <= 0.65f -> "Akurat"
                        state.temperature <= 1.35f -> "Seimbang"
                        else -> "Kreatif"
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Temperature",
                            fontSize = 15.sp, fontWeight = FontWeight.Medium, color = p.ink,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            Modifier.widthIn(min = 112.dp).clip(RoundedCornerShape(50))
                                .background(p.accentSoft).padding(horizontal = 10.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                tempMood + " · " + String.format(Locale.US, "%.1f", state.temperature),
                                fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = p.accent,
                                maxLines = 1
                            )
                        }
                    }
                    Text(
                        "Rendah = konsisten, tinggi = kreatif",
                        fontSize = 12.sp, lineHeight = 17.sp, color = p.muted,
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 2.dp)
                    )
                    TemperatureSlider(
                        value = state.temperature,
                        onValueChange = { state.setTemp(it) },
                        onValueChangeFinished = { state.commitTemp() },
                        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 6.dp)
                    )
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        val lowOn = state.temperature <= 0.65f
                        val midOn = !lowOn && state.temperature <= 1.35f
                        val highOn = state.temperature > 1.35f
                        Text("Akurat", fontSize = 11.5.sp, fontWeight = if (lowOn) FontWeight.SemiBold else FontWeight.Normal, color = if (lowOn) p.accent else p.muted)
                        Text("Seimbang", fontSize = 11.5.sp, fontWeight = if (midOn) FontWeight.SemiBold else FontWeight.Normal, color = if (midOn) p.accent else p.muted)
                        Text("Kreatif", fontSize = 11.5.sp, fontWeight = if (highOn) FontWeight.SemiBold else FontWeight.Normal, color = if (highOn) p.accent else p.muted)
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
                    AccordionRow(
                        "Mode berpikir",
                        subtitle = thinkingHint(prov),
                        value = thinkingLabel(state.thinkingLevel),
                        expanded = openKey == "thinking",
                        showDivider = openKey != "thinking",
                        onToggle = { openKey = if (openKey == "thinking") null else "thinking" }
                    )
                    AnimatedVisibility(
                        visible = openKey == "thinking",
                        enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                        exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
                    ) {
                        ThinkingInline(state) { openKey = null }
                    }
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
                        onCheckedChange = { state.applyWebSearch(it) },
                        showDivider = true
                    )
                    SwitchRow(
                        "GitHub Reader",
                        "Baca repo & file GitHub publik lewat function calling. Daftar file di-cache 20 menit.",
                        checked = state.allowGithub,
                        onCheckedChange = { state.applyGithub(it) },
                        showDivider = true
                    )
                    SwitchRow(
                        "Pembaca halaman web",
                        "Ambil isi artikel dari URL jadi teks bersih (read_webpage)",
                        checked = state.allowWebReader,
                        onCheckedChange = { state.applyWebReader(it) },
                        showDivider = true
                    )
                    SwitchRow(
                        "Crawler video sosial",
                        "Metadata & transkrip YouTube/TikTok lewat endpoint yang kamu atur",
                        checked = state.allowSocial,
                        onCheckedChange = { state.applySocial(it) },
                        showDivider = true
                    )
                    SwitchRow(
                        "Memori lokal",
                        "Memori inti masuk system prompt + catatan sesi yang dicari saat relevan",
                        checked = state.allowMemory,
                        onCheckedChange = { state.applyMemory(it) },
                        showDivider = true
                    )
                    NavRow(
                        "Endpoint video sosial",
                        subtitle = "Opsional: URL server yt-dlp, Apify, atau Remote MCP milikmu",
                        value = if (state.socialEndpoint.isBlank()) "Belum diatur" else "Atur",
                        showChevron = true,
                        showDivider = true,
                        onClick = { socialOpen = true }
                    )
                    NavRow(
                        "Memori",
                        subtitle = "Lihat, ubah, dan hapus memori inti serta catatan",
                        value = if (state.allowMemory) "Kelola" else "Nonaktif",
                        showChevron = true,
                        onClick = { openKey = null; state.go("memory") }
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
                    SwitchRow(
                        "Streaming jawaban",
                        "Jawaban muncul bertahap saat mengalir",
                        checked = state.streamingOn,
                        onCheckedChange = {
                            state.applyStreaming(it)
                            if (!it && openKey == "stream") openKey = null
                        },
                        showDivider = !state.streamingOn
                    )
                    if (state.streamingOn) {
                        AccordionTrigger(
                            label = "Animasi streaming",
                            expanded = openKey == "stream",
                            showDivider = openKey != "stream",
                            onToggle = { openKey = if (openKey == "stream") null else "stream" }
                        )
                        AnimatedVisibility(
                            visible = openKey == "stream",
                            enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                            exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                SwitchRow(
                                    "Fade-in per kata",
                                    "Kata atau potongan baru muncul halus (alpha 0 → 1) tanpa pop-in.",
                                    checked = state.streamAnim,
                                    onCheckedChange = { state.applyStreamAnim(it) },
                                    showDivider = false
                                )
                                HorizontalDivider(color = p.hair, modifier = Modifier.padding(start = 16.dp))
                            }
                        }
                    }
                    SwitchRow(
                        "Instant scroll",
                        "ON: lompat cepat maks 3 dtk. OFF: Scroll biasa mengikuti jarak nyata.",
                        checked = state.instantScrollOn,
                        onCheckedChange = { state.applyInstantScroll(it) },
                        showDivider = false
                    )
                    AccordionTrigger(
                        label = "Motion blur",
                        expanded = openKey == "blur",
                        showDivider = openKey != "blur",
                        onToggle = { openKey = if (openKey == "blur") null else "blur" }
                    )
                    AnimatedVisibility(
                        visible = openKey == "blur",
                        enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                        exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            SwitchRow(
                                "Scroll biasa (OFF)",
                                "Blur vertikal mengikuti kecepatan, maks 3dp.",
                                checked = state.blurOffOn,
                                onCheckedChange = { state.applyBlurOff(it) },
                                showDivider = true
                            )
                            SwitchRow(
                                "Instant scroll (ON)",
                                "Blur vertikal hingga 30dp, memuncak di titik lompatan.",
                                checked = state.blurOnOn,
                                onCheckedChange = { state.applyBlurOn(it) },
                                showDivider = false
                            )
                            HorizontalDivider(color = p.hair, modifier = Modifier.padding(start = 16.dp))
                        }
                    }
                    NavRow("Nama kamu", value = state.userNameTxt.ifBlank { "Belum diisi" }, showDivider = true, onClick = { edit = EditTarget.NAME })
                    AccordionRow(
                        "Tema",
                        value = themeLabel,
                        expanded = openKey == "theme",
                        showDivider = openKey != "theme",
                        onToggle = { openKey = if (openKey == "theme") null else "theme" }
                    )
                    AnimatedVisibility(
                        visible = openKey == "theme",
                        enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                        exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            ThemeSegmented(state.themeMode) { state.setTheme(it) }
                            HorizontalDivider(color = p.hair, modifier = Modifier.padding(start = 16.dp))
                        }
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
                        onClick = { openKey = null; state.go("history") }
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

    if (socialOpen) SocialEndpointDialog(state, onDismiss = { socialOpen = false })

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

@Composable
private fun AccordionRow(
    title: String,
    subtitle: String? = null,
    value: String? = null,
    expanded: Boolean,
    showDivider: Boolean,
    onToggle: () -> Unit
) {
    val p = ai()
    val rot by animateFloatAsState(if (expanded) 180f else 0f, tween(200), label = "accordionChevron")
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().bloomClickable(pressedScale = 0.985f, onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = p.ink,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(3.dp))
                    Text(subtitle, fontSize = 12.sp, lineHeight = 16.sp, color = p.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (value != null) {
                Text(
                    value, fontSize = 13.5.sp, color = p.muted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 165.dp).padding(start = 12.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                ImageVector.vectorResource(R.drawable.ic_bloom_chevron_down),
                contentDescription = if (expanded) "Tutup " + title else "Buka " + title,
                tint = p.muted.copy(alpha = 0.75f),
                modifier = Modifier.size(17.dp).graphicsLayer { rotationZ = rot }
            )
        }
        if (showDivider) HorizontalDivider(color = p.hair, modifier = Modifier.padding(start = 16.dp))
    }
}

/** Strip tipis (~30dp) pemicu sub-menu di dalam kartu; default tertutup. */
@Composable
private fun AccordionTrigger(
    label: String,
    expanded: Boolean,
    showDivider: Boolean,
    onToggle: () -> Unit
) {
    val p = ai()
    val rot by animateFloatAsState(if (expanded) 180f else 0f, tween(200), label = "triggerChevron")
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().height(30.dp).bloomClickable(pressedScale = 0.99f, onClick = onToggle)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label.uppercase(), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp,
                color = p.muted, modifier = Modifier.weight(1f)
            )
            Text(if (expanded) "Tutup" else "Buka", fontSize = 10.5.sp, color = p.muted.copy(alpha = 0.8f))
            Spacer(Modifier.width(3.dp))
            Icon(
                ImageVector.vectorResource(R.drawable.ic_bloom_chevron_down),
                contentDescription = if (expanded) "Tutup " + label else "Buka " + label,
                tint = p.muted,
                modifier = Modifier.size(14.dp).graphicsLayer { rotationZ = rot }
            )
        }
        if (showDivider) HorizontalDivider(color = p.hair, modifier = Modifier.padding(start = 16.dp))
    }
}

@Composable
private fun ThinkingInline(state: ChatState, onPick: () -> Unit) {
    val p = ai()
    val options = listOf(
        "auto" to ("Otomatis" to "Serahkan ke model, tanpa pengaturan tambahan"),
        "low" to ("Rendah" to "Cepat, penalaran singkat"),
        "medium" to ("Sedang" to "Seimbang antara cepat dan teliti"),
        "high" to ("Tinggi" to "Paling teliti, lebih lambat")
    )
    Column(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for ((id, item) in options) {
            val selected = state.thinkingLevel == id
            val interaction = remember(id) { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val rowBg by animateColorAsState(
                when {
                    selected -> p.accentSoft
                    pressed -> p.fill
                    else -> p.fill.copy(alpha = 0.45f)
                },
                tween(180), label = "thinkingInlineBg"
            )
            val rowScale = rememberBloomPress(interaction, 0.985f)
            Row(
                Modifier.fillMaxWidth().graphicsLayer { scaleX = rowScale; scaleY = rowScale }
                    .clip(RoundedCornerShape(12.dp)).background(rowBg)
                    .clickable(interactionSource = interaction, indication = null) { state.setThinking(id); onPick() }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        item.first, fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) p.accentInk else p.ink
                    )
                    Text(item.second, fontSize = 11.5.sp, color = p.muted)
                }
                if (selected) {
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
        HorizontalDivider(color = p.hair)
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
                            if (selected) {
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
private fun TemperatureSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = ai()
    val fraction = (value / 2f).coerceIn(0f, 1f)
    val density = LocalDensity.current
    val thumbRadiusPx = with(density) { 10.dp.toPx() }
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    Canvas(
        modifier.height(38.dp).pointerInput(thumbRadiusPx) {
            fun updateFromX(x: Float) {
                val usable = (size.width - thumbRadiusPx * 2f).coerceAtLeast(1f)
                val f = ((x - thumbRadiusPx) / usable).coerceIn(0f, 1f)
                currentOnValueChange(f * 2f)
            }
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                updateFromX(down.position.x)
                down.consume()
                drag(down.id) { change ->
                    updateFromX(change.position.x)
                    change.consume()
                }
                currentOnFinished()
            }
        }
    ) {
        val w = size.width
        val cy = size.height / 2f
        val r = 10.dp.toPx()
        val trackH = 6.dp.toPx()
        val startX = r
        val endX = w - r
        val x = startX + (endX - startX) * fraction
        val top = cy - trackH / 2f

        // Track dasar.
        drawRoundRect(
            color = p.fill2,
            topLeft = Offset(startX, top),
            size = Size((endX - startX).coerceAtLeast(0f), trackH),
            cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
        )
        // Track aktif dengan gradien biru bloom.
        if (x > startX) {
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color(0xFF60A5FA), p.accent, Color(0xFF1D4ED8)),
                    startX = startX,
                    endX = endX
                ),
                topLeft = Offset(startX, top),
                size = Size(x - startX, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )
        }
        // Thumb biru dengan cincin putih + bayangan halus, selalu terlihat di tema terang maupun gelap.
        drawCircle(color = Color(0x240F172A), radius = r + 2.5.dp.toPx(), center = Offset(x, cy + 1.dp.toPx()))
        drawCircle(color = Color.White, radius = r + 1.5.dp.toPx(), center = Offset(x, cy))
        drawCircle(color = p.accent, radius = r, center = Offset(x, cy))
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
private fun SocialEndpointDialog(state: ChatState, onDismiss: () -> Unit) {
    val p = ai()
    var endpoint by remember { mutableStateOf(state.socialEndpoint) }
    var token by remember { mutableStateOf(state.socialToken) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = p.surface,
        title = { Text("Endpoint video sosial", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
        text = {
            Column {
                Text(
                    "Dipakai tool fetch_social_video untuk YouTube/TikTok. Isi URL server yt-dlp, Apify, atau Remote MCP milikmu. " +
                        "Jika URL memuat {url}, {platform}, atau {token}, dipanggil dengan GET setelah placeholder diganti; " +
                        "selain itu dikirim POST JSON {\"url\": ..., \"platform\": ...} dengan header Authorization: Bearer token.",
                    fontSize = 13.sp, lineHeight = 19.sp, color = p.muted
                )
                Spacer(Modifier.height(12.dp))
                AiTextField(
                    value = endpoint, onValueChange = { endpoint = it },
                    placeholder = "https://server-kamu.example/extract", singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                AiTextField(
                    value = token, onValueChange = { token = it },
                    placeholder = "Token / API key (opsional)", singleLine = true, secret = true
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                state.applySocialEndpoint(endpoint)
                state.applySocialToken(token)
                onDismiss()
            }) { Text("Simpan", fontWeight = FontWeight.SemiBold) }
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
