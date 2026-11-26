package org.librepad.browser.ai

import kotlin.math.ln

object GeminiBridgeFormatter {

    private val PORTUGUESE_AND_ENGLISH_STOPWORDS = setOf(
        "de", "da", "do", "das", "dos", "em", "no", "na", "nos", "nas", "um", "uma",
        "uns", "umas", "para", "por", "com", "sem", "que", "se", "ao", "aos", "ou",
        "as", "os", "ele", "ela", "isso", "isto", "como", "mais", "mas", "foi", "sao",
        "ser", "ter", "seu", "sua", "seus", "suas", "the", "and", "for", "that", "with",
        "this", "from", "are", "was", "were", "have", "has", "had", "not", "but", "you",
        "all", "can", "her", "his", "they", "will", "one", "about", "into", "than", "its"
    )

    /**
     * Formats a clean prompt ready to be injected into `gemini.google.com` Split-View
     * or sent to a local/cloud LLM with full page context.
     */
    fun buildGeminiWebPrompt(
        instruction: String,
        context: PageContextSnapshot?,
        maxContentChars: Int = 10000
    ): String {
        val sb = StringBuilder()
        sb.appendLine(instruction.trim())

        if (context != null && (context.hasMeaningfulContent || context.url.isNotBlank())) {
            sb.appendLine()
            sb.appendLine("--- Contexto da Aba Aberta no LibrePad ---")
            if (context.title.isNotBlank()) {
                sb.appendLine("Título: ${context.title}")
            }
            if (context.url.isNotBlank()) {
                sb.appendLine("URL: ${context.url}")
            }
            if (context.selection.isNotBlank()) {
                sb.appendLine()
                sb.appendLine("Trecho selecionado pelo usuário:")
                sb.appendLine("\"\"\"")
                sb.appendLine(context.selection.take(4000))
                sb.appendLine("\"\"\"")
            }
            if (context.headings.isNotEmpty()) {
                sb.appendLine()
                sb.appendLine("Estrutura de tópicos:")
                context.headings.take(10).forEach { sb.appendLine("• $it") }
            }
            if (context.content.isNotBlank()) {
                sb.appendLine()
                sb.appendLine("Conteúdo extraído da página:")
                sb.appendLine(context.content.take(maxContentChars))
            }
        }
        return sb.toString().trim()
    }

    /**
     * Pure on-device extractive analyzer (TF-IDF + positional & heading boost) so the user
     * gets instant offline summaries on tablets even without configuring an API key or Ollama.
     */
    fun buildOfflineExtractiveSummary(
        userPrompt: String,
        context: PageContextSnapshot?
    ): String {
        if (context == null || !context.hasMeaningfulContent) {
            return buildString {
                appendLine("Nenhum conteúdo textual foi detectado na aba ativa ainda.")
                appendLine()
                appendLine("Dica: Abra qualquer artigo/site na aba principal ou alterne para a guia **Gemini Web** ao lado para conversar diretamente usando seu login Google.")
            }.trim()
        }

        val sourceText = if (context.selection.isNotBlank() &&
            userPrompt.contains("sele", ignoreCase = true)
        ) {
            context.selection
        } else {
            context.content.ifBlank { context.selection.ifBlank { context.description } }
        }

        val sentences = sourceText
            .split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.length in 35..420 }
            .distinct()

        val termFreq = HashMap<String, Int>()
        for (sentence in sentences) {
            tokenize(sentence).forEach { token ->
                termFreq[token] = (termFreq[token] ?: 0) + 1
            }
        }

        val titleTokens = tokenize(context.title).toSet()
        val rankedSentences = sentences.mapIndexed { idx, sentence ->
            val tokens = tokenize(sentence)
            val lexicalScore = if (tokens.isEmpty()) 0.0 else {
                tokens.sumOf { tok ->
                    val tf = (termFreq[tok] ?: 1).toDouble()
                    val titleBoost = if (tok in titleTokens) 2.2 else 1.0
                    ln(1.0 + tf) * titleBoost
                } / (tokens.size.toDouble().coerceAtLeast(4.0))
            }
            val positionBoost = when {
                idx == 0 -> 1.35
                idx < 4 -> 1.18
                else -> 1.0
            }
            val numericBoost = if (sentence.any { it.isDigit() }) 1.12 else 1.0
            Triple(idx, sentence, lexicalScore * positionBoost * numericBoost)
        }
            .sortedByDescending { it.third }
            .take(5)
            .sortedBy { it.first }
            .map { it.second }

        val readMinutes = (context.wordCount / 200).coerceAtLeast(1)

        return buildString {
            appendLine("### Resumo Local Offline (LibrePad)")
            if (context.title.isNotBlank()) {
                appendLine("**Página:** ${context.title}")
            }
            appendLine("**Leitura estimada:** ~${context.wordCount} palavras (~$readMinutes min)")
            appendLine()

            if (context.selection.isNotBlank()) {
                appendLine("**Trecho Selecionado:**")
                appendLine("> ${context.selection.take(360)}${if (context.selection.length > 360) "…" else ""}")
                appendLine()
            }

            if (rankedSentences.isNotEmpty()) {
                appendLine("** Ideias Principais Extraídas:**")
                rankedSentences.forEach { s ->
                    appendLine("- $s")
                }
            } else {
                appendLine(sourceText.take(700))
            }

            if (context.headings.isNotEmpty()) {
                appendLine()
                appendLine("**Seções da Página:**")
                context.headings.take(6).forEach { h ->
                    appendLine("- $h")
                }
            }

            appendLine()
            append("_Modo offline ativo (zero dados enviados). Para respostas generativas completas, use a guia **Gemini Web** com sua conta Google ou configure sua chave Gemini API / Ollama nas configurações de IA._")
        }.trim()
    }

    private fun tokenize(text: String): List<String> {
        return text.lowercase()
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 3 && it !in PORTUGUESE_AND_ENGLISH_STOPWORDS }
    }
}
