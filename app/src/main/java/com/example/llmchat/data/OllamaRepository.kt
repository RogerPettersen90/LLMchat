package com.example.llmchat.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * Talks to a self-hosted Ollama server. The single public entry point streams the
 * assistant's reply token-by-token as a cold [Flow] of String deltas.
 */
class OllamaRepository(
    // No read timeout: a streamed generation can stay open for a long time.
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
    private val json: Json = Json { ignoreUnknownKeys = true },
) {

    /**
     * POSTs to `<baseUrl>/api/chat` with `stream: true` and emits each
     * `message.content` delta as it arrives over NDJSON.
     *
     * The flow runs on [Dispatchers.IO]; cancelling the collector cancels the
     * HTTP call. Completes when the server sends `done: true`.
     */
    fun streamChat(
        baseUrl: String,
        model: String,
        history: List<OllamaMessage>,
    ): Flow<String> = flow {
        val payload = OllamaRequest(model = model, messages = history, stream = true)
        val body = json.encodeToString(OllamaRequest.serializer(), payload)
            .toRequestBody(JSON_MEDIA_TYPE)

        val request = Request.Builder()
            .url(buildUrl(baseUrl, "api/chat"))
            .post(body)
            .build()

        val call = client.newCall(request)
        // Make sure cancelling the coroutine aborts the in-flight HTTP request.
        coroutineContext[kotlinx.coroutines.Job]?.invokeOnCompletion {
            if (!call.isCanceled()) call.cancel()
        }

        call.execute().use { response ->
            if (!response.isSuccessful) {
                error("Server returned HTTP ${response.code}: ${response.message}")
            }
            val source = response.body?.source()
                ?: error("Empty response body from server")

            while (!source.exhausted()) {
                coroutineContext.ensureActive()
                val line = source.readUtf8Line() ?: break
                if (line.isBlank()) continue

                val chunk = json.decodeFromString(OllamaResponse.serializer(), line)
                chunk.message?.content
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { emit(it) }

                if (chunk.done) break
            }
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Fetches the list of installed model names from `<baseUrl>/api/tags`.
     * Suspending one-shot call (not streamed). Throws on a non-2xx response.
     */
    suspend fun fetchModels(baseUrl: String): List<String> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(buildUrl(baseUrl, "api/tags"))
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("Server returned HTTP ${response.code}: ${response.message}")
            }
            val payload = response.body?.string().orEmpty()
            json.decodeFromString(OllamaTagsResponse.serializer(), payload)
                .models
                .map { it.name }
                .sorted()
        }
    }

    private fun buildUrl(baseUrl: String, path: String): String {
        val base = baseUrl.trim().trimEnd('/')
        return "$base/$path"
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
