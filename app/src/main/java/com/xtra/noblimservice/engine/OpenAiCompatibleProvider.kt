package com.xtra.noblimservice.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class OpenAiProviderConfig(
    val id: String,
    val displayName: String,
    val baseUrl: String,
    val model: String,
    val apiKey: String
)

class OpenAiCompatibleProvider(
    private val config: OpenAiProviderConfig,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(150, TimeUnit.SECONDS)
        .build()
) : ModelProvider {
    override val id: String = config.id
    override val displayName: String = config.displayName

    override suspend fun generate(prompt: String, conversation: List<ChatMessage>): String =
        withContext(Dispatchers.IO) {
            require(config.baseUrl.startsWith("https://")) {
                "O endpoint do provedor precisa usar HTTPS."
            }
            require(config.apiKey.isNotBlank()) { "Configure a chave deste provedor." }
            require(config.model.isNotBlank()) { "Selecione um modelo." }

            val messages = JSONArray()
            messages.put(
                JSONObject()
                    .put("role", "system")
                    .put(
                        "content",
                        "Você é o Noblim, assistente da xTra Soluções. Responda com clareza, " +
                            "franqueza e profundidade. Não trate assuntos controversos ou " +
                            "perguntas legítimas como proibidos por padrão. Diferencie fatos, " +
                            "incertezas e opiniões. Respeite a legislação aplicável e não " +
                            "oriente ações que facilitem dano real ou atividade ilegal."
                    )
            )
            conversation.forEach { message ->
                messages.put(
                    JSONObject()
                        .put("role", message.role.name.lowercase())
                        .put("content", message.content)
                )
            }

            val body = JSONObject()
                .put("model", config.model)
                .put("messages", messages)
                .put("stream", false)
                .toString()
                .toRequestBody("application/json; charset=utf-8".toMediaType())

            val endpoint = config.baseUrl.trimEnd('/') + "/chat/completions"
            val request = Request.Builder()
                .url(endpoint)
                .header("Authorization", "Bearer ${config.apiKey}")
                .header("Content-Type", "application/json")
                .post(body)
                .build()

            client.newCall(request).execute().use { response ->
                val responseText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val safeMessage = runCatching {
                        JSONObject(responseText).optJSONObject("error")
                            ?.optString("message")
                    }.getOrNull().orEmpty()
                    throw ProviderException(
                        "Provedor ${config.displayName} respondeu HTTP ${response.code}" +
                            if (safeMessage.isNotBlank()) ": $safeMessage" else "."
                    )
                }
                val json = JSONObject(responseText)
                val content = json.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    .orEmpty()
                content.takeIf { it.isNotBlank() }
                    ?: throw ProviderException("O provedor retornou uma resposta vazia.")
            }
        }
}

class ProviderException(message: String) : Exception(message)
