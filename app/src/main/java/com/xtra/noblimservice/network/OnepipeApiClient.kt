package com.xtra.noblimservice.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Authenticated client for the build-configured Noblim-owned Onepipe API. */
class OnepipeApiClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(150, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
) {
    suspend fun generate(baseUrl: String, firebaseIdToken: String, prompt: String): String =
        withContext(Dispatchers.IO) {
            require(firebaseIdToken.isNotBlank()) { "A sessão Firebase expirou. Entre novamente." }
            require(prompt.isNotBlank() && prompt.length <= 12000) { "A mensagem está vazia ou muito longa." }

            val endpoint = onepipeGenerateUrl(baseUrl)
            val body = JSONObject()
                .put("prompt", prompt)
                .put("max_new_tokens", 256)
                .toString()
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url(endpoint)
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
                            301, 302, 303, 307, 308 -> "O servidor Onepipe redirecionou a solicitação. Verifique a URL oficial configurada no aplicativo."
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

    suspend fun prepareAudio(baseUrl: String, firebaseIdToken: String, fileName: String, mimeType: String, bytes: ByteArray): JSONObject =
        processMedia(baseUrl, firebaseIdToken, "audio/prepare", fileName, mimeType, bytes)

    suspend fun extractVideoKeyframes(baseUrl: String, firebaseIdToken: String, fileName: String, mimeType: String, bytes: ByteArray): JSONObject =
        processMedia(baseUrl, firebaseIdToken, "video/keyframes", fileName, mimeType, bytes)

    private suspend fun processMedia(
        baseUrl: String,
        firebaseIdToken: String,
        operation: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): JSONObject = withContext(Dispatchers.IO) {
        require(firebaseIdToken.isNotBlank()) { "A sessão Firebase expirou. Entre novamente." }
        require(bytes.isNotEmpty() && bytes.size <= 20 * 1024 * 1024) { "O arquivo precisa ter até 20 MiB." }
        val endpoint = onepipeMediaUrl(baseUrl, operation)
        val media = bytes.toRequestBody((mimeType.ifBlank { "application/octet-stream" }).toMediaType())
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", fileName, media)
            .build()
        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $firebaseIdToken")
            .post(body)
            .build()
        client.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = runCatching { JSONObject(responseBody).optString("detail") }.getOrNull().orEmpty()
                throw IOException(
                    when (response.code) {
                        301, 302, 303, 307, 308 -> "O servidor Noblim redirecionou o envio. Verifique a URL configurada."
                        401 -> "Sua sessão não foi autorizada. Entre novamente."
                        413 -> "O arquivo ultrapassa o limite de 20 MiB."
                        422 -> if (detail.isNotBlank()) detail else "O arquivo de mídia não pôde ser processado."
                        503 -> "As ferramentas de mídia do worker ainda não estão disponíveis."
                        else -> "O servidor Noblim respondeu HTTP ${response.code}" + if (detail.isNotBlank()) ": $detail" else "."
                    }
                )
            }
            JSONObject(responseBody)
        }
    }
}

internal fun onepipeGenerateUrl(baseUrl: String): HttpUrl {
    val url = baseUrl.trim().toHttpUrlOrNull()
        ?: throw IllegalArgumentException("A URL oficial do servidor Onepipe é inválida.")
    require(url.isHttps && url.username.isEmpty() && url.password.isEmpty()) {
        "O servidor Onepipe precisa usar HTTPS e não pode conter credenciais na URL."
    }
    require(url.encodedPath == "/" && url.query == null && url.fragment == null) {
        "Configure apenas a origem HTTPS do servidor Onepipe, sem caminho ou parâmetros."
    }
    return url.newBuilder()
        .addPathSegment("v1")
        .addPathSegment("generate")
        .build()
}

internal fun onepipeMediaUrl(baseUrl: String, operation: String): HttpUrl {
    require(operation == "audio/prepare" || operation == "video/keyframes") {
        "Operação de mídia não permitida."
    }
    val url = baseUrl.trim().toHttpUrlOrNull()
        ?: throw IllegalArgumentException("A URL oficial do servidor Onepipe é inválida.")
    require(url.isHttps && url.username.isEmpty() && url.password.isEmpty()) {
        "O servidor Onepipe precisa usar HTTPS e não pode conter credenciais na URL."
    }
    require(url.encodedPath == "/" && url.query == null && url.fragment == null) {
        "Configure apenas a origem HTTPS do servidor Onepipe, sem caminho ou parâmetros."
    }
    return url.newBuilder().addPathSegments("v1/media/$operation").build()
}
