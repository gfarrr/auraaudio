package com.example.util

import com.example.model.LrcLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

object LyricsTranslator {
    data class TranslationLang(val code: String, val displayName: String, val deeplCode: String? = null)

    val SUPPORTED_LANGUAGES = listOf(
        TranslationLang("none", "Nonaktifkan Terjemahan", null),
        TranslationLang("id", "Bahasa Indonesia 🇮🇩", "ID"),
        TranslationLang("en", "English 🇬🇧", "EN-US"),
        TranslationLang("ja", "Japanese (日本語) 🇯🇵", "JA"),
        TranslationLang("ko", "Korean (한국어) 🇰🇷", "KO"),
        TranslationLang("es", "Spanish (Español) 🇪🇸", "ES"),
        TranslationLang("fr", "French (Français) 🇫🇷", "FR"),
        TranslationLang("de", "German (Deutsch) 🇩🇪", "DE"),
        TranslationLang("zh-CN", "Chinese (中文) 🇨🇳", "ZH"),
        TranslationLang("ar", "Arabic (العربية) 🇸🇦", "AR"),
        TranslationLang("ru", "Russian (Русский) 🇷🇺", "RU"),
        TranslationLang("it", "Italian (Italiano) 🇮🇹", "IT"),
        TranslationLang("pt", "Portuguese (Português) 🇵🇹", "PT-PT")
    )

    private const val DEEPL_API_KEY = "3e17bb8d-d798-4b57-a7c3-357c1cac240d:fx"
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

    private val translationCache = ConcurrentHashMap<String, String>()

    suspend fun translateLyrics(lines: List<LrcLine>, targetLang: String): List<LrcLine> = withContext(Dispatchers.IO) {
        if (targetLang == "none" || targetLang.isBlank() || lines.isEmpty()) {
            return@withContext lines.map { it.copy(translation = null) }
        }

        // Process in chunks of 25 lines to prevent payload overflows while keeping request counts ultra-low
        val chunkSize = 25
        val result = mutableListOf<LrcLine>()

        val chunks = lines.chunked(chunkSize)
        for (chunk in chunks) {
            val translatedChunk = translateChunk(chunk, targetLang)
            result.addAll(translatedChunk)
        }

        return@withContext result
    }

    private fun translateChunk(chunk: List<LrcLine>, targetLang: String): List<LrcLine> {
        val nonBlankTexts = chunk.map { if (it.text.isBlank()) " " else it.text }
        val joinedText = nonBlankTexts.joinToString("\n")

        val cacheKey = "${joinedText.hashCode()}_$targetLang"
        val cachedResponse = translationCache[cacheKey]

        val translatedLines: List<String> = if (cachedResponse != null) {
            cachedResponse.split("\n")
        } else {
            // Multi-source fallback pipeline: DeepL -> Google POST -> Google GET -> Chrome Dict -> Lingva -> LibreTranslate -> SimplyTranslate -> MyMemory
            val fetched = fetchTranslationDeepL(nonBlankTexts, targetLang)
                ?: fetchTranslationGooglePost(joinedText, targetLang)
                ?: fetchTranslationGoogleGet(joinedText, targetLang)
                ?: fetchTranslationGoogleDict(joinedText, targetLang)
                ?: fetchTranslationLingva(joinedText, targetLang)
                ?: fetchTranslationLibreTranslate(joinedText, targetLang)
                ?: fetchTranslationSimplyTranslate(joinedText, targetLang)
                ?: fetchTranslationMyMemory(nonBlankTexts, targetLang)

            if (fetched != null && fetched.isNotEmpty()) {
                val sanitized = sanitizeTranslations(fetched, nonBlankTexts)
                val joinedFetched = sanitized.joinToString("\n")
                translationCache[cacheKey] = joinedFetched
                sanitized
            } else {
                emptyList()
            }
        }

        return chunk.mapIndexed { index, lrcLine ->
            val trans = translatedLines.getOrNull(index)?.trim()
            val cleanTrans = if (!trans.isNullOrEmpty() &&
                trans != lrcLine.text &&
                trans != " " &&
                !isErrorResponse(trans)
            ) {
                trans
            } else {
                null
            }
            lrcLine.copy(translation = cleanTrans)
        }
    }

    private fun isErrorResponse(text: String): Boolean {
        val upper = text.uppercase()
        return upper.contains("INVALID SOURCE LANGUAGE") ||
                upper.contains("LANGPAIR=") ||
                upper.contains("MYMEMORY WARNING") ||
                upper.contains("QUERY LIMIT") ||
                upper.contains("IS AN INVALID") ||
                upper.contains("EXAMPLE: LANGPAIR=") ||
                upper.contains("NO QUERY SPECIFIED")
    }

