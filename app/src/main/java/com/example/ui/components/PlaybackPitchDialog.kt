package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import java.util.Locale

@Composable
fun PlaybackPitchDialog(
    currentPitch: Float,
    onPitchSelected: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    var tempPitch by remember(currentPitch) { mutableFloatStateOf(currentPitch) }

    val presetPitches = remember {
        listOf(0.75f, 0.85f, 0.90f, 0.95f, 1.0f, 1.05f, 1.10f, 1.15f, 1.25f, 1.5f)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardSurface,
        titleContentColor = TextPrimary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(PrimaryPurple.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = PrimaryPurpleGlow,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = "Atur Pitch Audio",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val formattedPitch = String.format(Locale.US, "%.2f", tempPitch).removeSuffix("0").removeSuffix(".0")
                val pitchLabel = if (tempPitch == 1.0f) "1.0× (Normal)" else "${formattedPitch}×"

                Text(
                    text = pitchLabel,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = if (tempPitch == 1.0f) TextPrimary else PrimaryPurpleGlow,
                        fontSize = 28.sp
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Slider pitch adjustment (0.50x to 2.00x)
                Slider(
                    value = tempPitch,
                    onValueChange = { newValue ->
                        val rounded = (Math.round(newValue * 20) / 20f).coerceIn(0.5f, 2.0f)
                        tempPitch = rounded
                        onPitchSelected(rounded)
                    },
                    valueRange = 0.5f..2.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = PrimaryPurpleGlow,
                        activeTrackColor = PrimaryPurple,
                        inactiveTrackColor = BorderSubtle
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pitch_dialog_slider")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "0.50×", style = MaterialTheme.typography.labelSmall.copy(color = TextMuted))
                    Text(text = "1.0× Normal", style = MaterialTheme.typography.labelSmall.copy(color = TextMuted))
                    Text(text = "2.00×", style = MaterialTheme.typography.labelSmall.copy(color = TextMuted))
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Quick Preset Chips Grid
                Text(
                    text = "Pilih Preset Pitch:",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = TextSecondary,
                        fontWeight = FontWeight.Medium
                    ),
                    modifier = Modifier.align(Alignment.Start)
                )

                Spacer(modifier = Modifier.height(8.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                ) {
                    items(presetPitches) { pitchVal ->
                        val isSelected = Math.abs(tempPitch - pitchVal) < 0.01f
                        val label = if (pitchVal == 1.0f) "Normal" else String.format(Locale.US, "%.2f", pitchVal).removeSuffix("0").removeSuffix(".0") + "×"

                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    tempPitch = pitchVal
                                    onPitchSelected(pitchVal)
                                },
                            color = if (isSelected) PrimaryPurpleGlow.copy(alpha = 0.3f) else Color.White.copy(alpha = 0.06f),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isSelected) PrimaryPurpleGlow else Color.Transparent
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (isSelected) PrimaryPurpleGlow else TextPrimary,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 11.sp
                                    )
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple)
            ) {
                Text("Selesai", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    tempPitch = 1.0f
                    onPitchSelected(1.0f)
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = TextSecondary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset Pitch", color = TextSecondary)
                }
            }
        }
    )
}
