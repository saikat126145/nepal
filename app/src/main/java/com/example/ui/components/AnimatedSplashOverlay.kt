package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AmberGold
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.NavyLight
import com.example.ui.theme.RoyalNavy
import com.example.util.I18n
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lightweight RailOne-style opening splash overlay:
 * 1) 0.6s smooth zoom + fade-in of custom logo, title, and subtitle
 * 2) ~1.2s hold
 * 3) Smooth fade-out reveal into the dashboard / PIN unlock screen underneath
 */
@Composable
fun AnimatedSplashOverlay(
    onFinished: () -> Unit,
) {
    val bn = I18n.bn
    val contentAlpha = remember { Animatable(0f) }
    val contentScale = remember { Animatable(0.78f) }
    val subtitleAlpha = remember { Animatable(0f) }
    val overlayAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        coroutineScope {
            launch {
                contentAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
                )
            }
            launch {
                contentScale.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
                )
            }
            launch {
                delay(180L)
                subtitleAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                )
            }
        }
        delay(1200L)
        overlayAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        )
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha.value }
            .background(
                Brush.verticalGradient(
                    colors = listOf(RoyalNavy, DeepNavy, Color(0xFF0A192F))
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp)
            .testTag("animated_splash_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        // Subtle radial ambient glow behind the emblem
        Box(
            modifier = Modifier
                .size(240.dp)
                .graphicsLayer {
                    alpha = contentAlpha.value * 0.45f
                    scaleX = contentScale.value
                    scaleY = contentScale.value
                }
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            AmberGold.copy(alpha = 0.28f),
                            Color.Transparent,
                        )
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = NavyLight,
                border = BorderStroke(2.5.dp, AmberGold.copy(alpha = 0.85f)),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .size(118.dp)
                    .graphicsLayer {
                        alpha = contentAlpha.value
                        scaleX = contentScale.value
                        scaleY = contentScale.value
                    },
            ) {
                Image(
                    painter = painterResource(id = R.drawable.logo),
                    contentDescription = bn.appTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                )
            }

            Spacer(Modifier.height(22.dp))

            Text(
                text = bn.appTitle,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = AmberGold,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    alpha = contentAlpha.value
                    scaleX = 0.94f + (0.06f * contentScale.value)
                    scaleY = 0.94f + (0.06f * contentScale.value)
                },
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = bn.appSubtitle,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.88f),
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    alpha = subtitleAlpha.value
                },
            )
        }
    }
}
