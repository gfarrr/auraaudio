package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EqPreset
import com.example.ui.components.RealtimeSpectrumVisualizerLeaf
import com.example.ui.theme.*
import kotlin.math.abs
import kotlin.math.roundToInt

enum class PresetSortOption(val displayName: String) {
    DEFAULT("Default & Dipin"),
    NAME("Nama (A-Z)"),
    LAST_USED("Terakhir Digunakan")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun EqualizerScreen(
    currentPreset: EqPreset,
    bandGains: List<Float>,
    bassBoost: Int,
    trebleBoost: Int,
    isBitPerfect: Boolean,
    isPlaying: Boolean,
    fftBandsFlow: kotlinx.coroutines.flow.StateFlow<FloatArray>? = null,
    onFftVisibilityChange: ((Boolean) -> Unit)? = null,
    customPresets: List<EqPreset> = emptyList(),
    pinnedPresetNames: Set<String> = emptySet(),
    favoritePresetNames: Set<String> = emptySet(),
    selectedAudioDevice: com.example.player.AudioOutputDeviceModel? = null,
    onPresetSelect: (EqPreset) -> Unit,
    onBandGainChange: (index: Int, gainDb: Float) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onTrebleBoostChange: (Int) -> Unit,
    onBitPerfectChange: (Boolean) -> Unit,
    onSaveCustomPreset: (String) -> Unit = {},
    onUpdateCustomPresetGains: (String) -> Unit = {},
    onRenameCustomPreset: (oldName: String, newName: String) -> Unit = { _, _ -> },
    onDuplicatePreset: (EqPreset) -> Unit = {},
    onDeleteCustomPreset: (String) -> Unit = {},
    onTogglePinPreset: (String) -> Unit = {},
    onToggleFavoritePreset: (String) -> Unit = {},
    onStartEarCalibration: () -> Unit = {},
    onResetToFlat: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    // Dialog & BottomSheet States
    var showCreatePresetDialog by remember { mutableStateOf(false) }
    var showRenamePresetDialog by remember { mutableStateOf(false) }
    var presetToRename by remember { mutableStateOf<EqPreset?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var newPresetNameInput by remember { mutableStateOf("") }

    var selectedPresetForMenu by remember { mutableStateOf<EqPreset?>(null) }
    var presetToDelete by remember { mutableStateOf<EqPreset?>(null) }

    var selectedSortOption by remember { mutableStateOf(PresetSortOption.DEFAULT) }

    // Smart Volume Protection Check
    val peakBoost = remember(bandGains, bassBoost, trebleBoost) {
        val maxBand = bandGains.maxOrNull() ?: 0f
        maxBand + (bassBoost / 100f * 3.5f) + (trebleBoost / 100f * 4.5f)
    }
    val isVolumeProtected = peakBoost > 3.0f

    // Check if user changed band gains from active preset gains
    val isPresetModified = remember(currentPreset, bandGains) {
        val presetGains = currentPreset.bandGains
        if (presetGains.size != bandGains.size) true
        else {
            bandGains.indices.any { i ->
                abs((bandGains.getOrNull(i) ?: 0f) - (presetGains.getOrNull(i) ?: 0f)) > 0.05f
            }
        }
    }

    // Prepare all presets (built-in + custom) with updated pinned and favorite status
    val allPresets = remember(customPresets, pinnedPresetNames, favoritePresetNames, selectedSortOption) {
        val combined = (EqPreset.DEFAULT_PRESETS + customPresets).map { preset ->
            val isPinned = pinnedPresetNames.contains(preset.name.lowercase()) || preset.isPinned
            val isFav = favoritePresetNames.contains(preset.name.lowercase()) || preset.isFavorite
            preset.copy(isPinned = isPinned, isFavorite = isFav)
        }

        // Distinct by name
        val distinctMap = LinkedHashMap<String, EqPreset>()
        combined.forEach { p ->
            distinctMap[p.name.lowercase()] = p
        }
        val list = distinctMap.values.toList()

        when (selectedSortOption) {
            PresetSortOption.DEFAULT -> {
                list.sortedWith(
                    compareByDescending<EqPreset> { it.isFavorite }
                        .thenByDescending { it.isPinned }
                        .thenBy { it.name.lowercase() }
                )
            }
            PresetSortOption.NAME -> {
                list.sortedWith(
                    compareByDescending<EqPreset> { it.isFavorite }
                        .thenByDescending { it.isPinned }
                        .thenBy { it.name.lowercase() }
                )
            }
            PresetSortOption.LAST_USED -> {
                list.sortedWith(
                    compareByDescending<EqPreset> { it.isFavorite }
                        .thenByDescending { it.isPinned }
                        .thenByDescending { it.lastUsedTimestamp }
                )
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .verticalScroll(scrollState)
            .testTag("equalizer_screen")
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        // Header Title & Top Quick Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Equalizer",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                )
                Text(
                    text = "Pengaturan suara profesional & preset presisi",
                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Reset to Flat Quick Action
                IconButton(
                    onClick = onResetToFlat,
                    enabled = !isBitPerfect,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(CardSurfaceElevated)
                        .testTag("reset_flat_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Reset ke Flat",
                        tint = if (!isBitPerfect) NeonCyan else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = null,
                    tint = NeonCyan,
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Spectrum visualizer (leaf: collects FFT itself, ~30fps, visible only)
        if (fftBandsFlow != null) {
            RealtimeSpectrumVisualizerLeaf(
                isPlaying = isPlaying,
                fftBandsFlow = fftBandsFlow,
                bandGains = bandGains,
                bassBoost = bassBoost,
                trebleBoost = trebleBoost,
                height = 56.dp,
                onVisibilityChange = onFftVisibilityChange
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        // Bit-Perfect Lossless Liquid Glass Toggle Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .senjaGlass(
                    RoundedCornerShape(20.dp),
                    tintAlpha = 0.5f,
                    borderBrush = if (isBitPerfect) GlassBorderBrush else GlassBorderBrushSoft
                ),
            color = Color.Transparent,
            shadowElevation = 0.dp
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.HighQuality,
                        contentDescription = null,
                        tint = if (isBitPerfect) LosslessGold else TextMuted,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Mode Bit-Perfect Lossless",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = if (isBitPerfect) LosslessGold else TextPrimary
                            )
                        )
                        Text(
                            text = if (isBitPerfect) "Bypass DSP aktif - Sinyal audio murni tanpa alterasi" else "Aktifkan untuk sinyal audio murni tanpa pemrosesan",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary, fontSize = 11.sp)
                        )
                    }
                }

                Switch(
                    checked = isBitPerfect,
                    onCheckedChange = onBitPerfectChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = LosslessGold,
                        checkedTrackColor = LosslessGold.copy(alpha = 0.3f),
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = CardSurfaceElevated
                    ),
                    modifier = Modifier.testTag("bit_perfect_switch")
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Preset Header & Management Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Preset Equalizer",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                )

                // Sort Dropdown Menu
                Box {
                    var showSortMenu by remember { mutableStateOf(false) }
                    IconButton(
                        onClick = { showSortMenu = true },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sort,
                            contentDescription = "Urutkan",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false },
                        modifier = Modifier.background(CardSurfaceElevated)
                    ) {
                        PresetSortOption.values().forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        option.displayName,
                                        color = if (selectedSortOption == option) PrimaryPurpleGlow else TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = if (selectedSortOption == option) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    selectedSortOption = option
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // "⚡ Kalibrasi" Button
                OutlinedButton(
                    onClick = onStartEarCalibration,
                    enabled = !isBitPerfect,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan)
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Kalibrasi Audio", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NeonCyan)
                }

                // "+ Preset Baru" Button
                Button(
                    onClick = {
                        newPresetNameInput = "Preset Saya ${customPresets.size + 1}"
                        showCreatePresetDialog = true
                    },
                    enabled = !isBitPerfect,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurpleGlow),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("add_new_preset_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Preset Baru", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Smart Volume Protection Badge
        AnimatedVisibility(
            visible = isVolumeProtected && !isBitPerfect,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(10.dp)),
                color = CardSurfaceElevated,
                border = androidx.compose.foundation.BorderStroke(0.5.dp, LosslessGold.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = LosslessGold, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Output dilindungi dari clipping (Pre-Cut Gain aktif)",
                        style = MaterialTheme.typography.labelSmall.copy(color = LosslessGold, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Preset Chips Row (Safe Single-Tap Activation & Long Press / Menu)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(allPresets, key = { it.name }) { preset ->
                val isSelected = currentPreset.name.equals(preset.name, ignoreCase = true)
                val isCustom = preset.isCustom
                val isPinned = preset.isPinned

                // Animated Color Transition for active preset highlight (250 ms)
                val animatedContainerColor by animateColorAsState(
                    targetValue = when {
                        isSelected && preset.name.contains("Bit-Perfect") -> LosslessGold
                        isSelected && isCustom -> NeonCyan.copy(alpha = 0.85f)
                        isSelected -> PrimaryPurple
                        else -> CardSurface
                    },
                    animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
                    label = "PresetChipContainerColor"
                )

                val animatedLabelColor by animateColorAsState(
                    targetValue = if (isSelected) TextPrimary else TextSecondary,
                    animationSpec = tween(durationMillis = 200),
                    label = "PresetChipTextColor"
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = animatedContainerColor,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (isSelected) PrimaryPurpleGlow else BorderSubtle
                    ),
                    modifier = Modifier
                        .testTag("preset_chip_${preset.name}")
                        .clip(RoundedCornerShape(16.dp))
                        .combinedClickable(
                            onClick = { onPresetSelect(preset) },
                            onLongClick = { selectedPresetForMenu = preset }
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Checkmark ✓ for Active Preset
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Aktif",
                                tint = TextPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }

                        // Category Icon
                        Icon(
                            imageVector = preset.getCategoryIcon(),
                            contentDescription = null,
                            tint = if (isSelected) TextPrimary else if (preset.name.contains("Bit-Perfect")) LosslessGold else NeonCyan,
                            modifier = Modifier.size(14.dp)
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        // Preset Name
                        Text(
                            text = preset.name,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = animatedLabelColor
                        )

                        // Pinned Indicator Badge
                        if (isPinned) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.PushPin,
                                contentDescription = "Dipin",
                                tint = if (isSelected) TextPrimary else LosslessGold,
                                modifier = Modifier.size(12.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        // Three-Dot (⋮) Menu Button for Easy Preset Actions
                        IconButton(
                            onClick = { selectedPresetForMenu = preset },
                            modifier = Modifier.size(20.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Menu Preset",
                                tint = if (isSelected) TextPrimary.copy(alpha = 0.8f) else TextMuted,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Auto Save Banner ("Preset telah berubah") when band sliders are modified
        AnimatedVisibility(
            visible = isPresetModified && !isBitPerfect,
            enter = fadeIn(tween(200)) + expandVertically(tween(200)),
            exit = fadeOut(tween(200)) + shrinkVertically(tween(200))
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp)),
                color = CardSurfaceElevated,
                border = androidx.compose.foundation.BorderStroke(1.dp, NeonPink.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = NeonPink,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Preset telah berubah",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                            )
                            Text(
                                text = "Pengaturan fader saat ini berbeda dengan preset asal",
                                style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary, fontSize = 10.sp)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        // Simpan (Update or Save As)
                        TextButton(
                            onClick = {
                                if (currentPreset.isCustom) {
                                    onUpdateCustomPresetGains(currentPreset.name)
                                } else {
                                    newPresetNameInput = "${currentPreset.name} Custom"
                                    showCreatePresetDialog = true
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Simpan", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PrimaryPurpleGlow)
                        }

                        // Simpan Baru
                        TextButton(
                            onClick = {
                                newPresetNameInput = "${currentPreset.name} Custom"
                                showCreatePresetDialog = true
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Simpan Baru", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = NeonCyan)
                        }

                        // Batalkan
                        IconButton(
                            onClick = { onPresetSelect(currentPreset) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Batalkan", tint = TextMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 10-Band Vertical EQ Faders
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Fader Frekuensi 10-Band (-12dB s/d +12dB)",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            )
            Text(
                text = "Geser ke atas/bawah",
                style = MaterialTheme.typography.labelSmall.copy(color = TextMuted, fontSize = 10.sp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .senjaGlass(RoundedCornerShape(20.dp), tintAlpha = 0.5f),
            color = Color.Transparent,
            shadowElevation = 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp, horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                EqPreset.FREQUENCIES.forEachIndexed { index, freqLabel ->
                    val currentGain = bandGains.getOrElse(index) { 0f }

                    VerticalEqFader(
                        gainDb = currentGain,
                        onGainChange = { newGain -> onBandGainChange(index, newGain) },
                        freqLabel = freqLabel,
                        enabled = !isBitPerfect,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("eq_band_fader_$index")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Bass Boost & Treble Boost Sliders (1-100)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Bass Boost Card
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp)),
                color = CardSurface,
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderSubtle)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Bass Boost",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                        )
                        Text(
                            text = "$bassBoost",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = NeonPink
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(
                            onClick = { onBassBoostChange((bassBoost - 5).coerceAtLeast(0)) },
                            enabled = !isBitPerfect && bassBoost > 0,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Kurang", tint = NeonPink, modifier = Modifier.size(16.dp))
                        }

                        Slider(
                            value = bassBoost.toFloat(),
                            onValueChange = { onBassBoostChange(it.roundToInt().coerceIn(0, 100)) },
                            valueRange = 0f..100f,
                            steps = 99,
                            enabled = !isBitPerfect,
                            colors = SliderDefaults.colors(
                                thumbColor = NeonPink,
                                activeTrackColor = NeonPink,
                                inactiveTrackColor = BorderSubtle
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bass_boost_slider")
                        )

                        IconButton(
                            onClick = { onBassBoostChange((bassBoost + 5).coerceAtMost(100)) },
                            enabled = !isBitPerfect && bassBoost < 100,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Tambah", tint = NeonPink, modifier = Modifier.size(16.dp))
                        }
                    }

                    Text(
                        text = "Skala 1 - 100 (Tekan - / + untuk presisi)",
                        style = MaterialTheme.typography.labelSmall.copy(color = TextMuted, fontSize = 9.sp)
                    )
                }
            }

            // Treble Boost Card
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp)),
                color = CardSurface,
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderSubtle)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Treble Boost",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                        )
                        Text(
                            text = "$trebleBoost",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = NeonCyan
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(
                            onClick = { onTrebleBoostChange((trebleBoost - 5).coerceAtLeast(0)) },
                            enabled = !isBitPerfect && trebleBoost > 0,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Kurang", tint = NeonCyan, modifier = Modifier.size(16.dp))
                        }

                        Slider(
                            value = trebleBoost.toFloat(),
                            onValueChange = { onTrebleBoostChange(it.roundToInt().coerceIn(0, 100)) },
                            valueRange = 0f..100f,
                            steps = 99,
                            enabled = !isBitPerfect,
                            colors = SliderDefaults.colors(
                                thumbColor = NeonCyan,
                                activeTrackColor = NeonCyan,
                                inactiveTrackColor = BorderSubtle
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("treble_boost_slider")
                        )

                        IconButton(
                            onClick = { onTrebleBoostChange((trebleBoost + 5).coerceAtMost(100)) },
                            enabled = !isBitPerfect && trebleBoost < 100,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Tambah", tint = NeonCyan, modifier = Modifier.size(16.dp))
                        }
                    }

                    Text(
                        text = "Skala 1 - 100 (Tekan - / + untuk presisi)",
                        style = MaterialTheme.typography.labelSmall.copy(color = TextMuted, fontSize = 9.sp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    // ==========================================
    // PRESET MANAGEMENT BOTTOM SHEET
    // ==========================================
    if (selectedPresetForMenu != null) {
        val preset = selectedPresetForMenu!!
        val isPinned = pinnedPresetNames.contains(preset.name.lowercase()) || preset.isPinned
        val isCustom = preset.isCustom

        ModalBottomSheet(
            onDismissRequest = { selectedPresetForMenu = null },
            containerColor = CardSurfaceElevated,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                // Header Details
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(PrimaryPurple.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = preset.getCategoryIcon(),
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                            )
                            if (isPinned) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(Icons.Default.PushPin, contentDescription = "Dipin", tint = LosslessGold, modifier = Modifier.size(14.dp))
                            }
                        }
                        Text(
                            text = if (isCustom) "Preset Custom" else "Preset Bawaan Sistem",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary, fontSize = 11.sp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Divider(color = BorderSubtle)
                Spacer(modifier = Modifier.height(12.dp))

                // Actions List
                // 1. Gunakan Preset
                ListItem(
                    headlineContent = { Text("Gunakan Preset", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("Terapkan ke Equalizer saat ini", color = TextSecondary, fontSize = 11.sp) },
                    leadingContent = { Icon(Icons.Default.Check, contentDescription = null, tint = PrimaryPurpleGlow) },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onPresetSelect(preset)
                            selectedPresetForMenu = null
                        }
                )

                // 2. Tandai / Hapus Favorit Preset
                val isFav = preset.isFavorite
                ListItem(
                    headlineContent = { Text(if (isFav) "Hapus dari Favorit" else "Tandai Sebagai Favorit ⭐", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("Prioritaskan preset ini di daftar paling atas", color = TextSecondary, fontSize = 11.sp) },
                    leadingContent = { Icon(if (isFav) Icons.Default.Star else Icons.Default.StarBorder, contentDescription = null, tint = LosslessGold) },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onToggleFavoritePreset(preset.name)
                            selectedPresetForMenu = null
                        }
                )

                // 3. Pin / Lepas Pin Preset
                ListItem(
                    headlineContent = { Text(if (isPinned) "Lepas Pin Preset" else "Pin Preset Ke Depan", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("Tampilkan preset ini di barisan paling depan", color = TextSecondary, fontSize = 11.sp) },
                    leadingContent = { Icon(Icons.Default.PushPin, contentDescription = null, tint = LosslessGold) },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onTogglePinPreset(preset.name)
                            selectedPresetForMenu = null
                        }
                )

                // 3. Simpan Perubahan (if Custom or currently modified)
                if (isCustom) {
                    ListItem(
                        headlineContent = { Text("Simpan Perubahan", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
                        supportingContent = { Text("Update preset ini dengan fader EQ saat ini", color = TextSecondary, fontSize = 11.sp) },
                        leadingContent = { Icon(Icons.Default.Save, contentDescription = null, tint = NeonCyan) },
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onUpdateCustomPresetGains(preset.name)
                                selectedPresetForMenu = null
                            }
                    )

                    // 4. Ubah Nama
                    ListItem(
                        headlineContent = { Text("Ubah Nama", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
                        supportingContent = { Text("Ganti nama preset custom ini", color = TextSecondary, fontSize = 11.sp) },
                        leadingContent = { Icon(Icons.Default.Edit, contentDescription = null, tint = NeonCyan) },
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                presetToRename = preset
                                renameInput = preset.name
                                showRenamePresetDialog = true
                                selectedPresetForMenu = null
                            }
                    )
                }

                // 5. Duplikat
                ListItem(
                    headlineContent = { Text("Duplikat", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("Salin konfigurasi menjadi preset baru", color = TextSecondary, fontSize = 11.sp) },
                    leadingContent = { Icon(Icons.Default.ContentCopy, contentDescription = null, tint = TextPrimary) },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onDuplicatePreset(preset)
                            selectedPresetForMenu = null
                        }
                )

                // 6. Bagikan
                ListItem(
                    headlineContent = { Text("Bagikan", color = TextPrimary, fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("Salin profil gain equalizer preset", color = TextSecondary, fontSize = 11.sp) },
                    leadingContent = { Icon(Icons.Default.Share, contentDescription = null, tint = TextSecondary) },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val gainSummary = preset.bandGains.joinToString(", ") { "${it.toInt()}dB" }
                            val shareText = "Equalizer Preset '${preset.name}': [$gainSummary]"
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Eq Preset", shareText))
                            Toast.makeText(context, "Profil preset disalin ke clipboard", Toast.LENGTH_SHORT).show()
                            selectedPresetForMenu = null
                        }
                )

                // 7. Hapus Preset (For custom presets)
                if (isCustom) {
                    ListItem(
                        headlineContent = { Text("Hapus Preset", color = NeonPink, fontWeight = FontWeight.Bold) },
                        supportingContent = { Text("Hapus preset dari daftar preset custom", color = TextSecondary, fontSize = 11.sp) },
                        leadingContent = { Icon(Icons.Default.Delete, contentDescription = null, tint = NeonPink) },
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                presetToDelete = preset
                                selectedPresetForMenu = null
                            }
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // ==========================================
    // DELETE CONFIRMATION DIALOG (Mandatory Safety)
    // ==========================================
    if (presetToDelete != null) {
        val preset = presetToDelete!!
        AlertDialog(
            onDismissRequest = { presetToDelete = null },
            icon = {
                Icon(Icons.Default.Delete, contentDescription = null, tint = NeonPink, modifier = Modifier.size(32.dp))
            },
            title = {
                Text(
                    text = "Hapus preset ini?",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Text(
                    text = "Preset \"${preset.name}\" yang dihapus tidak dapat dikembalikan.",
                    color = TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCustomPreset(preset.name)
                        presetToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonPink),
                    modifier = Modifier.testTag("confirm_delete_preset_btn")
                ) {
                    Text("Hapus", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { presetToDelete = null }) {
                    Text("Batal", color = TextSecondary)
                }
            },
            containerColor = CardSurfaceElevated
        )
    }

    // ==========================================
    // CREATE NEW PRESET DIALOG
    // ==========================================
    if (showCreatePresetDialog) {
        AlertDialog(
            onDismissRequest = { showCreatePresetDialog = false },
            title = {
                Text(
                    text = "+ Simpan Preset Baru",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Beri nama unik untuk konfigurasi fader EQ saat ini:",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )

                    OutlinedTextField(
                        value = newPresetNameInput,
                        onValueChange = { newPresetNameInput = it },
                        placeholder = { Text("Contoh: Bass Extreme, Vocal Clear...", color = TextMuted) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = CardSurface,
                            unfocusedContainerColor = CardSurface,
                            focusedBorderColor = PrimaryPurpleGlow,
                            unfocusedBorderColor = BorderSubtle,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_preset_name_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPresetNameInput.isNotBlank()) {
                            onSaveCustomPreset(newPresetNameInput.trim())
                            showCreatePresetDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurpleGlow),
                    modifier = Modifier.testTag("confirm_save_preset_btn")
                ) {
                    Text("Simpan", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePresetDialog = false }) {
                    Text("Batal", color = TextSecondary)
                }
            },
            containerColor = CardSurfaceElevated
        )
    }

    // ==========================================
    // RENAME PRESET DIALOG
    // ==========================================
    if (showRenamePresetDialog && presetToRename != null) {
        val target = presetToRename!!
        AlertDialog(
            onDismissRequest = { showRenamePresetDialog = false },
            title = {
                Text(
                    text = "Ubah Nama Preset",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Masukkan nama baru untuk preset \"${target.name}\":",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )

                    OutlinedTextField(
                        value = renameInput,
                        onValueChange = { renameInput = it },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = CardSurface,
                            unfocusedContainerColor = CardSurface,
                            focusedBorderColor = NeonCyan,
                            unfocusedBorderColor = BorderSubtle,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameInput.isNotBlank() && renameInput.trim() != target.name) {
                            onRenameCustomPreset(target.name, renameInput.trim())
                            showRenamePresetDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCyan)
                ) {
                    Text("Simpan", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenamePresetDialog = false }) {
                    Text("Batal", color = TextSecondary)
                }
            },
            containerColor = CardSurfaceElevated
        )
    }
}

@Composable
fun VerticalEqFader(
    gainDb: Float,
    onGainChange: (Float) -> Unit,
    freqLabel: String,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    var localGain by remember { mutableFloatStateOf(gainDb) }

    LaunchedEffect(gainDb) {
        localGain = gainDb
    }

    val currentOnGainChange by rememberUpdatedState(onGainChange)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Text(
            text = "${if (localGain > 0) "+" else ""}${localGain.toInt()}dB",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.sp,
                color = if (localGain != 0f) PrimaryPurpleGlow else TextMuted,
                fontWeight = FontWeight.Bold
            )
        )

        Spacer(modifier = Modifier.height(6.dp))

        BoxWithConstraints(
            modifier = Modifier
                .width(28.dp)
                .height(140.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0x80121C28))
                .border(0.5.dp, BorderSubtle, RoundedCornerShape(10.dp))
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        val totalHeight = size.height
                        if (totalHeight > 0) {
                            val deltaDb = -(dragAmount / totalHeight) * 24f
                            val newGain = (localGain + deltaDb).coerceIn(-12f, 12f)
                            localGain = newGain
                            val roundedGain = (newGain * 10f).roundToInt() / 10f
                            currentOnGainChange(roundedGain)
                        }
                    }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { offset ->
                        val percentFromBottom = 1f - (offset.y / size.height)
                        val newGain = (-12f + percentFromBottom * 24f).coerceIn(-12f, 12f)
                        localGain = newGain
                        val roundedGain = (newGain * 10f).roundToInt() / 10f
                        currentOnGainChange(roundedGain)
                    }
                },
            contentAlignment = Alignment.BottomCenter
        ) {
            val targetPercent = ((localGain + 12f) / 24f).coerceIn(0f, 1f)
            val animatedPercent by animateFloatAsState(
                targetValue = targetPercent,
                animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                label = "fader_anim"
            )
            val filledHeight = maxHeight * animatedPercent

            // Center Zero Line Marker
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .align(Alignment.Center)
                    .background(Color(0x44FFFFFF))
            )

            // Active Gain Fill Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.35f)
                    .height(filledHeight)
                    .background(
                        Brush.verticalGradient(
                            listOf(NeonPink, PrimaryPurple, NeonCyan)
                        )
                    )
            )

            // Draggable Knob Thumb
            Box(
                modifier = Modifier
                    .offset(y = -(maxHeight * animatedPercent - 10.dp))
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (enabled) PrimaryPurpleGlow else TextMuted)
                    .border(2.dp, TextPrimary, CircleShape)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = freqLabel,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.sp,
                color = TextSecondary,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}
