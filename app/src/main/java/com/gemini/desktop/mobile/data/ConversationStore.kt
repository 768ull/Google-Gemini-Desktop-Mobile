package com.gemini.desktop.mobile.data

import android.content.Context
import com.gemini.desktop.mobile.model.GeminiAttachment
import com.gemini.desktop.mobile.model.GeminiConversation
import com.gemini.desktop.mobile.model.GeminiMessage
import org.json.JSONArray
import org.json.JSONObject

class ConversationStore(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences("gemini_conversation_store", Context.MODE_PRIVATE)

    @Synchronized
    fun load(): List<GeminiConversation> {
        val raw = preferences.getString(KEY_CONVERSATIONS, "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    add(array.getJSONObject(index).toConversation())
                }
            }.sortedByDescending { it.updatedAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun save(conversations: List<GeminiConversation>) {
        val array = JSONArray()
        conversations.sortedByDescending { it.updatedAt }
            .take(MAX_CONVERSATIONS)
            .forEach { conversation ->
                array.put(conversation.toJson())
            }
        preferences.edit().putString(KEY_CONVERSATIONS, array.toString()).apply()
    }

    private fun GeminiConversation.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("model", model)
        .put("updatedAt", updatedAt)
        .put("messages", JSONArray().apply {
            messages.takeLast(MAX_MESSAGES).forEach { put(it.toJson()) }
        })

    private fun GeminiMessage.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("role", role)
        .put("text", text)
        .put("createdAt", createdAt)
        .put("attachments", JSONArray().apply {
            attachments.forEach { attachment ->
                put(
                    JSONObject()
                        .put("id", attachment.id)
                        .put("name", attachment.name)
                        .put("mimeType", attachment.mimeType)
                        .put("uri", attachment.uri)
                        .put("sizeBytes", attachment.sizeBytes)
                )
            }
        })

    private fun JSONObject.toConversation(): GeminiConversation =
        GeminiConversation(
            id = optString("id"),
            title = optString("title", "Nova conversa"),
            model = optString("model", "gemini-2.5-flash"),
            updatedAt = optLong("updatedAt", System.currentTimeMillis()),
            messages = optJSONArray("messages").toMessageList()
        )

    private fun JSONArray?.toMessageList(): List<GeminiMessage> {
        if (this == null) return emptyList()
        return buildList {
            for (index in 0 until length()) {
                val item = optJSONObject(index) ?: continue
                val attachmentsArray = item.optJSONArray("attachments")
                val attachments = buildList {
                    if (attachmentsArray != null) {
                        for (attachmentIndex in 0 until attachmentsArray.length()) {
                            val attachment = attachmentsArray.optJSONObject(attachmentIndex) ?: continue
                            add(
                                GeminiAttachment(
                                    id = attachment.optString("id"),
                                    name = attachment.optString("name"),
                                    mimeType = attachment.optString("mimeType", "application/octet-stream"),
                                    uri = attachment.optString("uri"),
                                    sizeBytes = attachment.optLong("sizeBytes")
                                )
                            )
                        }
                    }
                }
                add(
                    GeminiMessage(
                        id = item.optString("id"),
                        role = item.optString("role", "user"),
                        text = item.optString("text"),
                        createdAt = item.optLong("createdAt", System.currentTimeMillis()),
                        attachments = attachments
                    )
                )
            }
        }
    }

    private companion object {
        const val KEY_CONVERSATIONS = "conversations_v1"
        const val MAX_CONVERSATIONS = 100
        const val MAX_MESSAGES = 150
    }
}
