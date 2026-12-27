package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CelenaGold
import com.example.ui.theme.CelenaGoldAmber
import com.example.ui.theme.CelenaGoldDeep
import com.example.ui.theme.CelenaGoldLight
import com.example.ui.theme.DangerRed
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun VoiceOverlay(
    isListening: Boolean,
    isProcessing: Boolean,
    isSpeaking: Boolean,
    transcript: String,
    reply: String,
    onMicClick: () -> Unit,
    onClose: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "orb_transition")
    val pulse by infinite.animateFloat(
        initialValue = 0.92f,
        targetValue = if (isListening || isSpeaking || isProcessing) 1.12f else 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isListening || isSpeaking) 900 else 1900,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )
    val glowAlpha by infinite.animateFloat(
        initialValue = 0.28f,
        targetValue = if (isListening || isSpeaking) 0.62f else 0.44f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_glow"
    )

    val statusText = when {
        isListening -> stringResource(R.string.voice_listening)
        isProcessing -> stringResource(R.string.voice_thinking)
        isSpeaking -> stringResource(R.string.voice_speaking)
        else -> stringResource(R.string.voice_title)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelMedium,
                color = if (isListening || isSpeaking) CelenaGold else TextSecondary
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier.size(240.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val maxRadius = size.minDimension / 2f
                        // Outer volumetric halo
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    CelenaGold.copy(alpha = glowAlpha),
                                    CelenaGoldAmber.copy(alpha = glowAlpha * 0.45f),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = maxRadius * pulse
                            ),
                            radius = maxRadius * pulse,
                            center = center
                        )
                        // Subtle concentric ring
                        drawCircle(
                            color = CelenaGold.copy(alpha = glowAlpha * 0.55f),
                            radius = maxRadius * 0.72f * pulse,
                            center = center,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f)
                        )
                        // Main sculpted celestial orb
                        val orbRadius = maxRadius * 0.52f * pulse
                        drawCircle(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.0f to CelenaGoldLight,
                                    0.38f to CelenaGold,
                                    0.76f to CelenaGoldAmber,
                                    1.0f to CelenaGoldDeep
                                ),
                                center = Offset(center.x - orbRadius * 0.35f, center.y - orbRadius * 0.35f),
                                radius = orbRadius * 1.45f
                            ),
                            radius = orbRadius,
                            center = center
                        )
                    }
                    if (isProcessing) {
                        CircularProgressIndicator(
                            color = Color.Black,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (transcript.isNotBlank()) {
                        Text(
                            text = "« $transcript »",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    Text(
                        text = reply.ifBlank {
                            if (transcript.isBlank()) stringResource(R.string.voice_idle) else ""
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextPrimary,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isListening) CelenaGold else ObsidianSurface,
                    border = BorderStroke(1.dp, if (isListening) CelenaGold else HairlineBorder),
                    modifier = Modifier.size(68.dp)
                ) {
                    IconButton(
                        onClick = onMicClick,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("voice_mic_button")
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = stringResource(R.string.cd_dictate),
                            tint = if (isListening) Color.Black else TextPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = DangerRed,
                    modifier = Modifier.size(68.dp)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("voice_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close_voice),
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }
}
