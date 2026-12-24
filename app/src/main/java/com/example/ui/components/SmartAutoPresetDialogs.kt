package com.example.ui.components

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EarCalibrationResult
import com.example.data.getFormattedBadge
import com.example.model.EqPreset
import com.example.player.AudioOutputDeviceModel
import com.example.ui.theme.*

/**
 * 1. Bottom Sheet saat Perangkat Baru Terdeteksi
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewDeviceDetectedBottomSheet(
    device: AudioOutputDeviceModel,
    onDismiss: () -> Unit,
    onDecision: (choice: String, rememberChoice: Boolean) -> Unit
) {
    var rememberChoice by remember { mutableStateOf(true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CardSurfaceElevated,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(PrimaryPurpleGlow.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Headphones,
                    contentDescription = null,
                    tint = NeonCyan,
                    modifier = Modifier.size(32.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Perangkat Baru Terdeteksi",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = device.getFormattedBadge(),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    color = NeonPink
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Gunakan preset khusus untuk perangkat ini agar kualitas suara maksimal?",
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { rememberChoice = !rememberChoice }
                    .padding(vertical = 6.dp)
            ) {
                Checkbox(
                    checked = rememberChoice,
                    onCheckedChange = { rememberChoice = it },
                    colors = CheckboxDefaults.colors(checkedColor = NeonCyan, checkmarkColor = AmoledBackground)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Ingat pilihan saya untuk perangkat ini",
                    style = MaterialTheme.typography.bodySmall.copy(color = TextPrimary, fontWeight = FontWeight.Medium)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = { onDecision("flat", rememberChoice) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurpleGlow)
            ) {
                Text("Gunakan Flat / Neutral", color = TextPrimary, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = { onDecision("preset", rememberChoice) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan)
            ) {
                Text("Buat Preset Baru", color = NeonCyan, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(8.dp))

            TextButton(
                onClick = { onDecision("later", false) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Nanti Saja", color = TextMuted)
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

/**
 * 2. Auto Learn AI Suggestion Dialog
 */
@Composable
fun AutoLearnSuggestionDialog(
    deviceName: String,
    presetName: String,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = LosslessGold, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("AI Smart Auto-Learn", color = TextPrimary, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Text(
                text = "Kami melihat Anda selalu menggunakan pengaturan EQ ini saat memakai $deviceName.\n\nSimpan sebagai preset otomatis untuk perangkat ini?",
                color = TextSecondary,
                fontSize = 14.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onSave,
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan)
            ) {
                Text("Simpan Preset", color = TextPrimary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Nanti", color = TextMuted)
            }
        },
        containerColor = CardSurfaceElevated,
        shape = RoundedCornerShape(20.dp)
    )
}

/**
 * 3. Auto Ear Calibration Dialog (15 detik Wizard)
 */
@Composable
fun AutoEarCalibrationDialog(
    deviceName: String,
    onDismiss: () -> Unit,
    onComplete: (EarCalibrationResult) -> Unit
) {
    var step by remember { mutableIntStateOf(1) } // 1: Bass, 2: Mid/Voice, 3: Treble

    var bassChoice by remember { mutableIntStateOf(0) } // -1: Kurang, 0: Pas, 1: Terlalu Banyak
    var midChoice by remember { mutableIntStateOf(0) }  // -1: Kurang Jelas, 0: Pas, 1: Terlalu Tajam
    var trebleChoice by remember { mutableIntStateOf(0) } // -1: Kurang, 0: Pas, 1: Terlalu Tajam

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.GraphicEq, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("Kalibrasi Audio Otomatis", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Proses 15 Detik • $deviceName", color = TextSecondary, fontSize = 11.sp)
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                LinearProgressIndicator(
                    progress = { step / 3f },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = NeonPink,
                    trackColor = BorderSubtle
                )

                Spacer(modifier = Modifier.height(16.dp))

                when (step) {
                    1 -> {
                        Text("Langkah 1/3: Karakter Bass & Sub-Bass", color = TextPrimary, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Bagaimana kedalaman dan dentuman bass pada perangkat ini saat diputar?", color = TextSecondary, fontSize = 13.sp)

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CalibrationOptionChip("Kurang", bassChoice == -1) { bassChoice = -1 }
                            CalibrationOptionChip("Pas", bassChoice == 0) { bassChoice = 0 }
                            CalibrationOptionChip("Terlalu Banyak", bassChoice == 1) { bassChoice = 1 }
                        }
                    }
                    2 -> {
                        Text("Langkah 2/3: Kejernihan Vokal & Mid", color = TextPrimary, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Bagaimana artikulasi dan kejelasan vokal penyanyi?", color = TextSecondary, fontSize = 13.sp)

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CalibrationOptionChip("Kurang Jelas", midChoice == -1) { midChoice = -1 }
                            CalibrationOptionChip("Pas", midChoice == 0) { midChoice = 0 }
                            CalibrationOptionChip("Terlalu Tajam", midChoice == 1) { midChoice = 1 }
                        }
                    }
                    3 -> {
                        Text("Langkah 3/3: Detail Treble & Highs", color = TextPrimary, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Bagaimana tingkat kejernihan nada tinggi dan simbal?", color = TextSecondary, fontSize = 13.sp)

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CalibrationOptionChip("Kurang", trebleChoice == -1) { trebleChoice = -1 }
                            CalibrationOptionChip("Pas", trebleChoice == 0) { trebleChoice = 0 }
                            CalibrationOptionChip("Terlalu Tajam", trebleChoice == 1) { trebleChoice = 1 }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (step < 3) {
                        step++
                    } else {
                        onComplete(
                            EarCalibrationResult(
                                bassRating = bassChoice,
                                midRating = midChoice,
                                trebleRating = trebleChoice,
                                subBassRating = bassChoice,
                                voiceRating = midChoice
                            )
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan)
            ) {
                Text(if (step < 3) "Lanjut" else "Selesaikan Kalibrasi", color = TextPrimary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = {
                if (step > 1) step-- else onDismiss()
            }) {
                Text(if (step > 1) "Kembali" else "Batal", color = TextMuted)
            }
        },
        containerColor = CardSurfaceElevated,
        shape = RoundedCornerShape(20.dp)
    )
}

@Composable
private fun RowScope.CalibrationOptionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp)),
        color = if (selected) PrimaryPurpleGlow else CardSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) NeonPink else BorderSubtle)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding( horizontal = 4.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) TextPrimary else TextSecondary,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                )
            )
        }
    }
}

