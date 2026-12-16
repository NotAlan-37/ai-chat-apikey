package project.alan.aichat

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun CircleIconButton(
    icon: ImageVector,
    desc: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color = ai().ink,
    size: Dp = 40.dp
) {
    val p = ai()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, tween(120), label = "iconPress")
    val bg by animateColorAsState(if (pressed && enabled) p.fill else Color.Transparent, tween(140), label = "iconBg")
    Box(
        Modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon, contentDescription = desc,
            tint = if (enabled) tint else p.muted.copy(alpha = 0.5f),
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
fun SendButton(enabled: Boolean, streaming: Boolean, onClick: () -> Unit) {
    val p = ai()
    val active = enabled || streaming
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        when {
            pressed && active -> 0.92f
            active -> 1f
            else -> 0.94f
        },
        tween(150),
        label = "sendScale"
    )
    val bg by animateColorAsState(
        when {
            streaming -> p.ink
            enabled -> p.accent
            else -> p.fill2
        },
        tween(220),
        label = "sendBg"
    )
    val fg by animateColorAsState(
        when {
            streaming -> p.bg
            enabled -> Color.White
            else -> p.muted
        },
        tween(220),
        label = "sendFg"
    )
    Box(
        Modifier
            .size(38.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                shadowElevation = if (active) 9.dp.toPx() else 0f
                shape = CircleShape
                clip = true
                spotShadowColor = p.accent
                ambientShadowColor = p.accent
            }
            .background(bg)
            .clickable(
                enabled = active,
                role = Role.Button,
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (streaming) {
            CircularProgressIndicator(
                modifier = Modifier.size(34.dp),
                color = fg.copy(alpha = 0.4f),
                strokeWidth = 1.4.dp
            )
        }
        Crossfade(targetState = streaming, animationSpec = tween(180), label = "sendIcon") { stop ->
            Icon(
                imageVector = ImageVector.vectorResource(
                    if (stop) R.drawable.ic_bloom_stop else R.drawable.ic_bloom_send
                ),
                contentDescription = if (stop) "Hentikan jawaban" else "Kirim pesan",
                tint = fg,
                modifier = Modifier.size(if (stop) 13.dp else 20.dp)
            )
        }
    }
}

@Composable
fun TypingDots() {
    val p = ai()
    val t = rememberInfiniteTransition(label = "typing")
    val phase by t.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(1150, easing = LinearEasing), RepeatMode.Restart),
        label = "phase"
    )
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until 3) {
            val local = ((phase - i * 0.22f) % 1f + 1f) % 1f
            val a = 0.3f + 0.7f * ((sin((local * 2.0 * PI) - PI / 2) + 1.0) / 2.0).toFloat()
            Box(
                Modifier.size(6.dp).graphicsLayer {
                    alpha = a
                    translationY = -3f * a
                }.background(p.accent, CircleShape)
            )
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    val p = ai()
    Text(
        text.uppercase(),
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.0.sp,
        color = p.muted,
        modifier = modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp)
    )
}

@Composable
fun GroupCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val p = ai()
    Surface(
        color = p.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, p.hair),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(content = content)
    }
}

@Composable
fun NavRow(
    title: String,
    subtitle: String? = null,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    showChevron: Boolean = true,
    showDivider: Boolean = false,
    danger: Boolean = false,
    valueColor: Color? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val p = ai()
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.bloomClickable(pressedScale = 0.985f, onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    color = if (danger) p.err else p.ink,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(3.dp))
                    Text(subtitle, fontSize = 12.sp, lineHeight = 16.sp, color = p.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (value != null) {
                Text(
                    value, fontSize = 13.5.sp, color = valueColor ?: p.muted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 175.dp).padding(start = 12.dp)
                )
            }
            if (trailing != null) trailing()
            if (onClick != null && showChevron) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    ImageVector.vectorResource(R.drawable.ic_bloom_chevron_right),
                    contentDescription = null,
                    tint = p.muted.copy(alpha = 0.7f),
                    modifier = Modifier.size(17.dp)
                )
            }
        }
        if (showDivider) HorizontalDivider(color = p.hair, modifier = Modifier.padding(start = 16.dp))
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String? = null, checked: Boolean, onCheckedChange: (Boolean) -> Unit, showDivider: Boolean = false) {
    val p = ai()
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = p.ink)
                if (subtitle != null) {
                    Spacer(Modifier.height(3.dp))
                    Text(subtitle, fontSize = 12.sp, lineHeight = 16.sp, color = p.muted)
                }
            }
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = p.accent,
                    uncheckedThumbColor = p.surface,
                    uncheckedTrackColor = p.fill2,
                    uncheckedBorderColor = p.fill2
                )
            )
        }
        if (showDivider) HorizontalDivider(color = p.hair, modifier = Modifier.padding(start = 16.dp))
    }
}

@Composable
fun DestructiveRow(text: String, onClick: () -> Unit) {
    val p = ai()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(if (pressed) p.errBg else Color.Transparent, tween(140), label = "destructiveBg")
    val scale = rememberBloomPress(interaction, 0.98f)
    Box(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(role = Role.Button, interactionSource = interaction, indication = null, onClick = onClick)
            .padding(vertical = 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = p.err)
    }
}

@Composable
fun AiTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 6,
    secret: Boolean = false,
    reveal: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Default,
    onSend: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val p = ai()
    val focus = LocalFocusManager.current
    val colors = TextFieldDefaults.colors(
        focusedContainerColor = p.fill,
        unfocusedContainerColor = p.fill,
        disabledContainerColor = p.fill,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        cursorColor = p.accent,
        focusedTextColor = p.ink,
        unfocusedTextColor = p.ink
    )
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, color = p.muted, fontSize = 15.sp) },
        textStyle = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, color = p.ink),
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        shape = RoundedCornerShape(16.dp),
        colors = colors,
        visualTransformation = if (secret && !reveal) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(
            onDone = { focus.clearFocus() },
            onSend = { onSend?.invoke() }
        ),
        trailingIcon = trailing
    )
}

@Composable
fun PillChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val p = ai()
    val bg by animateColorAsState(if (selected) p.accent else p.fill, tween(200), label = "pillBg")
    val fg by animateColorAsState(if (selected) Color.White else p.ink2, tween(200), label = "pillFg")
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .bloomClickable(pressedScale = 0.95f, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        Text(
            text,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StatusPill(text: String, ok: Boolean) {
    val p = ai()
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(if (ok) p.okBg else p.fill).padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(text, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = if (ok) p.ok else p.muted)
    }
}

@Composable
fun ActionText(text: String, onClick: () -> Unit) {
    val p = ai()
    TextButton(onClick = onClick, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 4.dp)) {
        Text(text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = p.muted)
    }
}

@Composable
fun ScreenHeader(title: String, onBack: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    val p = ai()
    Column(Modifier.fillMaxWidth().background(p.bg)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleIconButton(ImageVector.vectorResource(R.drawable.ic_bloom_back), "Kembali", onClick = onBack)
            Spacer(Modifier.width(2.dp))
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = p.ink, modifier = Modifier.weight(1f))
            trailing()
        }
    }
}

fun maskKey(k: String): String = when {
    k.isBlank() -> ""
    k.length <= 8 -> "••••••"
    else -> k.take(4) + "••••••" + k.takeLast(4)
}
