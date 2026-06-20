package com.tombstone.mystery

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class ClaudeApiService(private val apiKey: String) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()

    suspend fun sendMessage(
        systemPrompt: String,
        messages: List<Message>
    ): ClaudeResponse = withContext(Dispatchers.IO) {

        val messagesList = messages.map { mapOf("role" to it.role, "content" to it.content) }

        val requestMap = mapOf(
            "model" to "claude-sonnet-4-6",
            "max_tokens" to 1500,
            "system" to systemPrompt,
            "messages" to messagesList
        )

        val requestBody = gson.toJson(requestMap)
            .toRequestBody("application/json".toMediaType())

        val request = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("content-type", "application/json")
            .post(requestBody)
            .build()

        val httpResponse = client.newCall(request).execute()
        val responseText = httpResponse.body?.string() ?: throw IOException("Empty response from API")

        if (!httpResponse.isSuccessful) {
            throw IOException("API error ${httpResponse.code}: $responseText")
        }

        // Extract the text content from the Anthropic response envelope
        val envelope = gson.fromJson(responseText, JsonObject::class.java)
        val contentText = envelope
            .getAsJsonArray("content")
            .get(0).asJsonObject
            .get("text").asString

        // Claude sometimes wraps JSON in markdown fences despite instructions — strip them
        val jsonText = extractJson(contentText)

        val parsed = gson.fromJson(jsonText, ClaudeResponse::class.java)
        // Store the raw content text so it can be added to conversation history verbatim
        parsed.copy(rawContent = contentText)
    }

    private fun extractJson(text: String): String {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        return if (start >= 0 && end > start) text.substring(start, end + 1) else text
    }
}

data class ClaudeResponse(
    val narrative: String = "",
    val choices: List<String> = emptyList(),
    @SerializedName("journal_note") val journalNote: String? = null,
    @SerializedName("game_over") val gameOver: Boolean = false,
    val resolution: String? = null,
    // Not part of the JSON schema — set after parsing
    val rawContent: String = ""
)
