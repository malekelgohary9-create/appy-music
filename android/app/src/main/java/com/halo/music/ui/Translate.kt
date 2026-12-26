package com.halo.music.ui

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/** Lyrics in Arabic, through Google Translate's unofficial free address. It may stop working one day. */
object LyricsTranslator {
    private val kept = ConcurrentHashMap<List<String>, List<String>>()
    private val arabic = Regex("[\\u0600-\\u06FF]")

    /** One translation for each line, in order, or null when it cannot be had. */
    suspend fun arabicFor(lines: List<String>): List<String>? {
        kept[lines]?.let { return it }
        val words = lines.filter { it.isNotBlank() }
        if (words.isEmpty() || words.count { arabic.containsMatchIn(it) } > words.size / 2) return null
        return withContext(Dispatchers.IO) {
            try {
                val answers = words.chunked(30).flatMap { part ->
                    val back = ask(part.joinToString("\n")).trim().split("\n")
                    if (back.size != part.size) return@withContext null
                    back
                }.iterator()
                lines.map { if (it.isBlank()) "" else answers.next().trim() }.also { kept[lines] = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("LyricsTranslator", "No translation", e)
                null
            }
        }
    }

    private fun ask(text: String): String {
        val c = URL("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=ar&dt=t").openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 10_000; c.readTimeout = 15_000
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.outputStream.use { it.write("q=${URLEncoder.encode(text, "UTF-8")}".encodeToByteArray()) }
            val root = Json.parseToJsonElement(c.inputStream.use { it.readBytes().decodeToString() }).jsonArray
            return root[0].jsonArray.joinToString("") { it.jsonArray[0].jsonPrimitive.content }
        } finally { c.disconnect() }
    }
}
