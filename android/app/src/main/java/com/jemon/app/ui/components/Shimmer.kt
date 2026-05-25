package com.jemon.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jemon.app.ui.theme.JemonTheme

@Composable
fun shimmerBrush(): Brush {
    val base = MaterialTheme.colorScheme.surfaceContainer
    val highlight = MaterialTheme.colorScheme.surfaceContainerHigh
    val colors = listOf(base, highlight, base)

    val transition = rememberInfiniteTransition(label = "shimmer")
    val translate by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer-translate",
    )

    return Brush.linearGradient(
        colors = colors,
        start = androidx.compose.ui.geometry.Offset(translate - 500, 0f),
        end = androidx.compose.ui.geometry.Offset(translate, 0f),
    )
}

@Composable
fun ShimmerBox(
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 4.dp,
) {
    Box(
        modifier = modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(cornerRadius))
            .background(shimmerBrush()),
    )
}

@Composable
fun ShimmerLine(
    height: Dp = 14.dp,
    widthFraction: Float = 1f,
    cornerRadius: Dp = 4.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .clip(RoundedCornerShape(cornerRadius))
            .background(shimmerBrush()),
    )
}

@Composable
fun VideoLibraryCardSkeleton(modifier: Modifier = Modifier) {
    val sp = JemonTheme.spacing
    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(sp.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(width = 96.dp, height = 72.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(shimmerBrush()),
            )
            Column(
                modifier = Modifier
                    .padding(start = sp.md)
                    .fillMaxWidth(),
            ) {
                ShimmerLine(widthFraction = 0.65f)
                Box(Modifier.height(sp.sm))
                ShimmerLine(widthFraction = 0.4f, height = 12.dp)
            }
        }
    }
}

@Composable
fun MomentResultRowSkeleton(modifier: Modifier = Modifier) {
    val sp = JemonTheme.spacing
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = sp.md, vertical = sp.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(width = 80.dp, height = 56.dp)
                .clip(MaterialTheme.shapes.small)
                .background(shimmerBrush()),
        )
        Column(
            modifier = Modifier
                .padding(start = sp.md)
                .fillMaxWidth(),
        ) {
            ShimmerLine(widthFraction = 0.7f)
            Box(Modifier.height(sp.xs))
            ShimmerLine(widthFraction = 0.3f, height = 12.dp)
        }
    }
}

@Composable
fun SegmentRowSkeleton(modifier: Modifier = Modifier) {
    val sp = JemonTheme.spacing
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = sp.md, vertical = sp.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(width = 72.dp, height = 48.dp)
                .clip(MaterialTheme.shapes.small)
                .background(shimmerBrush()),
        )
        Column(
            modifier = Modifier
                .padding(start = sp.md)
                .fillMaxWidth(),
        ) {
            ShimmerLine(widthFraction = 0.4f, height = 12.dp)
        }
    }
}

@Composable
fun HeroThumbnailSkeleton(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(220.dp)
            .background(shimmerBrush()),
    )
}
