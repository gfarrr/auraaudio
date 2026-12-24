package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

import androidx.compose.runtime.*
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.ui.platform.LocalContext
import com.example.ui.components.SleepTimerDialog

@Composable
fun SettingsScreen(
    songCount: Int,
    isBitPerfect: Boolean,
    onRescanStorage: () -> Unit,
    sleepTimerRemainingMs: Long? = null,
    onSetSleepTimer: (Int) -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    isLightTheme: Boolean = false,
    onToggleLightTheme: (Boolean) -> Unit = {},
    translationLanguage: String = "id",
    onTranslationLanguageChange: (String) -> Unit = {},
    audioEngineMode: com.example.player.AudioOutputEngineMode = com.example.player.AudioOutputEngineMode.AUDIOTRACK,
    onAudioEngineModeChange: (com.example.player.AudioOutputEngineMode) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    var showSleepTimerDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AmoledBackground)
            .padding(horizontal = 16.dp)
            .verticalScroll(scrollState)
            .testTag("settings_screen")
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        // Title
        Text(
            text = "Pengaturan",
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
        )
        Text(
            text = "Tema dan preferensi.",
            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Tema Tampilan Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .border(
                    1.dp,
                    Brush.linearGradient(listOf(Color(0x55FFFFFF), Color(0x11FFFFFF))),
                    RoundedCornerShape(20.dp)
                ),
            color = CardSurface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isLightTheme) Icons.Default.Palette else Icons.Default.DarkMode,
                        contentDescription = null,
                        tint = NeonPink,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Tema Tampilan Aplikasi",
                            style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary, fontWeight = FontWeight.Bold)
                        )
                        Text(
                            if (isLightTheme) "Tema Terang Cerah Imut Keunguan 🌸" else "Tema Gelap Amoled Modern",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Dark Theme Option Button
                    FilterChip(
                        selected = !isLightTheme,
                        onClick = { onToggleLightTheme(false) },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.DarkMode, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Amoled Dark", fontWeight = FontWeight.SemiBold)
                            }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryPurple,
                            selectedLabelColor = Color.White,
                            containerColor = CardSurfaceElevated,
                            labelColor = TextSecondary
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    // Cute Light Purple Option Button
                    FilterChip(
                        selected = isLightTheme,
                        onClick = { onToggleLightTheme(true) },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Terang Imut 🌸", fontWeight = FontWeight.SemiBold)
                            }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonPink,
                            selectedLabelColor = Color.White,
                            containerColor = CardSurfaceElevated,
                            labelColor = TextSecondary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        var showAudioEngineDialog by remember { mutableStateOf(false) }

        // Audio Output Engine Selection Card (Compact & Optimized)
        Surface(
            onClick = { showAudioEngineDialog = true },
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .border(
                    1.dp,
                    Brush.linearGradient(listOf(Color(0x55FFFFFF), Color(0x11FFFFFF))),
                    RoundedCornerShape(20.dp)
                )
                .testTag("audio_engine_settings_card"),
            color = CardSurface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Driver & Engine Output Audio",
                            style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary, fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = audioEngineMode.shortTitle,
                                style = MaterialTheme.typography.bodySmall.copy(color = NeonCyan, fontWeight = FontWeight.SemiBold)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = NeonCyan.copy(alpha = 0.15f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = audioEngineMode.badge,
                                    color = NeonCyan,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = { showAudioEngineDialog = true },
                        modifier = Modifier.testTag("open_audio_engine_dialog_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Pilih Driver Audio",
                            tint = TextSecondary
                        )
                    }
                }
            }
        }

        if (showAudioEngineDialog) {
            AlertDialog(
                onDismissRequest = { showAudioEngineDialog = false },
                containerColor = CardSurfaceElevated,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Driver Output Audio Engine",
                            style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary, fontWeight = FontWeight.Bold)
                        )
                    }
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Pilih driver audio yang paling sesuai dengan HP Anda (Android 7 - 16):",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary, fontSize = 11.sp),
                            modifier = Modifier.padding(bottom = 4.dp)
                        )

                        com.example.player.AudioOutputEngineMode.entries.forEach { mode ->
                            val isSelected = mode == audioEngineMode
                            Surface(
                                onClick = {
                                    onAudioEngineModeChange(mode)
                                    showAudioEngineDialog = false
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(
                                        1.dp,
                                        if (isSelected) NeonCyan else Color(0x1AFFFFFF),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .testTag("dialog_audio_engine_mode_${mode.id}"),
                                color = if (isSelected) CardSurface else Color(0x0AFFFFFF)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = {
                                            onAudioEngineModeChange(mode)
                                            showAudioEngineDialog = false
                                        },
                                        modifier = Modifier.size(20.dp),
                                        colors = RadioButtonDefaults.colors(
                                            selectedColor = NeonCyan,
                                            unselectedColor = TextMuted
                                        )
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = mode.shortTitle,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = if (isSelected) TextPrimary else TextSecondary
                                                ),
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                color = if (isSelected) NeonCyan.copy(alpha = 0.2f) else Color(0x15FFFFFF),
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Text(
                                                    text = mode.badge,
                                                    color = if (isSelected) NeonCyan else TextMuted,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = mode.description,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontSize = 10.sp,
                                                lineHeight = 13.sp,
                                                color = TextMuted
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = { showAudioEngineDialog = false }
                    ) {
                        Text("Tutup", color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Timer Tidur Card - Liquid Glass
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .border(
                    1.dp,
                    Brush.linearGradient(listOf(Color(0x55FFFFFF), Color(0x11FFFFFF))),
                    RoundedCornerShape(20.dp)
                ),
            color = CardSurface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Bedtime, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(28.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Timer Tidur (Musik Tidur)", style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary, fontWeight = FontWeight.Bold))
                        Text(
                            text = if (sleepTimerRemainingMs != null) {
                                val sec = sleepTimerRemainingMs / 1000
                                val h = sec / 3600
                                val m = (sec % 3600) / 60
                                "Aktif: Mati dalam ${if (h > 0) "${h}j ${m}m" else "${m} menit"}"
                            } else "Atur jam/menit agar lagu mati otomatis (Maks 12 jam)",
                            style = MaterialTheme.typography.bodySmall.copy(color = if (sleepTimerRemainingMs != null) NeonCyan else TextSecondary)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { showSleepTimerDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_sleep_timer_settings_btn")
                    ) {
                        Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (sleepTimerRemainingMs != null) "Ubah Timer Tidur" else "Atur Timer Tidur", color = TextPrimary)
                    }

                    if (sleepTimerRemainingMs != null) {
                        OutlinedButton(
                            onClick = onCancelSleepTimer,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonPink),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Matikan", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Optimasi Latar Belakang (Tampilkan HANYA jika BELUM diaktifkan)
        val context = LocalContext.current
        val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        var isIgnoringBattery by remember {
            mutableStateOf(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)
                        ?.isIgnoringBatteryOptimizations(context.packageName) == true
                } else true
            )
        }

        DisposableEffect(lifecycleOwner) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        isIgnoringBattery = (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)
                            ?.isIgnoringBatteryOptimizations(context.packageName) == true
                    }
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }

        if (!isIgnoringBattery) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .border(
                        1.dp,
                        Brush.linearGradient(listOf(Color(0x55FFFFFF), Color(0x11FFFFFF))),
                        RoundedCornerShape(20.dp)
                    ),
                color = CardSurface
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.BatteryAlert,
                            contentDescription = null,
                            tint = NeonPink,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Optimasi Latar Belakang",
                                style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary, fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Bebaskan dari hemat baterai OS agar pemutaran musik tetap lancar saat layar mati",
                                style = MaterialTheme.typography.bodySmall.copy(color = NeonPink)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = {
                            try {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                    context.startActivity(intent)
                                }
                            } catch (e: Exception) {
                                try {
                                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                    context.startActivity(intent)
                                } catch (e2: Exception) {
                                    // Ignore
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("battery_optimization_settings_btn")
                    ) {
                        Icon(Icons.Default.BatteryFull, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Bebaskan dari Hemat Baterai (Rekomendasi)",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Supported Formats Card - Liquid Glass
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .border(
                    1.dp,
                    Brush.linearGradient(listOf(Color(0x33FFFFFF), Color(0x11FFFFFF))),
                    RoundedCornerShape(20.dp)
                ),
            color = CardSurface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Format Audio Didukung",
                    style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary, fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = Modifier.height(8.dp))

                val formats = listOf(
                    "FLAC (24-bit Hi-Res Lossless)",
                    "WAV (PCM Uncompressed)",
                    "ALAC (Apple Lossless)",
                    "MP3 (320 kbps High Bitrate)",
                    "AAC / M4A (Advanced Audio)",
                    "OGG Vorbis"
                )

                formats.forEach { fmt ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(fmt, style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Lyric Translation Language Card - Liquid Glass
        var showLangDropdown by remember { mutableStateOf(false) }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .border(
                    1.dp,
                    Brush.linearGradient(listOf(Color(0x33FFFFFF), Color(0x11FFFFFF))),
                    RoundedCornerShape(20.dp)
                ),
            color = CardSurface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Terjemahan Lirik Lagu",
                    style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary, fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Tampilkan lirik terjemahan secara otomatis di bawah lirik asli",
                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                )
                Spacer(modifier = Modifier.height(12.dp))

                Box {
                    val currentLangObj = com.example.util.LyricsTranslator.SUPPORTED_LANGUAGES.find { it.code == translationLanguage }
                        ?: com.example.util.LyricsTranslator.SUPPORTED_LANGUAGES[1]

                    OutlinedButton(
                        onClick = { showLangDropdown = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Bahasa: ${currentLangObj.displayName}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, color = TextPrimary)
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = NeonCyan)
                        }
                    }

                    DropdownMenu(
                        expanded = showLangDropdown,
                        onDismissRequest = { showLangDropdown = false },
                        modifier = Modifier.background(CardSurface)
                    ) {
                        com.example.util.LyricsTranslator.SUPPORTED_LANGUAGES.forEach { lang ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = lang.displayName,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            color = if (lang.code == translationLanguage) NeonCyan else TextPrimary,
                                            fontWeight = if (lang.code == translationLanguage) FontWeight.Bold else FontWeight.Normal
                                        )
                                    )
                                },
                                onClick = {
                                    showLangDropdown = false
                                    onTranslationLanguageChange(lang.code)
                                }
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Sound Engine Specifications - Liquid Glass
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .border(
                    1.dp,
                    Brush.linearGradient(listOf(Color(0x33FFFFFF), Color(0x11FFFFFF))),
                    RoundedCornerShape(20.dp)
                ),
            color = CardSurface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Spesifikasi Audio Engine & UI",
                    style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary, fontWeight = FontWeight.Bold)
                )
                Spacer(modifier = Modifier.height(10.dp))

                SpecItem("Versi Aplikasi", "v4.2.5 (2026-8-6)")
                SpecItem("Nomor Build", "544")
                SpecItem("Mode Bit-Perfect", if (isBitPerfect) "Aktif (Direct Passthrough)" else "Matikan untuk EQ")
                SpecItem("Equalizer Presisi", "10-Band Vertical Fader")
                SpecItem("Tampilan Layar", "Liquid Glass Dark Theme")
                SpecItem("Playback Latar Belakang", "Foreground Service")
                SpecItem("Lirik & Terjemahan", "LRCLIB Database & Auto Translator")
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        // GAFFAR Creator Branding & Solid Small Footer (Liquid Glass Aesthetics)
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x22131522))
                    .border(
                        1.dp,
                        Brush.linearGradient(listOf(Color(0x44FFFFFF), Color(0x11FFFFFF))),
                        RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "AURA AUDIO LOSSLESS PLAYER",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = PrimaryPurpleGlow,
                            letterSpacing = 2.sp,
                            fontSize = 11.sp
                        )
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "Dibuat oleh GAFFAR",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            fontSize = 12.sp
                        )
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Dedikasi Sepenuh Hati untuk Penikmat Audio Berkualitas Tinggi & Audiophile Sejati.",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = TextSecondary,
                            fontSize = 10.sp,
                            textAlign = TextAlign.Center
                        )
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Hak Cipta © 2026 GAFFAR. Hak Cipta Dilindungi Undang-Undang.",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = TextMuted,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
    }

    if (showSleepTimerDialog) {
        SleepTimerDialog(
            remainingMs = sleepTimerRemainingMs,
            onSetSleepTimer = onSetSleepTimer,
            onCancelSleepTimer = onCancelSleepTimer,
            onDismiss = { showSleepTimerDialog = false }
        )
    }
}

@Composable
private fun SpecItem(label: String, value: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary, fontWeight = FontWeight.Medium),
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(color = PrimaryPurpleGlow, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End),
                modifier = Modifier.weight(1.2f)
            )
        }
        Divider(color = BorderSubtle.copy(alpha = 0.3f), modifier = Modifier.padding(top = 6.dp))
    }
}