    private fun sanitizeTranslations(translations: List<String>, originalTexts: List<String>): List<String> {
        return translations.mapIndexed { index, trans ->
            val orig = originalTexts.getOrNull(index) ?: ""
            if (isErrorResponse(trans) || trans.isBlank()) {
                orig
            } else {
                trans
            }
        }
    }

    // 1. Source: DeepL API Free
    private fun fetchTranslationDeepL(texts: List<String>, targetLang: String): List<String>? {
        val deeplLang = SUPPORTED_LANGUAGES.find { it.code == targetLang }?.deeplCode
            ?: targetLang.uppercase()

        try {
            val url = URL("https://api-free.deepl.com/v2/translate")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 6000
            conn.readTimeout = 6000
            conn.doOutput = true
            conn.setRequestProperty("Authorization", "DeepL-Auth-Key $DEEPL_API_KEY")
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            conn.setRequestProperty("User-Agent", USER_AGENT)

            val jsonBody = JSONObject().apply {
                val array = JSONArray()
                texts.forEach { array.put(it) }
                put("text", array)
                put("target_lang", deeplLang)
            }

            OutputStreamWriter(conn.outputStream, "UTF-8").use { writer ->
                writer.write(jsonBody.toString())
                writer.flush()
            }

            if (conn.responseCode == 200) {
                val responseText = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val jsonObj = JSONObject(responseText)
                val translationsArray = jsonObj.optJSONArray("translations") ?: return null
                val resultList = mutableListOf<String>()
                for (i in 0 until translationsArray.length()) {
                    val item = translationsArray.optJSONObject(i)
                    val translatedText = item?.optString("text") ?: texts.getOrNull(i).orEmpty()
                    resultList.add(translatedText)
                }
                if (resultList.size == texts.size) {
                    return resultList
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    // 2. Source: Google Translate POST (Single batch)
    private fun fetchTranslationGooglePost(text: String, targetLang: String): List<String>? {
        try {
            val target = if (targetLang == "zh-CN") "zh-CN" else targetLang
            val url = URL("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$target&dt=t")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 6000
            conn.readTimeout = 6000
            conn.doOutput = true
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            conn.setRequestProperty("Accept", "*/*")

            val postData = "q=" + URLEncoder.encode(text, "UTF-8")
            OutputStreamWriter(conn.outputStream, "UTF-8").use { writer ->
                writer.write(postData)
                writer.flush()
            }

            if (conn.responseCode == 200) {
                val responseText = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                return parseGoogleTranslateJson(responseText)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    // 3. Source: Google Translate GET (Single batch)
    private fun fetchTranslationGoogleGet(text: String, targetLang: String): List<String>? {
        try {
            val encoded = URLEncoder.encode(text, "UTF-8")
            val target = if (targetLang == "zh-CN") "zh-CN" else targetLang
            val urlString = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$target&dt=t&q=$encoded"
            val url = URL(urlString)
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 6000
            conn.readTimeout = 6000
            conn.setRequestProperty("User-Agent", USER_AGENT)

            if (conn.responseCode == 200) {
                val responseText = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                return parseGoogleTranslateJson(responseText)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    // 4. Source: Google Chrome Dict Translate Endpoint
    private fun fetchTranslationGoogleDict(text: String, targetLang: String): List<String>? {
        try {
            val encoded = URLEncoder.encode(text, "UTF-8")
            val target = if (targetLang == "zh-CN") "zh-CN" else targetLang
            val urlString = "https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=auto&tl=$target&q=$encoded"
            val url = URL(urlString)
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 5000
            conn.readTimeout = 5000
            conn.setRequestProperty("User-Agent", USER_AGENT)

            if (conn.responseCode == 200) {
                val responseText = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val jsonArray = JSONArray(responseText)
                if (jsonArray.length() > 0) {
                    val firstItem = jsonArray.opt(0)
                    if (firstItem is JSONArray) {
                        val translatedList = mutableListOf<String>()
                        for (i in 0 until firstItem.length()) {
                            translatedList.add(firstItem.optString(i))
                        }
                        val joined = translatedList.joinToString(" ")
                        return joined.split("\n")
                    } else if (firstItem is String) {
                        return firstItem.split("\n")
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    // 5. Source: Lingva Public Translate Mirror
    private fun fetchTranslationLingva(text: String, targetLang: String): List<String>? {
        val instances = listOf(
            "https://lingva.ml",
            "https://translate.plausibility.cloud",
            "https://lingva.lunar.icu",
            "https://lingva.garudalinux.org"
        )
        val target = if (targetLang == "zh-CN") "zh" else targetLang
        val encoded = try { URLEncoder.encode(text, "UTF-8") } catch (e: Exception) { return null }

        for (base in instances) {
            try {
                val url = URL("$base/api/v1/auto/$target/$encoded")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                conn.connectTimeout = 3500
                conn.readTimeout = 3500
                conn.setRequestProperty("User-Agent", USER_AGENT)

                if (conn.responseCode == 200) {
                    val responseText = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val json = JSONObject(responseText)
                    val translation = json.optString("translation")
                    if (translation.isNotEmpty() && !isErrorResponse(translation)) {
                        return translation.split("\n")
                    }
                }
            } catch (e: Exception) {
                // Continue to next mirror
            }
        }
        return null
    }

    // 6. Source: LibreTranslate Public Instances (Open Source FOSS)
    private fun fetchTranslationLibreTranslate(text: String, targetLang: String): List<String>? {
        val instances = listOf(
            "https://translate.argosopentech.com/translate",
            "https://libretranslate.de/translate",
            "https://translate.terraprint.co/translate"
        )
        val target = if (targetLang == "zh-CN") "zh" else targetLang

        for (urlStr in instances) {
            try {
                val url = URL(urlStr)
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 3500
                conn.readTimeout = 3500
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                conn.setRequestProperty("User-Agent", USER_AGENT)

                val body = JSONObject().apply {
                    put("q", text)
                    put("source", "auto")
                    put("target", target)
                    put("format", "text")
                }

                OutputStreamWriter(conn.outputStream, "UTF-8").use { writer ->
                    writer.write(body.toString())
                    writer.flush()
                }

                if (conn.responseCode == 200) {
                    val responseText = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val json = JSONObject(responseText)
                    val translatedText = json.optString("translatedText")
                    if (translatedText.isNotEmpty() && !isErrorResponse(translatedText)) {
                        return translatedText.split("\n")
                    }
                }
            } catch (e: Exception) {
                // Continue to next instance
            }
        }
        return null
    }

    // 7. Source: SimplyTranslate Public Instances (Open Source FOSS)
    private fun fetchTranslationSimplyTranslate(text: String, targetLang: String): List<String>? {
        val instances = listOf(
            "https://simplytranslate.org/api/translate",
            "https://translate.tiekoetter.com/api/translate"
        )
        val target = if (targetLang == "zh-CN") "zh-CN" else targetLang

        for (base in instances) {
            try {
                val encoded = URLEncoder.encode(text, "UTF-8")
                val url = URL("$base?engine=google&from=auto&to=$target&text=$encoded")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                conn.connectTimeout = 3500
                conn.readTimeout = 3500
                conn.setRequestProperty("User-Agent", USER_AGENT)

                if (conn.responseCode == 200) {
                    val responseText = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val json = JSONObject(responseText)
                    val translatedText = json.optString("translated-text")
                    if (translatedText.isNotEmpty() && !isErrorResponse(translatedText)) {
                        return translatedText.split("\n")
                    }
                }
            } catch (e: Exception) {
                // Continue to next instance
            }
        }
        return null
    }

    // 8. Source: MyMemory (With explicit source pair and strict validation)
    private fun fetchTranslationMyMemory(texts: List<String>, targetLang: String): List<String>? {
        return try {
            val result = mutableListOf<String>()
            val target = if (targetLang == "zh-CN") "zh" else targetLang
            // MyMemory does not support 'auto'. We use en|target or detection.
            val langpair = "en|$target"

            for (text in texts) {
                if (text.isBlank()) {
                    result.add(" ")
                    continue
                }
                val encoded = URLEncoder.encode(text, "UTF-8")
                val url = URL("https://api.mymemory.translated.net/get?q=$encoded&langpair=$langpair")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                conn.connectTimeout = 3000
                conn.readTimeout = 3000
                conn.setRequestProperty("User-Agent", USER_AGENT)

                if (conn.responseCode == 200) {
                    val resp = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val json = JSONObject(resp)
                    val responseStatus = json.optInt("responseStatus", 0)
                    val rawTrans = json.optJSONObject("responseData")?.optString("translatedText")

                    if (responseStatus == 200 && !rawTrans.isNullOrBlank() && !isErrorResponse(rawTrans)) {
                        result.add(rawTrans)
                    } else {
                        result.add(text)
                    }
                } else {
                    result.add(text)
                }
            }
            if (result.isNotEmpty()) result else null
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun parseGoogleTranslateJson(jsonText: String): List<String>? {
        return try {
            val jsonArray = JSONArray(jsonText)
            val sentencesArray = jsonArray.optJSONArray(0) ?: return null

            val translatedSb = StringBuilder()
            for (i in 0 until sentencesArray.length()) {
                val sentenceObj = sentencesArray.optJSONArray(i)
                if (sentenceObj != null && sentenceObj.length() > 0) {
                    translatedSb.append(sentenceObj.optString(0))
                }
            }
            translatedSb.toString().split("\n")
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}

