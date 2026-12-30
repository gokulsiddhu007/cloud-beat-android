package com.cloudbeat.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import kotlin.math.abs

private val ArtworkPalettes = listOf(
    Pair(Color(0xFFFA2D48), Color(0xFF8C1427)),
    Pair(Color(0xFF5E5CE6), Color(0xFF2B2870)),
    Pair(Color(0xFFFF375F), Color(0xFF7D1935)),
    Pair(Color(0xFF0A84FF), Color(0xFF003B73)),
    Pair(Color(0xFFFF9F0A), Color(0xFF7C3E00)),
    Pair(Color(0xFFBF5AF2), Color(0xFF4B1D6E)),
    Pair(Color(0xFF30D158), Color(0xFF0B5D27)),
    Pair(Color(0xFF64D2FF), Color(0xFF0C4A6E))
)

fun artworkAccentColor(seed: String): Color {
    val index = abs(seed.hashCode()) % ArtworkPalettes.size
    return ArtworkPalettes[index].first
}

fun artworkGradient(seed: String): Brush {
    val index = abs(seed.hashCode()) % ArtworkPalettes.size
    val (top, bottom) = ArtworkPalettes[index]
    return Brush.linearGradient(colors = listOf(top, bottom))
}

@Composable
fun TrackArtwork(
    imageUrl: String?,
    seed: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
    iconSize: Dp = 24.dp
) {
    val gradient = remember(seed) { artworkGradient(seed) }
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .clip(shape)
            .background(gradient),
        contentAlignment = Alignment.Center
    ) {
        if (!imageUrl.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = imageUrl,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                error = {
                    FallbackArtworkIcon(iconSize = iconSize)
                },
                loading = {
                    FallbackArtworkIcon(iconSize = iconSize)
                }
            )
        } else {
            FallbackArtworkIcon(iconSize = iconSize)
        }
    }
}

@Composable
private fun FallbackArtworkIcon(iconSize: Dp) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.88f),
            modifier = Modifier.size(iconSize)
        )
    }
}