/**
 * 4. Quick Switcher Bottom Sheet
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickPresetSwitchBottomSheet(
    device: AudioOutputDeviceModel?,
    currentPreset: EqPreset,
    allPresets: List<EqPreset>,
    favoritePresetNames: Set<String>,
    onDismiss: () -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onCreateNew: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CardSurfaceElevated,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Ganti Preset Cepat",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = TextPrimary)
                    )
                    Text(
                        text = device?.getFormattedBadge() ?: "🔊 Speaker Mode",
                        style = MaterialTheme.typography.bodySmall.copy(color = NeonPink, fontWeight = FontWeight.SemiBold)
                    )
                }

                IconButton(onClick = onCreateNew) {
                    Icon(Icons.Default.AddCircleOutline, contentDescription = "Buat Baru", tint = NeonCyan)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Sort list: Favorites first, then pinned, then remaining
            val sortedPresets = remember(allPresets, favoritePresetNames) {
                allPresets.sortedWith(
                    compareByDescending<EqPreset> { favoritePresetNames.contains(it.name.lowercase()) || it.isFavorite }
                        .thenByDescending { it.isPinned }
                        .thenBy { it.name.lowercase() }
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(sortedPresets, key = { it.name }) { preset ->
                    val isSelected = preset.name.equals(currentPreset.name, ignoreCase = true)
                    val isFav = favoritePresetNames.contains(preset.name.lowercase()) || preset.isFavorite

                    Surface(
                        onClick = {
                            onSelectPreset(preset)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)),
                        color = if (isSelected) PrimaryPurpleGlow.copy(alpha = 0.25f) else CardSurface,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (isSelected) NeonCyan else BorderSubtle
                        )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = preset.getCategoryIcon(),
                                    contentDescription = null,
                                    tint = if (isSelected) NeonCyan else TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = preset.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) TextPrimary else TextSecondary
                                    )
                                )
                            }

                            IconButton(
                                onClick = { onToggleFavorite(preset.name) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (isFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "Favorit",
                                    tint = if (isFav) LosslessGold else TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

/**
 * 5. Status Badge Compact Component
 */
@Composable
fun SmartStatusBadge(
    device: AudioOutputDeviceModel?,
    currentPresetName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.clip(RoundedCornerShape(12.dp)),
        color = CardSurface,
        border = androidx.compose.foundation.BorderStroke(0.5.dp, BorderSubtle)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = device?.getFormattedBadge() ?: "🔊 Speaker HP",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, color = TextSecondary)
            )
            Text(
                text = " • ",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, color = TextMuted)
            )
            Text(
                text = currentPresetName,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, color = NeonCyan, fontWeight = FontWeight.Bold)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Default.Tune,
                contentDescription = "Ganti Preset",
                tint = NeonPink,
                modifier = Modifier.size(11.dp)
            )
        }
    }
}
