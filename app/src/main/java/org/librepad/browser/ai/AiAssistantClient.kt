package org.librepad.browser.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class AiAssistantClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(75, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val systemPrompt = """
        Você é o Assistente Nativo de IA do navegador LibrePad (baseado na arquitetura de privacidade do LibreWolf para tablets).
        Responda sempre em português claro, direto, bem formatado em Markdown conciso e fiel aos dados presentes no contexto da aba aberta quando fornecido.
        Nunca invente citações que não estejam no texto da página; se algo vier do seu conhecimento geral além da página, deixe isso explícito.
    """.trimIndent()

    suspend fun sendPrompt(
        userMessage: String,
        history: List<AiChatMessage>,
        pageContext: PageContextSnapshot?,
        settings: AiSettingsState
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val effectiveContext = if (settings.includePageContextAutomatically) pageContext else null

            when (settings.backendProvider) {
                AiBackendProvider.OFFLINE_EXTRACTIVE -> {
                    val summary = GeminiBridgeFormatter.buildOfflineExtractiveSummary(
                        userPrompt = userMessage,
                        context = effectiveContext
                    )
                    summary to "Offline Local"
                }

                AiBackendProvider.GEMINI_API -> {
                    if (settings.geminiApiKey.isBlank()) {
                        // Graceful fallback to offline extractive summary with clear guidance
                        val fallback = GeminiBridgeFormatter.buildOfflineExtractiveSummary(
                            userPrompt = userMessage,
                            context = effectiveContext
                        ) + "\n\n---\n💡 **Chave Gemini API ainda não configurada:** Toque no ícone ⚙️ de IA para inserir sua chave `AIza...` do Google AI Studio, ou clique na aba **Gemini Web (Conta Google)** acima para usar o Gemini oficial logado gratuitamente!"
                        fallback to "Fallback Local (Sem API Key)"
                    } else {
                        val answer = callGeminiRestApi(
                            userMessage = userMessage,
                            history = history,
                            pageContext = effectiveContext,
                            apiKey = settings.geminiApiKey,
                            model = settings.geminiModel
                        )
                        answer to "Gemini (${settings.geminiModel})"
                    }
                }

                AiBackendProvider.OLLAMA_LOCAL -> {
                    val answer = callOllamaApi(
                        userMessage = userMessage,
                        history = history,
                        pageContext = effectiveContext,
                        endpoint = settings.ollamaEndpoint,
                        model = settings.ollamaModel
                    )
                    answer to "Ollama (${settings.ollamaModel})"
                }

                AiBackendProvider.OPENAI_COMPAT -> {
                    val answer = callOpenAiCompatibleApi(
                        userMessage = userMessage,
                        history = history,
                        pageContext = effectiveContext,
                        endpoint = settings.openAiEndpoint,
                        apiKey = settings.openAiApiKey,
                        model = settings.openAiModel
                    )
                    answer to "IA Local/API (${settings.openAiModel})"
                }
            }
        }
    }

    private fun callGeminiRestApi(
        userMessage: String,
        history: List<AiChatMessage>,
        pageContext: PageContextSnapshot?,
        apiKey: String,
        model: String
    ): String {
        val cleanModel = model.trim().removePrefix("models/").ifBlank { "gemini-2.5-flash" }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent?key=$apiKey"

        val contentsArray = JSONArray()
        // Keep recent history turns to preserve token efficiency
        history.filter { !it.isError }.takeLast(8).forEach { msg ->
            contentsArray.put(
                JSONObject().apply {
                    put("role", if (msg.isUser) "user" else "model")
                    put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
                }
            )
        }

        val enrichedPrompt = GeminiBridgeFormatter.buildGeminiWebPrompt(
            instruction = userMessage,
            context = pageContext,
            maxContentChars = 14000
        )
        contentsArray.put(
            JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", enrichedPrompt)))
            }
        )

        val payload = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemPrompt))
                )
            )
            put("contents", contentsArray)
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.35)
                    put("maxOutputTokens", 2048)
                }
            )
        }

        val cleanToken = apiKey.trim()
        val request = buildGeminiRequest(cleanModel, cleanToken, payload)

        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val errMsg = runCatching {
                    JSONObject(rawBody).optJSONObject("error")?.optString("message")
                }.getOrNull().orEmpty().ifBlank { "HTTP ${response.code}" }
                throw IllegalStateException("Erro Gemini API: $errMsg")
            }

            val root = JSONObject(rawBody)
            val candidates = root.optJSONArray("candidates")
            if (candidates == null || candidates.length() == 0) {
                throw IllegalStateException("Gemini não retornou candidatos para esta solicitação.")
            }
            val parts = candidates.getJSONObject(0)
                .optJSONObject("content")
                ?.optJSONArray("parts")

            val sb = StringBuilder()
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    sb.append(parts.getJSONObject(i).optString("text", ""))
                }
            }
            return sb.toString().trim().ifBlank { "Resposta vazia recebida do modelo." }
        }
    }

    private fun callOllamaApi(
        userMessage: String,
        history: List<AiChatMessage>,
        pageContext: PageContextSnapshot?,
        endpoint: String,
        model: String
    ): String {
        val base = endpoint.trim().trimEnd('/')
        val url = if (base.endsWith("/api/chat")) base else "$base/api/chat"

        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        history.filter { !it.isError }.takeLast(6).forEach { msg ->
            messages.put(
                JSONObject()
                    .put("role", if (msg.isUser) "user" else "assistant")
                    .put("content", msg.text)
            )
        }
        val promptWithPage = GeminiBridgeFormatter.buildGeminiWebPrompt(
            instruction = userMessage,
            context = pageContext,
            maxContentChars = 10000
        )
        messages.put(JSONObject().put("role", "user").put("content", promptWithPage))

        val payload = JSONObject().apply {
            put("model", model.trim().ifBlank { "gemma3:4b" })
            put("messages", messages)
            put("stream", false)
        }

        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Falha ao conectar no Ollama ($url): HTTP ${response.code}")
            }
            val json = JSONObject(rawBody)
            return json.optJSONObject("message")?.optString("content")
                ?.trim()
                ?.ifBlank { null }
                ?: json.optString("response", "Sem conteúdo retornado pelo Ollama.")
        }
    }

    private fun callOpenAiCompatibleApi(
        userMessage: String,
        history: List<AiChatMessage>,
        pageContext: PageContextSnapshot?,
        endpoint: String,
        apiKey: String,
        model: String
    ): String {
        val base = endpoint.trim().trimEnd('/')
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"

        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        history.filter { !it.isError }.takeLast(6).forEach { msg ->
            messages.put(
                JSONObject()
                    .put("role", if (msg.isUser) "user" else "assistant")
                    .put("content", msg.text)
            )
        }
        val promptWithPage = GeminiBridgeFormatter.buildGeminiWebPrompt(
            instruction = userMessage,
            context = pageContext,
            maxContentChars = 10000
        )
        messages.put(JSONObject().put("role", "user").put("content", promptWithPage))

        val payload = JSONObject().apply {
            put("model", model.trim().ifBlank { "local-model" })
            put("messages", messages)
            put("temperature", 0.35)
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
        if (apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
        }

        httpClient.newCall(reqBuilder.build()).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Erro no servidor de IA ($url): HTTP ${response.code}")
            }
            val json = JSONObject(rawBody)
            val choices = json.optJSONArray("choices")
            if (choices == null || choices.length() == 0) {
                throw IllegalStateException("Nenhuma resposta retornada pelo endpoint compatível OpenAI.")
            }
            return choices.getJSONObject(0)
                .optJSONObject("message")
                ?.optString("content")
                ?.trim()
                .orEmpty()
                .ifBlank { "Resposta vazia do modelo." }
        }
    }

    /**
     * Google AI Overview-style search synthesizer for DuckDuckGo.
     * Reuses the exact same configured API ([AiSettingsState]) while minimizing token burn:
     * sends only top 5 compact snippets (~150-240 input tokens) and caps output at 260 tokens.
     */
    suspend fun summarizeDuckDuckGoSearch(
        query: String,
        snippets: List<Pair<String, String>>,
        settings: AiSettingsState
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val compactSnippets = snippets.take(5).mapIndexed { idx, (title, snippet) ->
                "${idx + 1}. ${title.take(85)}: ${snippet.take(160)}"
            }.joinToString("\n")

            val compactSystem = "Você é o Modo IA de busca (estilo Google AI Overview). " +
                "Responda em português direto, em no máximo 1 parágrafo curto + 3 tópicos (máx. 110 palavras), usando apenas os trechos."
            val compactPrompt = "Busca: $query\nFontes:\n$compactSnippets"

            when (settings.backendProvider) {
                AiBackendProvider.OFFLINE_EXTRACTIVE -> {
                    buildLocalSnippetOverview(query, snippets) to "Local Offline (0 tokens)"
                }

                AiBackendProvider.GEMINI_API -> {
                    if (settings.geminiApiKey.isBlank()) {
                        buildLocalSnippetOverview(query, snippets) to "Síntese Local (Conecte sua Conta Google ⚙️ para IA)"
                    } else {
                        val cleanModel = settings.geminiModel.trim().removePrefix("models/").ifBlank { "gemini-2.5-flash" }
                        val payload = JSONObject().apply {
                            put(
                                "systemInstruction",
                                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", compactSystem)))
                            )
                            put(
                                "contents",
                                JSONArray().put(
                                    JSONObject().apply {
                                        put("role", "user")
                                        put("parts", JSONArray().put(JSONObject().put("text", compactPrompt)))
                                    }
                                )
                            )
                            put(
                                "generationConfig",
                                JSONObject().apply {
                                    put("temperature", 0.2)
                                    put("maxOutputTokens", 260)
                                }
                            )
                        }
                        val req = buildGeminiRequest(cleanModel, settings.geminiApiKey.trim(), payload)
                        httpClient.newCall(req).execute().use { res ->
                            val body = res.body?.string().orEmpty()
                            if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
                            val text = JSONObject(body)
                                .optJSONArray("candidates")
                                ?.optJSONObject(0)
                                ?.optJSONObject("content")
                                ?.optJSONArray("parts")
                                ?.optJSONObject(0)
                                ?.optString("text")
                                ?.trim()
                                .orEmpty()
                            text.ifBlank { buildLocalSnippetOverview(query, snippets) } to "Gemini • Econômico"
                        }
                    }
                }

                AiBackendProvider.OLLAMA_LOCAL -> {
                    val base = settings.ollamaEndpoint.trim().trimEnd('/')
                    val url = if (base.endsWith("/api/chat")) base else "$base/api/chat"
                    val messages = JSONArray()
                        .put(JSONObject().put("role", "system").put("content", compactSystem))
                        .put(JSONObject().put("role", "user").put("content", compactPrompt))
                    val payload = JSONObject().apply {
                        put("model", settings.ollamaModel.trim().ifBlank { "gemma3:4b" })
                        put("messages", messages)
                        put("stream", false)
                        put("options", JSONObject().put("num_predict", 220).put("temperature", 0.2))
                    }
                    val req = Request.Builder().url(url).post(payload.toString().toRequestBody(jsonMediaType)).build()
                    httpClient.newCall(req).execute().use { res ->
                        val body = res.body?.string().orEmpty()
                        if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
                        val text = JSONObject(body).optJSONObject("message")?.optString("content")?.trim().orEmpty()
                        text.ifBlank { buildLocalSnippetOverview(query, snippets) } to "Ollama • Econômico"
                    }
                }

                AiBackendProvider.OPENAI_COMPAT -> {
                    val base = settings.openAiEndpoint.trim().trimEnd('/')
                    val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
                    val messages = JSONArray()
                        .put(JSONObject().put("role", "system").put("content", compactSystem))
                        .put(JSONObject().put("role", "user").put("content", compactPrompt))
                    val payload = JSONObject().apply {
                        put("model", settings.openAiModel.trim().ifBlank { "local-model" })
                        put("messages", messages)
                        put("max_tokens", 240)
                        put("temperature", 0.2)
                    }
                    val reqB = Request.Builder().url(url).post(payload.toString().toRequestBody(jsonMediaType))
                    if (settings.openAiApiKey.isNotBlank()) {
                        reqB.header("Authorization", "Bearer ${settings.openAiApiKey.trim()}")
                    }
                    httpClient.newCall(reqB.build()).execute().use { res ->
                        val body = res.body?.string().orEmpty()
                        if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
                        val text = JSONObject(body)
                            .optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("message")
                            ?.optString("content")
                            ?.trim()
                            .orEmpty()
                        text.ifBlank { buildLocalSnippetOverview(query, snippets) } to "IA API • Econômico"
                    }
                }
            }
        }
    }

    private fun buildGeminiRequest(
        cleanModel: String,
        tokenOrKey: String,
        payload: JSONObject
    ): Request {
        val baseUrl = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent"
        val isOAuthToken = tokenOrKey.startsWith("ya29.")
        val builder = Request.Builder()
            .post(payload.toString().toRequestBody(jsonMediaType))

        return if (isOAuthToken) {
            builder
                .url(baseUrl)
                .header("Authorization", "Bearer $tokenOrKey")
                .build()
        } else {
            builder
                .url("$baseUrl?key=$tokenOrKey")
                .build()
        }
    }

    private fun buildLocalSnippetOverview(query: String, snippets: List<Pair<String, String>>): String {
        if (snippets.isEmpty()) return "Sem trechos suficientes para resumir \"$query\"."
        return buildString {
            appendLine("Resumo rápido de **$query** a partir dos principais resultados:")
            snippets.take(3).forEach { (title, snippet) ->
                appendLine("• **$title**: $snippet")
            }
        }.trim()
    }
}
