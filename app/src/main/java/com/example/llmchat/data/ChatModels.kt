package com.example.llmchat.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Roles understood by the Ollama chat endpoint. */
object Role {
    const val USER = "user"
    const val ASSISTANT = "assistant"
    const val SYSTEM = "system"
}

/**
 * UI-facing chat message. [content] is mutated in place on the assistant message
 * while tokens stream in, so the list only ever holds stable identities.
 */
data class ChatMessage(
    val id: Long,
    val role: String,
    val content: String,
    val isStreaming: Boolean = false,
) {
    val isUser: Boolean get() = role == Role.USER
}

// ---- Wire format: request ------------------------------------------------

@Serializable
data class OllamaMessage(
    val role: String,
    val content: String,
)

@Serializable
data class OllamaRequest(
    val model: String,
    val messages: List<OllamaMessage>,
    val stream: Boolean = true,
)

// ---- Wire format: streamed response (one JSON object per NDJSON line) -----

@Serializable
data class OllamaResponse(
    val model: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    val message: OllamaMessage? = null,
    val done: Boolean = false,
    @SerialName("done_reason") val doneReason: String? = null,
)

// ---- Wire format: model listing (GET /api/tags) ---------------------------

@Serializable
data class OllamaModel(
    val name: String,
    val model: String? = null,
)

@Serializable
data class OllamaTagsResponse(
    val models: List<OllamaModel> = emptyList(),
)
