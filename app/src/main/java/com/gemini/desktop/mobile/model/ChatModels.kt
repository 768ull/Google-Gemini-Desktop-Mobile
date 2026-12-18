package com.gemini.desktop.mobile.model

data class GeminiAttachment(
    val id: String,
    val name: String,
    val mimeType: String,
    val uri: String,
    val sizeBytes: Long
)

data class GeminiMessage(
    val id: String,
    val role: String,
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
    val attachments: List<GeminiAttachment> = emptyList()
)

data class GeminiConversation(
    val id: String,
    val title: String,
    val model: String,
    val updatedAt: Long,
    val messages: List<GeminiMessage>
)

data class GeminiModel(
    val id: String,
    val displayName: String,
    val description: String = ""
)
