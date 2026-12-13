package com.damar.aichat

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val TYPE_LABELS = listOf(
    "openai" to "OpenAI",
    "claude" to "Claude",
    "gemini" to "Gemini",
    "openai-compatible" to "OpenAI-compatible"
)

private fun typeLabel(t: String): String = TYPE_LABELS.firstOrNull { it.first == t }?.second ?: "OpenAI"

@Composable
fun ProvidersScreen(state: ChatState) {
    val p = ai()
    BackHandler { state.go("settings") }
    var detail by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().background(p.bg2)) {
        ScreenHeader(
            if (detail == null) "API key & model" else "Provider",
            onBack = {
                if (detail != null) detail = null else state.go("settings")
            }
        )
        val id = detail
        if (id == null) ProviderList(state) { pid -> detail = pid; state.selectProvider(pid) }
        else ProviderDetail(state, id)
    }
}

@Composable
private fun ProviderList(state: ChatState, onOpen: (String) -> Unit) {
    val p = ai()
    var addOpen by remember { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize().navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionLabel("Daftar provider")
            GroupCard {
                val list = state.providers()
                for ((i, prov) in list.withIndex()) {
                    ProviderRow(
                        prov = prov,
                        selected = prov.id == state.providerId,
                        showDivider = i < list.size - 1,
                        onClick = { onOpen(prov.id) }
                    )
                }
                Row(
                    Modifier.fillMaxWidth().clickable { addOpen = true }.padding(horizontal = 16.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(9.dp))
                    Text("Tambah provider", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = p.accent)
                }
            }
        }
        item {
            Text(
                "Setiap provider punya API key dan daftar model sendiri. Pilih provider di sini, lalu atur model yang ingin ditampilkan di pemilih model.",
                fontSize = 12.5.sp, lineHeight = 19.sp, color = p.muted,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
    if (addOpen) AddProviderDialog(state, onDismiss = { addOpen = false }) { pid -> addOpen = false; onOpen(pid) }
}

@Composable
private fun ProviderRow(prov: ProviderConfig, selected: Boolean, showDivider: Boolean, onClick: () -> Unit) {
    val p = ai()
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (selected) p.accentSoft else p.fill),
                contentAlignment = Alignment.Center
            ) {
                Text(prov.name.take(1).uppercase(), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (selected) p.accent else p.muted)
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(prov.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(
                    prov.models.size.toString() + " model · " + typeLabel(prov.apiType) + if (selected) " · dipakai" else "",
                    fontSize = 11.5.sp, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = p.accent, modifier = Modifier.size(17.dp))
        }
        if (showDivider) HorizontalDivider(color = p.hair, modifier = Modifier.padding(start = 16.dp))
    }
}

@Composable
private fun ProviderDetail(state: ChatState, pid: String) {
    val p = ai()
    val prov = remember(pid) { state.providers().firstOrNull { it.id == pid } }
    if (prov == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Provider tidak ditemukan", color = p.muted)
        }
        return
    }
    var editName by remember { mutableStateOf(false) }
    var editBase by remember { mutableStateOf(false) }
    var editKey by remember { mutableStateOf(false) }
    var typeOpen by remember { mutableStateOf(false) }
    var addModel by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize().navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionLabel("Koneksi")
            GroupCard {
                NavRow("Nama provider", value = prov.name, showDivider = true, onClick = { editName = true })
                NavRow("Jenis URL", value = typeLabel(prov.apiType), showDivider = true, onClick = { typeOpen = true })
                NavRow("Base URL", value = prov.baseUrl, showDivider = true, onClick = { editBase = true })
                NavRow(
                    "API key",
                    subtitle = if (prov.requiresKey) "Terenkripsi di perangkat ini" else "Tidak wajib",
                    value = when {
                        state.apiKey.isBlank() && !prov.requiresKey -> "Tidak wajib"
                        state.apiKey.isBlank() -> "Belum diisi"
                        else -> maskKey(state.apiKey)
                    },
                    onClick = {
                        state.selectProvider(pid)
                        editKey = true
                    }
                )
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("MODEL", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = p.muted, modifier = Modifier.weight(1f))
                Text(prov.models.size.toString(), fontSize = 11.5.sp, color = p.muted)
            }
            GroupCard {
                if (prov.models.isEmpty()) {
                    Text(
                        "Belum ada model. Tekan Muat model untuk mengambil daftar dari provider, atau tambah manual.",
                        fontSize = 13.sp, lineHeight = 19.sp, color = p.muted,
                        modifier = Modifier.padding(16.dp)
                    )
                } else {
                    for ((i, m) in prov.models.withIndex()) {
                        ModelRow(
                            model = m,
                            showDivider = i < prov.models.size - 1,
                            onVisible = { state.setModelVisible(pid, m.name, it) },
                            onTest = { state.testModel(pid, m.name) },
                            onRemove = { state.removeModel(pid, m.name) }
                        )
                    }
                }
            }
        }
        item {
            val busy = state.fetchingModels.isNotBlank() || state.modelTestStatus.isNotBlank()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { state.fetchModels(pid) },
                    enabled = !busy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Muat model", fontSize = 13.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { state.testAllModels(pid) },
                    enabled = !busy && prov.models.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Uji semua", fontSize = 13.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { addModel = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Manual", fontSize = 13.sp, maxLines = 1)
                }
            }
            val status = state.fetchingModels.ifBlank { state.modelTestStatus }
            if (status.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(status, fontSize = 12.sp, color = p.accent, modifier = Modifier.padding(horizontal = 4.dp))
            }
        }
        item {
            Text(
                "Model dengan sakelar mati tidak muncul di pemilih model, tetapi tetap tersimpan.",
                fontSize = 12.5.sp, lineHeight = 19.sp, color = p.muted,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }

    if (editName) TextEditDialog("Nama provider", prov.name, { editName = false }) {
        state.setProviderName(pid, it); editName = false
    }
    if (editBase) TextEditDialog("Base URL", prov.baseUrl, { editBase = false }) {
        state.setProviderBase(pid, it); editBase = false
    }
    if (editKey) TextEditDialog("API key", state.apiKey, { editKey = false }, secret = true) {
        state.setKeyField(it); editKey = false
    }
    if (typeOpen) TypeDialog(prov.apiType, { typeOpen = false }) {
        state.setProviderType(pid, it); typeOpen = false
    }
    if (addModel) TextEditDialog("Nama model", "", { addModel = false }) {
        state.addModel(pid, it)
        addModel = false
        // duplikat / kosong: dialog ditutup tanpa perubahan
    }
}

