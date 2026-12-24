package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.senjaBackdrop

data class AppLoadingState(
    val progress: Float = 0f,
    val statusText: String = "Initializing...",
    val isComplete: Boolean = false
)

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun LoadingScreen(
    loadingState: AppLoadingState,
    onLoadingFinished: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    // Ensure smooth percentage animation without sudden jumps
    val animatedProgress by animateFloatAsState(
        targetValue = loadingState.progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "LoadingProgressAnimation"
    )

    // Smooth screen fade-out animation when loading finishes
    var screenAlphaTarget by remember { mutableFloatStateOf(1f) }
    val animatedScreenAlpha by animateFloatAsState(
        targetValue = screenAlphaTarget,
        animationSpec = tween(durationMillis = 200, easing = LinearEasing),
        finishedListener = {
            if (screenAlphaTarget == 0f) {
                onLoadingFinished()
            }
        },
        label = "ScreenFadeOutAnimation"
    )

    LaunchedEffect(loadingState.isComplete) {
        if (loadingState.isComplete) {
            screenAlphaTarget = 0f
        }
    }

    // Logo scale entry & subtle breathing pulse
    val infiniteTransition = rememberInfiniteTransition(label = "LogoPulse")
    val logoScalePulse by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "LogoScalePulse"
    )

    // Smooth 60 FPS spinner rotation
    val spinnerRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "SpinnerRotation"
    )

    val percentInt = (animatedProgress * 100).toInt().coerceIn(0, 100)

    Box(
        modifier = modifier
            .fillMaxSize()
            .senjaBackdrop()
            .graphicsLayer { alpha = animatedScreenAlpha }
            .testTag("loading_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp)
        ) {
            // App Logo with glowing aura and subtle pulse
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(110.dp)
                    .scale(logoScalePulse)
            ) {
                // Outer glowing aura gradient ring
                Box(
                    modifier = Modifier
                        .size(108.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFF22D3EE).copy(alpha = 0.35f),
                                    Color(0xFF00E5FF).copy(alpha = 0.15f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                // Inner Glassmorphism Icon Container
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(Color(0xCC121C28))
                        .border(
                            width = 1.5.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF22D3EE).copy(alpha = 0.8f),
                                    Color(0xFF00E5FF).copy(alpha = 0.5f)
                                )
                            ),
                            shape = CircleShape
                        )
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_app_icon_1785499371117),
                        contentDescription = "AuraAudio Logo",
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            // App Name & Tagline
            Text(
                text = "AuraAudio",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.SansSerif,
                color = Color.White,
                letterSpacing = 2.5.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "HIGH-FIDELITY MUSIC PLAYER",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF80808C),
                letterSpacing = 2.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(44.dp))

            // Smooth 60 FPS Custom Spinner
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(36.dp)
            ) {
                androidx.compose.foundation.Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = spinnerRotation }
                ) {
                    // Background Track
                    drawCircle(
                        color = Color(0xFF22222A),
                        style = Stroke(width = 3.dp.toPx())
                    )
                    // Rotating Arc Accent
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xFF22D3EE),
                                Color(0xFF00E5FF)
                            )
                        ),
                        startAngle = 0f,
                        sweepAngle = 270f,
                        useCenter = false,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Dynamic Loading Status Text with Crossfade
            AnimatedContent(
                targetState = loadingState.statusText,
                transitionSpec = {
                    fadeIn(animationSpec = tween(280)) + scaleIn(initialScale = 0.96f) with
                            fadeOut(animationSpec = tween(220))
                },
                label = "StatusTextTransition"
            ) { targetText ->
                Text(
                    text = targetText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.SansSerif,
                    color = Color(0xFFCCCCCC),
                    letterSpacing = 0.5.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Bottom Progress Bar & Percentage
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 52.dp)
        ) {
            // Rounded Smooth Progress Bar Track
            Box(
                modifier = Modifier
                    .width(220.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color(0xCC1B2A3A))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedProgress)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xFFFB923C),
                                    Color(0xFF22D3EE),
                                    Color(0xFF00E5FF)
                                )
                            )
                        )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Percentage readout
            Text(
                text = "$percentInt%",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFF80808C),
                letterSpacing = 1.sp
            )
        }
    }
}
