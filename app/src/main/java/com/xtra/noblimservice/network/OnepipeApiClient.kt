package com.xtra.noblimservice.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Authenticated client for the Noblim-owned Onepipe API. */
class OnepipeApiClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(150, TimeUnit.SECONDS)
        .build()
) {
    suspend fun generate(baseUrl: String, firebaseIdToken: String, prompt: String): String =
        withContext(Dispatchers.IO) {
            val normalizedUrl = baseUrl.trim().trimEnd('/')
            require(normalizedUrl.startsWith("https://")) {
                "O servidor Onepipe precisa usar HTTPS."
            }
            require(firebaseIdToken.isNotBlank()) { "A sessão Firebase expirou. Entre novamente." }
            require(prompt.isNotBlank() && prompt.length <= 12000) { "A mensagem está vazia ou muito longa." }

            val body = JSONObject()
                .put("prompt", prompt)
                .put("max_new_tokens", 256)
                .toString()
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url("$normalizedUrl/v1/generate")
                .header("Authorization", "Bearer $firebaseIdToken")
                .header("Content-Type", "application/json")
                .post(body)
                .build()

            client.newCall(request).execute().use { response ->
                val responseBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = runCatching {
                        JSONObject(responseBody).optString("detail")
                    }.getOrNull().orEmpty()
                    throw IOException(
                        when (response.code) {
                            401 -> "Sua sessão não foi autorizada. Entre novamente."
                            503 -> "O servidor Onepipe ainda não está pronto ou não foi configurado."
                            else -> "O servidor Noblim respondeu HTTP ${response.code}" +
                                if (detail.isNotBlank()) ": $detail" else "."
                        }
                    )
                }
                val text = JSONObject(responseBody).optString("text")
                text.takeIf { it.isNotBlank() }
                    ?: throw IOException("O Onepipe retornou uma resposta vazia.")
            }
        }
}
