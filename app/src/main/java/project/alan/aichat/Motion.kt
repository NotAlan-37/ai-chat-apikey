package project.alan.aichat

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/** Shared tactile feedback for custom clickable surfaces. */
@Composable
fun rememberBloomPress(interaction: MutableInteractionSource, pressedScale: Float = 0.97f): Float {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = tween(120),
        label = "bloomPress"
    )
    return scale
}

@Composable
fun Modifier.bloomClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    onClick: () -> Unit
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberBloomPress(interaction, pressedScale)
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }.clickable(
        interactionSource = interaction,
        indication = null,
        enabled = enabled,
        onClick = onClick
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.bloomCombinedClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.98f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit = {}
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberBloomPress(interaction, pressedScale)
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }.combinedClickable(
        interactionSource = interaction,
        indication = null,
        enabled = enabled,
        onLongClick = onLongClick,
        onClick = onClick
    )
}
