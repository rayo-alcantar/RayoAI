package com.rayoai.presentation.ui.screens.whatsnew

import androidx.annotation.StringRes
import com.rayoai.R

/**
 * Versión del contenido del recorrido de novedades.
 *
 * Súbela solo cuando cambie lo que se explica en el recorrido: así el recorrido vuelve a
 * mostrarse una vez tras actualizar, pero no en cada versión de mantenimiento.
 */
const val WHATS_NEW_TOUR_VERSION = 4

data class WhatsNewPage(
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
    val emoji: String
)

data class WhatsNewSection(
    @StringRes val nameRes: Int,
    val pages: List<WhatsNewPage>
)

/** Una pantalla del recorrido ya aplanada, con su posición dentro de la sección. */
sealed interface WhatsNewStep {
    data object Intro : WhatsNewStep
    data class Content(
        val sectionIndex: Int,
        val pageIndexInSection: Int,
        val section: WhatsNewSection,
        val page: WhatsNewPage
    ) : WhatsNewStep {
        val isLastPageOfSection: Boolean get() = pageIndexInSection == section.pages.lastIndex
    }
    data object Outro : WhatsNewStep
}

object WhatsNewContent {

    val sections: List<WhatsNewSection> = listOf(
        WhatsNewSection(
            nameRes = R.string.whats_new_section_live,
            pages = listOf(
                WhatsNewPage(R.string.whats_new_live_1_title, R.string.whats_new_live_1_body, "🎙️"),
                WhatsNewPage(R.string.whats_new_live_2_title, R.string.whats_new_live_2_body, "▶️"),
                WhatsNewPage(R.string.whats_new_live_3_title, R.string.whats_new_live_3_body, "🎛️")
            )
        ),
        WhatsNewSection(
            nameRes = R.string.whats_new_section_sentinel,
            pages = listOf(
                WhatsNewPage(R.string.whats_new_sentinel_1_title, R.string.whats_new_sentinel_1_body, "🛡️"),
                WhatsNewPage(R.string.whats_new_sentinel_2_title, R.string.whats_new_sentinel_2_body, "👀"),
                WhatsNewPage(R.string.whats_new_sentinel_3_title, R.string.whats_new_sentinel_3_body, "🔑")
            )
        ),
        WhatsNewSection(
            nameRes = R.string.whats_new_section_portrait,
            pages = listOf(
                WhatsNewPage(R.string.whats_new_portrait_1_title, R.string.whats_new_portrait_1_body, "📸"),
                WhatsNewPage(R.string.whats_new_portrait_2_title, R.string.whats_new_portrait_2_body, "🤳")
            )
        ),
        WhatsNewSection(
            nameRes = R.string.whats_new_section_background,
            pages = listOf(
                WhatsNewPage(R.string.whats_new_background_1_title, R.string.whats_new_background_1_body, "🖼️"),
                WhatsNewPage(R.string.whats_new_background_2_title, R.string.whats_new_background_2_body, "🎨")
            )
        ),
        WhatsNewSection(
            nameRes = R.string.whats_new_section_more,
            pages = listOf(
                WhatsNewPage(R.string.whats_new_more_title, R.string.whats_new_more_body, "✨")
            )
        )
    )

    val steps: List<WhatsNewStep> = buildList {
        add(WhatsNewStep.Intro)
        sections.forEachIndexed { sectionIndex, section ->
            section.pages.forEachIndexed { pageIndex, page ->
                add(WhatsNewStep.Content(sectionIndex, pageIndex, section, page))
            }
        }
        add(WhatsNewStep.Outro)
    }

    val outroIndex: Int get() = steps.lastIndex

    /** Índice de la primera pantalla de la sección siguiente (o del cierre si no hay más). */
    fun nextSectionStart(currentIndex: Int): Int {
        val current = steps.getOrNull(currentIndex) as? WhatsNewStep.Content ?: return currentIndex + 1
        val next = steps.indexOfFirst {
            it is WhatsNewStep.Content && it.sectionIndex == current.sectionIndex + 1
        }
        return if (next >= 0) next else outroIndex
    }
}
