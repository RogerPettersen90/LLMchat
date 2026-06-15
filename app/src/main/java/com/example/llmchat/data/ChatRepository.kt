package com.example.llmchat.data

import com.example.llmchat.data.local.ChatDao
import com.example.llmchat.data.local.ChatMessageEntity
import com.example.llmchat.data.local.ChatSessionEntity

/**
 * Persistence layer for chat history, backed by the Room [ChatDao]. All calls are
 * suspending and main-safe (Room dispatches to its own executor). The ViewModel maps
 * the returned entities onto its UI models.
 */
class ChatRepository(private val dao: ChatDao) {

    suspend fun getSessions(): List<ChatSessionEntity> = dao.getSessions()

    suspend fun getMessages(sessionId: Long): List<ChatMessageEntity> = dao.getMessages(sessionId)

    suspend fun createSession(title: String): Long =
        dao.insertSession(ChatSessionEntity(title = title, updatedAt = now()))

    suspend fun renameSession(id: Long, title: String) = dao.updateSession(id, title, now())

    suspend fun touchSession(id: Long) = dao.touchSession(id, now())

    suspend fun addMessage(sessionId: Long, role: String, content: String): Long =
        dao.insertMessage(
            ChatMessageEntity(sessionId = sessionId, role = role, content = content, createdAt = now()),
        )

    suspend fun updateMessage(id: Long, content: String) = dao.updateMessageContent(id, content)

    suspend fun deleteSession(id: Long) = dao.deleteSession(id)

    suspend fun clearMessages(sessionId: Long) = dao.deleteMessages(sessionId)

    private fun now(): Long = System.currentTimeMillis()
}
