package com.example.llmchat.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A persisted conversation. [updatedAt] drives the sidebar's recent-first order. */
@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val updatedAt: Long,
)
