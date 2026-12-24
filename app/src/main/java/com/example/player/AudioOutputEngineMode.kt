package com.example.player

enum class AudioOutputEngineMode(
    val id: String,
    val title: String,
    val shortTitle: String,
    val badge: String,
    val description: String,
    val minSdk: Int
) {
    AUDIOTRACK(
        id = "audiotrack",
        title = "AudioTrack Standard (Java API)",
        shortTitle = "AudioTrack Java",
        badge = "Paling Stabil",
        description = "Output standar Java. Sangat stabil, bersih & kompatibel 100% untuk semua Android 7 - 16.",
        minSdk = 24
    ),
    AAUDIO(
        id = "aaudio",
        title = "AAudio Native Low-Latency",
        shortTitle = "AAudio Native",
        badge = "Native Hi-Res",
        description = "Output native Hi-Res latensi rendah. Sangat responsif, dioptimalkan untuk Android 8.0 & 14+.",
        minSdk = 26
    ),
    OPENSL_ES(
        id = "opensl_es",
        title = "OpenSL ES Low-Latency Legacy",
        shortTitle = "OpenSL ES",
        badge = "Low Latency",
        description = "Output native legacy berlatensi rendah untuk kompatibilitas penuh Android 7.0 - 10.",
        minSdk = 24
    ),
    HIRES_DIRECT(
        id = "hires_direct",
        title = "Direct Hardware Hi-Res (24-bit)",
        shortTitle = "Direct Hi-Res 24-bit",
        badge = "24-bit / 192kHz",
        description = "Bypass resample OS dengan headroom buffer ekstra anti-pecah / prepet-prepet di Android 7 - 16.",
        minSdk = 24
    );

    companion object {
        fun fromId(id: String): AudioOutputEngineMode {
            return entries.find { it.id == id } ?: AUDIOTRACK
        }
    }
}
