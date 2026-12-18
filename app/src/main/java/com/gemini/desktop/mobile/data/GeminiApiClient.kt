package com.gemini.desktop.mobile.data

import android.content.ContentResolver
import android.net.Uri
import android.util.Base64
import com.gemini.desktop.mobile.model.GeminiAttachment
import com.gemini.desktop.mobile.model.GeminiMessage
import com.gemini.desktop.mobile.model.GeminiModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class GeminiApiClient(private val contentResolver: ContentResolver) {

    suspend fun listModels(apiKey: String): List<GeminiModel> = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "Configure a chave da Gemini Developer API nas configurações." }
        val connection = openConnection(
            GOOGLE_GEMINI_API_BASE + "/models",
            "GET"
        ).apply {
            setRequestProperty("x-goog-api-key", apiKey)
        }
        try {
            val response = readResponse(connection)
            val models = response.optJSONArray("models") ?: JSONArray()
            buildList {
                for (index in 0 until models.length()) {
                    val item = models.optJSONObject(index) ?: continue
                    val methods = item.optJSONArray("supportedGenerationMethods") ?: JSONArray()
                    val supportsGenerate = (0 until methods.length()).any {
                        methods.optString(it) == "generateContent"
                    }
                    if (!supportsGenerate) continue
                    val id = item.optString("name").removePrefix("models/")
                    if (id.isBlank()) continue
                    add(
                        GeminiModel(
                            id = id,
                            displayName = item.optString("displayName", id),
                            description = item.optString("description")
                        )
                    )
                }
            }.sortedBy { it.displayName.lowercase() }
        } finally {
            connection.disconnect()
        }
    }

    suspend fun generate(
        apiKey: String,
        model: String,
        history: List<GeminiMessage>,
        prompt: String,
        attachments: List<GeminiAttachment>
    ): String = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "Configure a chave da Gemini Developer API nas configurações." }
        require(prompt.isNotBlank() || attachments.isNotEmpty()) { "Escreva uma mensagem ou anexe um arquivo." }

        val contents = JSONArray()
        history.takeLast(MAX_HISTORY_MESSAGES).forEach { message ->
            if (message.text.isBlank() && message.attachments.isEmpty()) return@forEach
            val parts = JSONArray()
            if (message.text.isNotBlank()) parts.put(JSONObject().put("text", message.text))
            message.attachments.forEach { attachment ->
                parts.put(attachmentPart(attachment))
            }
            contents.put(
                JSONObject()
                    .put("role", if (message.role == "model") "model" else "user")
                    .put("parts", parts)
            )
        }

        val currentParts = JSONArray()
        if (prompt.isNotBlank()) currentParts.put(JSONObject().put("text", prompt))
        attachments.forEach { currentParts.put(attachmentPart(it)) }
        contents.put(JSONObject().put("role", "user").put("parts", currentParts))

        val body = JSONObject()
            .put("contents", contents)
            .put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.7)
                    .put("topP", 0.95)
            )

        val modelId = model.removePrefix("models/")
        val connection = openConnection(
            GOOGLE_GEMINI_API_BASE + "/models/" +
                modelId + ":generateContent",
            "POST"
        ).apply {
            setRequestProperty("x-goog-api-key", apiKey)
        }
        try {
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.doOutput = true
            connection.outputStream.use { output ->
                output.write(body.toString().toByteArray(Charsets.UTF_8))
            }

            val response = readResponse(connection)
            val candidates = response.optJSONArray("candidates")
                ?: throw IllegalStateException("A API não retornou uma resposta. Verifique o acesso ao modelo.")
            if (candidates.length() == 0) {
                val feedback = response.optJSONObject("promptFeedback")
                    ?.optString("blockReason")
                throw IllegalStateException(
                    if (!feedback.isNullOrBlank()) "A solicitação foi bloqueada: $feedback"
                    else "O Gemini retornou uma resposta vazia."
                )
            }
            val parts = candidates.getJSONObject(0)
                .optJSONObject("content")
                ?.optJSONArray("parts")
                ?: throw IllegalStateException("A resposta do Gemini não continha texto.")
            buildString {
                for (index in 0 until parts.length()) {
                    val text = parts.optJSONObject(index)?.optString("text").orEmpty()
                    if (text.isNotBlank()) {
                        if (isNotEmpty()) append("\n")
                        append(text)
                    }
                }
            }.ifBlank { "O Gemini concluiu a resposta sem retornar texto." }
        } finally {
            connection.disconnect()
        }
    }

    suspend fun generateStreaming(
        apiKey: String,
        model: String,
        history: List<GeminiMessage>,
        prompt: String,
        attachments: List<GeminiAttachment>,
        onText: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "Configure a chave da Gemini Developer API nas configurações." }
        require(prompt.isNotBlank() || attachments.isNotEmpty()) { "Escreva uma mensagem ou anexe um arquivo." }

        val contents = JSONArray()
        history.takeLast(MAX_HISTORY_MESSAGES).forEach { message ->
            if (message.text.isBlank() && message.attachments.isEmpty()) return@forEach
            val parts = JSONArray()
            if (message.text.isNotBlank()) parts.put(JSONObject().put("text", message.text))
            message.attachments.forEach { parts.put(attachmentPart(it)) }
            contents.put(
                JSONObject()
                    .put("role", if (message.role == "model") "model" else "user")
                    .put("parts", parts)
            )
        }

        val currentParts = JSONArray()
        if (prompt.isNotBlank()) currentParts.put(JSONObject().put("text", prompt))
        attachments.forEach { currentParts.put(attachmentPart(it)) }
        contents.put(JSONObject().put("role", "user").put("parts", currentParts))

        val body = JSONObject()
            .put("contents", contents)
            .put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.7)
                    .put("topP", 0.95)
            )

        val connection = openConnection(
            GOOGLE_GEMINI_API_BASE + "/models/" +
                model.removePrefix("models/") + ":streamGenerateContent?alt=sse",
            "POST"
        ).apply {
            setRequestProperty("x-goog-api-key", apiKey)
            setRequestProperty("Accept", "text/event-stream")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            doOutput = true
        }

        val accumulated = StringBuilder()
        try {
            connection.outputStream.use { output ->
                output.write(body.toString().toByteArray(Charsets.UTF_8))
            }

            if (connection.responseCode !in 200..299) {
                readResponse(connection)
            }

            connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = reader.readLine() ?: break
                    if (!line.startsWith("data:")) continue

                    val payload = line.removePrefix("data:").trim()
                    if (payload.isBlank() || payload == "[DONE]") continue

                    val chunk = JSONObject(payload)
                    val candidates = chunk.optJSONArray("candidates") ?: JSONArray()
                    if (candidates.length() == 0) {
                        val reason = chunk.optJSONObject("promptFeedback")?.optString("blockReason")
                        if (!reason.isNullOrBlank()) {
                            throw IllegalStateException("A solicitação foi bloqueada: " + reason)
                        }
                        continue
                    }

                    val parts = candidates.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts") ?: JSONArray()
                    var changed = false
                    for (index in 0 until parts.length()) {
                        val partText = parts.optJSONObject(index)?.optString("text").orEmpty()
                        if (partText.isNotEmpty()) {
                            accumulated.append(partText)
                            changed = true
                        }
                    }
                    if (changed) {
                        val snapshot = accumulated.toString()
                        withContext(Dispatchers.Main) {
                            onText(snapshot)
                        }
                    }
                }
            }

            accumulated.toString().ifBlank {
                throw IllegalStateException("O Gemini encerrou a geração sem retornar texto.")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun attachmentPart(attachment: GeminiAttachment): JSONObject {
        val uri = Uri.parse(attachment.uri)
        val input = if (uri.scheme == "file") {
            uri.path?.let(::File)?.takeIf { it.isFile }?.inputStream()
        } else {
            contentResolver.openInputStream(uri)
        } ?: throw IllegalStateException("Não foi possível abrir o arquivo " + attachment.name + ".")

        val bytes = input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                total += count
                require(total <= MAX_ATTACHMENT_BYTES) {
                    "O arquivo " + attachment.name + " ultrapassa o limite de 15 MB por anexo."
                }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return JSONObject().put(
            "inlineData",
            JSONObject()
                .put("mimeType", attachment.mimeType.ifBlank { "application/octet-stream" })
                .put("data", encoded)
        )
    }

    private fun openConnection(url: String, method: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
        }

    private fun readResponse(connection: HttpURLConnection): JSONObject {
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (status !in 200..299) {
            val message = try {
                JSONObject(body).optJSONObject("error")?.optString("message")
            } catch (_: Exception) {
                null
            }
            throw IllegalStateException(
                message?.takeIf { it.isNotBlank() } ?: "Falha na Gemini API (HTTP " + status + ")."
            )
        }
        return JSONObject(body)
    }

    private companion object {
        // Calls go directly from Android to Google’s public Gemini API; no app proxy.
        const val GOOGLE_GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta"
        const val CONNECT_TIMEOUT_MS = 25_000
        const val READ_TIMEOUT_MS = 120_000
        const val MAX_ATTACHMENT_BYTES = 15 * 1024 * 1024
        const val MAX_HISTORY_MESSAGES = 30
    }
}
