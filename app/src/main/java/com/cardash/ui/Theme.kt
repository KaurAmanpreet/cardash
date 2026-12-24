package com.cardash.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Midnight blue theme. */
object C {
    val Bg = Color(0xFF000000)
    val Card = Color(0xFF0C1014)
    val Card2 = Color(0xFF151A21)
    val Line = Color(0xFF232A33)
    val Accent = Color(0xFF0B5CFF)
    val AccentDeep = Color(0xFF07245E)
    val AccentSoft = Color(0xFFD6E4FF)
    val AccentIcon = Color(0xFF7FB0FF)
    val Muted = Color(0xFF8B97A6)
    val Mint = Color(0xFF7DFFCF)
    val Warn = Color(0xFFFFB020)
    val WarnInk = Color(0xFF3A2600)
    val Ice = Color(0xFF9FE0FF)
    val Danger = Color(0xFFFF6B6B)
    val White = Color.White
}

val skyShadow = Shadow(Color(0x88000000), Offset(0f, 2f), 8f)

@Composable
fun T(
    text: String,
    size: TextUnit = 14.sp,
    color: Color = C.White,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    shadow: Boolean = false,
    lineHeight: TextUnit = TextUnit.Unspecified,
) {
    Text(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            color = color,
            fontSize = size,
            fontWeight = weight,
            lineHeight = lineHeight,
            shadow = if (shadow) skyShadow else null,
        ),
    )
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    color: Color = C.Card,
    radius: Dp = 20.dp,
    pad: Dp = 14.dp,
    onClick: (() -> Unit)? = null,
    backdrop: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    var m = modifier.clip(RoundedCornerShape(radius)).background(color)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Box(m) {
        backdrop?.invoke(this)
        Box(Modifier.padding(pad), content = content)
    }
}

@Composable
fun Centered(modifier: Modifier, content: @Composable BoxScope.() -> Unit) =
    Box(modifier, contentAlignment = Alignment.Center, content = content)
