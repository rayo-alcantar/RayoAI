package com.rayoai.presentation.ui.screens.whatsnew

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.rayoai.BuildConfig
import com.rayoai.R

/**
 * Recorrido de novedades: bienvenida, una sección por función nueva y un cierre que
 * recuerda cómo volver a verlo desde Ajustes.
 *
 * @param fromSettings true cuando el usuario lo abrió a propósito desde Ajustes.
 * @param onFinish se llama al terminar, omitir todo o salir con Atrás en la primera pantalla.
 */
@Composable
fun WhatsNewScreen(
    fromSettings: Boolean,
    onFinish: () -> Unit,
    @Suppress("UNUSED_PARAMETER") viewModel: WhatsNewViewModel = hiltViewModel()
) {
    val steps = WhatsNewContent.steps
    val sectionCount = WhatsNewContent.sections.size
    var index by rememberSaveable { mutableIntStateOf(0) }
    val step = steps[index.coerceIn(0, steps.lastIndex)]

    BackHandler {
        if (index > 0) index-- else onFinish()
    }

    // Lleva el foco (y TalkBack) al encabezado cada vez que cambia la pantalla, para que se
    // lea el título y el contenido nuevo desde el principio.
    val headerFocus = remember { FocusRequester() }
    val scrollState = rememberScrollState()
    LaunchedEffect(index) {
        scrollState.scrollTo(0)
        runCatching { headerFocus.requestFocus() }
    }

    // Textos resueltos en ámbito composable para usarlos dentro de semantics.
    val progressText = when (step) {
        WhatsNewStep.Intro -> stringResource(R.string.whats_new_progress_intro)
        WhatsNewStep.Outro -> stringResource(R.string.whats_new_progress_outro)
        is WhatsNewStep.Content -> stringResource(
            R.string.whats_new_progress,
            step.sectionIndex + 1,
            sectionCount,
            stringResource(step.section.nameRes),
            step.pageIndexInSection + 1,
            step.section.pages.size
        )
    }
    val title = when (step) {
        WhatsNewStep.Intro -> stringResource(R.string.whats_new_intro_title)
        WhatsNewStep.Outro -> stringResource(R.string.whats_new_outro_title)
        is WhatsNewStep.Content -> stringResource(step.page.titleRes)
    }
    val settingsSectionName = if (BuildConfig.GITHUB_UPDATES_ENABLED) {
        stringResource(R.string.settings_accessibility_updates_section_title)
    } else {
        stringResource(R.string.settings_accessibility_capture_title)
    }
    val body = when (step) {
        WhatsNewStep.Intro -> stringResource(R.string.whats_new_intro_body, BuildConfig.VERSION_NAME)
        WhatsNewStep.Outro -> stringResource(
            R.string.whats_new_outro_body,
            settingsSectionName,
            stringResource(R.string.settings_whats_new_button)
        )
        is WhatsNewStep.Content -> stringResource(step.page.bodyRes)
    }
    val emoji = when (step) {
        WhatsNewStep.Intro -> "👋"
        WhatsNewStep.Outro -> "🙌"
        is WhatsNewStep.Content -> step.page.emoji
    }
    val headerDescription = "$progressText. $title"

    Scaffold { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            LinearProgressIndicator(
                progress = { (index + 1).toFloat() / steps.size },
                modifier = Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics { }
            )
            Spacer(Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
            ) {
                // Encabezado: progreso + título en un solo nodo accesible.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(headerFocus)
                        .focusable()
                        .semantics(mergeDescendants = true) {
                            heading()
                            contentDescription = headerDescription
                        }
                ) {
                    Text(
                        text = progressText,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = emoji,
                        fontSize = 48.sp,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(16.dp))
            }

            WhatsNewControls(
                step = step,
                index = index,
                fromSettings = fromSettings,
                onPrevious = { if (index > 0) index-- },
                onNext = { if (index < steps.lastIndex) index++ else onFinish() },
                onSkipSection = { index = WhatsNewContent.nextSectionStart(index) },
                onSkipAll = { index = WhatsNewContent.outroIndex }
            )
        }
    }
}

@Composable
private fun WhatsNewControls(
    step: WhatsNewStep,
    index: Int,
    fromSettings: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSkipSection: () -> Unit,
    onSkipAll: () -> Unit
) {
    val nextLabel = when (step) {
        WhatsNewStep.Intro -> stringResource(R.string.whats_new_start)
        WhatsNewStep.Outro -> if (fromSettings) {
            stringResource(R.string.whats_new_back_to_settings)
        } else {
            stringResource(R.string.whats_new_finish)
        }
        is WhatsNewStep.Content -> stringResource(R.string.whats_new_next)
    }
    val skipSectionDescription = (step as? WhatsNewStep.Content)?.let {
        stringResource(R.string.whats_new_skip_section_desc, stringResource(it.section.nameRes))
    }
    val skipAllDescription = stringResource(R.string.whats_new_skip_all_desc)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (index > 0) {
                OutlinedButton(
                    onClick = onPrevious,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                ) {
                    Text(stringResource(R.string.whats_new_previous), textAlign = TextAlign.Center)
                }
            }
            Button(
                onClick = onNext,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
            ) {
                Text(nextLabel, textAlign = TextAlign.Center)
            }
        }

        val showSkipSection = step is WhatsNewStep.Content && !step.isLastPageOfSection
        val showSkipAll = step !is WhatsNewStep.Outro
        if (showSkipSection || showSkipAll) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showSkipSection && skipSectionDescription != null) {
                    TextButton(
                        onClick = onSkipSection,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = skipSectionDescription }
                    ) {
                        Text(stringResource(R.string.whats_new_skip_section), textAlign = TextAlign.Center)
                    }
                }
                if (showSkipAll) {
                    TextButton(
                        onClick = onSkipAll,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = skipAllDescription }
                    ) {
                        Text(stringResource(R.string.whats_new_skip_all), textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}
