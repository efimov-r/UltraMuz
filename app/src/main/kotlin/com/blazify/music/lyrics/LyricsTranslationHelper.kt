/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.lyrics

import android.content.Context
import com.blazify.music.R
import com.blazify.music.api.DeepLService
import com.blazify.music.api.MistralService
import com.blazify.music.api.OpenRouterService
import com.blazify.music.api.OpenRouterStreamingService
import com.blazify.music.constants.AiProviderKey
import com.blazify.music.constants.AiSystemPromptKey
import com.blazify.music.constants.DeeplApiKey
import com.blazify.music.constants.DeeplFormalityKey
import com.blazify.music.constants.OpenRouterApiKey
import com.blazify.music.constants.OpenRouterBaseUrlKey
import com.blazify.music.constants.OpenRouterDefaultBaseUrl
import com.blazify.music.constants.OpenRouterDefaultModel
import com.blazify.music.constants.OpenRouterModelKey
import com.blazify.music.constants.TranslateModeKey
import com.blazify.music.utils.dataStore
import kotlinx.coroutines.flow.first
import java.util.Locale

/**
 * Translates lyrics with the service chosen in the translation settings, on the listener's own key.
 */
object LyricsTranslationHelper {
    const val DEFAULT_PROVIDER = "OpenRouter"
    const val DEFAULT_MODE = "Literal"

    /** [lines] in [language], one line for each and in the same order. */
    suspend fun translate(
        context: Context,
        lines: List<String>,
        language: Locale,
    ): Result<List<String>> {
        val settings = context.dataStore.data.first()
        val provider = settings[AiProviderKey] ?: DEFAULT_PROVIDER
        val apiKey = settings[OpenRouterApiKey].orEmpty()
        // The address is saved when the service is chosen, so whoever chose Claude earlier still has
        // the one that turned every translation away.
        val baseUrl =
            (settings[OpenRouterBaseUrlKey] ?: OpenRouterDefaultBaseUrl)
                .replace("api.anthropic.com/v1/messages", "api.anthropic.com/v1/chat/completions")
        val model = settings[OpenRouterModelKey] ?: OpenRouterDefaultModel
        val mode = settings[TranslateModeKey] ?: DEFAULT_MODE
        val systemPrompt = settings[AiSystemPromptKey].orEmpty()
        val text = lines.joinToString("\n")
        // A model follows "Portuguese (Brazil)" more surely than a code like pt-BR.
        val languageName = language.getDisplayName(Locale.ENGLISH)

        return when (provider) {
            // DeepL only translates, so the mode has no say here.
            "DeepL" ->
                DeepLService.translate(
                    text = text,
                    targetLanguage = language.toLanguageTag(),
                    apiKey = settings[DeeplApiKey].orEmpty(),
                    formality = settings[DeeplFormalityKey] ?: "default",
                )

            "Mistral" ->
                MistralService.translate(
                    text = text,
                    targetLanguage = languageName,
                    apiKey = apiKey,
                    model = model,
                    mode = mode,
                    customSystemPrompt = systemPrompt,
                )

            // An address of the listener's own may not know how to stream.
            "Custom" ->
                OpenRouterService.translate(
                    text = text,
                    targetLanguage = languageName,
                    apiKey = apiKey,
                    baseUrl = baseUrl,
                    model = model,
                    mode = mode,
                    customSystemPrompt = systemPrompt,
                )

            else -> {
                var result: Result<List<String>> =
                    Result.failure(Exception(context.getString(R.string.ai_error_translation_failed)))
                OpenRouterStreamingService
                    .streamTranslation(
                        text = text,
                        targetLanguage = languageName,
                        apiKey = apiKey,
                        baseUrl = baseUrl,
                        model = model,
                        mode = mode,
                        customSystemPrompt = systemPrompt,
                    ).collect { chunk ->
                        when (chunk) {
                            is OpenRouterStreamingService.StreamChunk.Complete -> result = Result.success(chunk.translatedLines)
                            is OpenRouterStreamingService.StreamChunk.Error -> result = Result.failure(Exception(chunk.message))
                            // The whole text is swapped at once, so its pieces are not shown as they come.
                            is OpenRouterStreamingService.StreamChunk.Content -> Unit
                        }
                    }
                result
            }
        }
    }
}
