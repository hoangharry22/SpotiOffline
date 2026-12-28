package com.spotioffline.core.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

/** A click that shrinks the element slightly while held, with no ripple - the app's press feedback. */
fun Modifier.pressScale(scale: Float = 0.96f, onClick: () -> Unit): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val current by animateFloatAsState(if (pressed) scale else 1f, label = "pressScale")
    this
        .graphicsLayer { scaleX = current; scaleY = current }
        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
}
