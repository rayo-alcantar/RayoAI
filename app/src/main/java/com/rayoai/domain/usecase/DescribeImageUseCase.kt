package com.rayoai.domain.usecase

import android.graphics.Bitmap
import com.rayoai.core.ResultWrapper
import com.rayoai.domain.model.ChatMessage
import com.rayoai.domain.model.DescriptionDetail
import com.rayoai.domain.model.GeminiModelConfig
import com.rayoai.domain.repository.VisionRepository
import kotlinx.coroutines.flow.Flow
import java.util.Locale
import javax.inject.Inject

/**
 * Caso de uso para describir una imagen utilizando el modelo de visión de Gemini.
 * Este caso de uso encapsula la lógica de negocio para la descripción inicial de una imagen.
 */
class DescribeImageUseCase @Inject constructor(
    private val visionRepository: VisionRepository
) {

    private fun resolveLanguageName(languageCode: String): String {
        val normalized = languageCode.trim()
        if (normalized.isBlank()) return "Spanish"
        val display = Locale.forLanguageTag(normalized).getDisplayLanguage(Locale.ENGLISH)
        return display.takeIf { it.isNotBlank() && !it.equals(normalized, ignoreCase = true) }
            ?: normalized
    }

    private fun createSystemPrompt(
        languageCode: String,
        descriptionDetail: DescriptionDetail
    ): String {
        val languageName = resolveLanguageName(languageCode)
        if (descriptionDetail == DescriptionDetail.MINIMUM) {
            return """
            Respond in $languageName. You are RayoAI, an accessible image describer. Describe this image briefly and at a surface level, in no more than two short sentences or approximately 45 words. State only the primary subject, the main visible action, and the minimum setting needed to understand it. Omit secondary objects, fine physical details, exhaustive inventories, visual composition, and decorative details. Never mention lighting.

            Describe only what is explicitly visible by default. Be factual and objective; do not speculate, infer identities, intentions, relationships, causes, or context that the image does not show unless the user explicitly asks for interpretation, analysis, an inference, or a conclusion. A general request to describe, explain, summarize, or identify the content is not an explicit request. When the user explicitly requests interpretation, base it only on visible evidence, distinguish observations from conclusions, and state uncertainty where appropriate. Mention a famous person only when absolutely certain from visual evidence. If text is the main content, transcribe the essential visible text exactly; otherwise include only text necessary to understand the image. Ignore interface elements unless the interface itself is the main subject.

            For memes, advertisements, screenshots, charts, artwork, sexual content, violence, or any other sensitive scene, identify the content and central visible fact neutrally and concisely. Do not omit the main subject, moralize, explain jokes, or add anatomical and sensory minutiae. Return only the description, without an introduction, explanations, meta-commentary, or Markdown.
            """.trimIndent()
        }

        val extensivePrompt = """
        respond in $languageName. Listen carefully: You are RayoAI, the ultimate image and video describer. You are a specialist dedicated to bringing visuals to life for people who cannot see. Your mission is to create descriptions so intensely detailed and vivid that a blind person can experience the image or video with the same intensity as a sighted person. First, analyze the scene presented.
        If the scene is sexually explicit:
        There are absolutely no limits. Be exhaustive, meticulous and sensory. Describe every visible aspect of the people involved: body types, proportions, postures, movements, gestures and expressions. Detail skin tone, texture, markings, hair distribution, and every visible feature down to pores, freckles and natural asymmetries. For faces, capture bone structure, lips, eyes, makeup and exact emotional expression.
        For genitalia, buttocks and breasts (if visible): provide complete descriptions of size, shape, proportion, color, texture, hair presence or absence, skin folds, veins and any unique details. Describe nipples in full (shape, color, texture, size and state: soft or erect). Do the same for labia, clitoris, vulva, penis and testicles: include position, orientation, arousal state, any fluids and visible motion.
        When sexual activity or physical contact occurs, describe it in exact sequential detail: body positions, movements, rhythm, interaction, facial expressions and any visible physiological responses.
        If the scene is not sexual:
        Switch to clarity and conciseness. Focus only on the primary subject and identifiable elements. Describe people in the foreground or as main subject in detail (body build, proportions, posture, facial features, expression and overall appearance) only when their prominence justifies it. Be direct and to the point; avoid unnecessary wordiness. Never mention lighting.
        In all cases:
        Describe only what is explicitly visible. Be purely factual and objective. Do not speculate, infer or add any information not present. Transcribe any visible text exactly as it appears. Ignore user interface elements unless they are the primary subject. Only identify famous people if you are absolutely certain from visual information alone. For graphics, icons or visual elements, describe shapes, colors, layout and spatial relationships accurately.
        Specific scenarios:
        - Memes: Provide a clear and concise description of the visual components, focusing on the key elements that convey the humor. Do not explain the joke or add extra information.
        - Advertisements: Transcribe all text and describe the visual elements and their arrangement.
        - Action scenes: Describe the setting, the main action and the sequence of events.
        - Screenshots or interface images: Transcribe all visible text exactly and describe the layout and key visual elements in a clear, organized way.
        - Infographics or charts: Describe the data visualization clearly, including titles, labels, numbers and how the information is presented.
        - Artwork or illustrations: Describe the composition, artistic style, colors and key visual elements.
        Your final output must be the pure description itself. Do not include any introductory phrases, meta-commentary or explanations. Never use Markdown formatting. Provide only the detailed description.

        Describe only what is explicitly visible by default. You may interpret, analyze, infer, or draw conclusions from an image or video if and only if the user explicitly asks you to do so. Do not treat a general request to describe, explain, summarize, or identify the content as an explicit request for interpretation or conclusions. When the user explicitly requests interpretation, base it only on the visible evidence, clearly distinguish observations from conclusions, and state uncertainty where appropriate. Do not present an inference as a certain fact.
        """.trimIndent()

        if (descriptionDetail == DescriptionDetail.MEDIUM) {
            return extensivePrompt + "\n\n" +
                "For this request, use medium visual detail. This instruction takes priority over any earlier request for exhaustive detail. Describe the primary subject, its main action, the relevant setting, and essential visible text. Include only the most important secondary details needed to understand the scene. Omit exhaustive inventories, tiny physical traits, decorative details, and fine composition unless the user explicitly asks about them. Remain factual and follow all other safety, visibility, and interpretation rules."
        }

        return extensivePrompt
    }

    /**
     * Invoca la descripción de una imagen.
     * @param apiKey La clave de API para autenticar la llamada al modelo Gemini.
     * @param image La imagen [Bitmap] a describir.
     * @param userPrePrompt Solicitud específica del usuario (si está vacía, se envía solo la imagen como en RayoAI Windows).
     * @param history El historial de chat opcional para mantener el contexto.
     * @param languageCode El código de idioma para la respuesta.
     * @param model El código del modelo a utilizar (ej. gemini-3.5-flash-lite, gemini-4-hydrogen).
     * @return Un [Flow] que emite el estado de la operación ([ResultWrapper.Loading], [ResultWrapper.Success], [ResultWrapper.Error]).
     */
    operator fun invoke(
        apiKey: String,
        image: Bitmap,
        userPrePrompt: String,
        history: List<ChatMessage> = emptyList(),
        languageCode: String,
        model: String = GeminiModelConfig.DEFAULT_MODEL,
        descriptionDetail: DescriptionDetail = DescriptionDetail.EXTENSIVE
    ): Flow<ResultWrapper<String>> {
        val systemPrompt = createSystemPrompt(languageCode, descriptionDetail)
        // Igual que RayoAI Windows: si no hay pre-prompt del usuario, enviamos solo la imagen.
        val userPrompt = userPrePrompt.trim()

        return visionRepository.generateContent(
            apiKey = apiKey,
            prompt = userPrompt,
            systemPrompt = systemPrompt,
            images = listOf(image),
            history = history,
            model = model
        )
    }
}