@Composable
private fun ModelRow(
    model: ModelConfig,
    showDivider: Boolean,
    onVisible: (Boolean) -> Unit,
    onTest: () -> Unit,
    onRemove: () -> Unit
) {
    val p = ai()
    val status = when (model.ok) {
        true -> "ok · " + model.ms + " ms"
        false -> model.note.ifBlank { "gagal" }
        null -> "belum diuji"
    }
    val statusColor = when (model.ok) {
        true -> p.ok
        false -> p.err
        null -> p.muted
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    model.name, fontSize = 13.5.sp, fontWeight = FontWeight.Medium,
                    color = if (model.visible) p.ink else p.muted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(status, fontSize = 10.5.sp, color = statusColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = onTest) {
                Text("Tes", fontSize = 12.sp, color = p.accent)
            }
            Switch(
                checked = model.visible,
                onCheckedChange = onVisible,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = p.accent,
                    uncheckedThumbColor = p.muted,
                    uncheckedTrackColor = p.fill2,
                    uncheckedBorderColor = Color.Transparent
                ),
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Box(Modifier.size(30.dp).clip(CircleShape).clickable(onClick = onRemove), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Close, contentDescription = "Hapus model", tint = p.muted.copy(alpha = 0.7f), modifier = Modifier.size(14.dp))
            }
        }
        if (showDivider) HorizontalDivider(color = p.hair, modifier = Modifier.padding(start = 16.dp))
    }
}

@Composable
private fun TextEditDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    secret: Boolean = false,
    onSave: (String) -> Unit
) {
    val p = ai()
    var text by remember { mutableStateOf(initial) }
    var reveal by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = p.surface,
        title = { Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
        text = {
            AiTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = title,
                singleLine = true,
                secret = secret,
                reveal = reveal,
                keyboardType = if (secret) KeyboardType.Password else KeyboardType.Text,
                trailing = if (secret) {
                    { ActionText(if (reveal) "Sembunyi" else "Lihat") { reveal = !reveal } }
                } else null
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text.trim()) }) {
                Text("Simpan", color = p.accent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = p.muted) } }
    )
}

@Composable
private fun TypeDialog(current: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val p = ai()
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = p.surface,
        title = { Text("Jenis URL", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
        text = {
            Column {
                for ((value, label) in TYPE_LABELS) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .clickable { onPick(value) }.padding(horizontal = 10.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(label, fontSize = 14.5.sp, color = p.ink, modifier = Modifier.weight(1f))
                        if (value == current) Icon(Icons.Rounded.Check, contentDescription = null, tint = p.accent, modifier = Modifier.size(17.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup", color = p.muted) } }
    )
}

@Composable
private fun AddProviderDialog(state: ChatState, onDismiss: () -> Unit, onAdded: (String) -> Unit) {
    val p = ai()
    var name by remember { mutableStateOf("Provider baru") }
    var base by remember { mutableStateOf("https://") }
    var type by remember { mutableStateOf("openai") }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = p.surface,
        title = { Text("Tambah provider", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink) },
        text = {
            Column {
                AiTextField(value = name, onValueChange = { name = it }, placeholder = "Nama provider", singleLine = true)
                Spacer(Modifier.height(10.dp))
                AiTextField(value = base, onValueChange = { base = it }, placeholder = "Base URL", singleLine = true, keyboardType = KeyboardType.Uri)
                Spacer(Modifier.height(12.dp))
                Text("Jenis URL", fontSize = 12.sp, color = p.muted)
                Spacer(Modifier.height(6.dp))
                Column {
                    for ((value, label) in TYPE_LABELS) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .clickable { type = value }.padding(horizontal = 6.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(17.dp).clip(CircleShape)
                                    .background(if (type == value) p.accent else p.fill),
                                contentAlignment = Alignment.Center
                            ) {
                                if (type == value) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(label, fontSize = 13.sp, color = p.ink)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val id = state.addProvider(name.trim().ifBlank { "Provider" }, base.trim(), type)
                onAdded(id)
            }) { Text("Tambah", color = p.accent, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = p.muted) } }
    )
}
