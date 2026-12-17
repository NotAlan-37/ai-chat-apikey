package project.alan.aichat

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Floating menu matching the supplied prototype popover tokens. */
@Composable
fun BloomPopover(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val p = ai()
    // Bayangan elevasi Material pada DropdownMenu menghasilkan blob gelap ganda di bawah menu
    // (terutama di atas bubble chat). Popover Bloom dibuat datar: kartu surface + hairline border,
    // tanpa shadowElevation, supaya bayangannya bersih dan konsisten di tema terang maupun gelap.
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        containerColor = p.surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, p.hair)
    ) {
        content()
    }
}

@Composable
fun BloomPopoverItem(
    iconRes: Int,
    label: String,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val p = ai()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(120), label = "popoverPress")
    val bg by animateColorAsState(
        if (pressed) (if (danger) p.errBg else p.fill) else Color.Transparent,
        tween(140),
        label = "popoverBg"
    )
    val tint by animateColorAsState(
        if (pressed) (if (danger) p.err else p.accent) else (if (danger) p.err else p.muted),
        tween(140),
        label = "popoverTint"
    )
    Row(
        Modifier
            .widthIn(min = 190.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(11.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(17.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            label,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (danger) p.err else p.ink,
            maxLines = 1
        )
    }
}

@Composable
fun BloomSheetHandle() {
    val p = ai()
    Box(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(width = 36.dp, height = 4.dp).clip(CircleShape).background(p.fill2))
    }
}
