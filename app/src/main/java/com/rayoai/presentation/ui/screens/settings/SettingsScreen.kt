package com.rayoai.presentation.ui.screens.settings

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.NavController
import com.rayoai.BuildConfig
import com.rayoai.R
import com.rayoai.accessibility.RayoAccessibilityService
import com.rayoai.domain.model.GeminiModelConfig
import com.rayoai.domain.model.DescriptionDetail
import com.rayoai.domain.model.UpdateChannel
import com.rayoai.domain.repository.ThemeMode
import com.rayoai.presentation.ui.components.SecureTextField
import com.rayoai.presentation.ui.navigation.Screen
import com.rayoai.presentation.ui.updates.UpdateCheckResult
import com.rayoai.presentation.ui.updates.UpdateCheckViewModel
import com.rayoai.presentation.ui.updates.UpdateUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    navController: NavController
) {
    val uiState by viewModel.uiState.collectAsState()
    val activity = LocalContext.current as ComponentActivity
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val updatesEnabled = BuildConfig.GITHUB_UPDATES_ENABLED
    val updateViewModel: UpdateCheckViewModel? = if (updatesEnabled) hiltViewModel(activity) else null
    val updateUiState by (
        updateViewModel?.uiState?.collectAsState()
            ?: remember { mutableStateOf(UpdateUiState()) }
        )
    val snackbarHostState = remember { SnackbarHostState() }
    val focusManager = LocalFocusManager.current

    var isModelMenuExpanded by remember { mutableStateOf(false) }
    var isImageDetailMenuExpanded by remember { mutableStateOf(false) }
    var isVideoDetailMenuExpanded by remember { mutableStateOf(false) }
    var isThemeMenuExpanded by remember { mutableStateOf(false) }
    var isUpdateChannelMenuExpanded by remember { mutableStateOf(false) }
    var showAccessibilitySetupDialog by remember { mutableStateOf(false) }
    var googleSectionExpanded by remember { mutableStateOf(false) }
    var liveSectionExpanded by remember { mutableStateOf(false) }
    var isLiveModelMenuExpanded by remember { mutableStateOf(false) }
    var isLiveVoiceMenuExpanded by remember { mutableStateOf(false) }
    var isLiveThinkingMenuExpanded by remember { mutableStateOf(false) }
    var descriptionSectionExpanded by remember { mutableStateOf(false) }
    var appearanceSectionExpanded by remember { mutableStateOf(false) }
    var accessibilitySectionExpanded by remember { mutableStateOf(false) }

    val modelOptions = listOf(
        GeminiModelConfig.DEFAULT_MODEL to stringResource(R.string.model_gemini_35_flash_lite),
        GeminiModelConfig.FALLBACK_MODEL to stringResource(R.string.model_gemini_4_hydrogen),
        GeminiModelConfig.FLASH_BALANCED_MODEL to stringResource(R.string.model_gemini_38_flash),
        GeminiModelConfig.PRO_REASONING_MODEL to stringResource(R.string.model_gemini_4_neon),
        GeminiModelConfig.MAX_REASONING_MODEL to stringResource(R.string.model_gemini_4_carbon)
    )
    val liveModelOptions = listOf(
        GeminiModelConfig.DEFAULT_LIVE_MODEL to stringResource(R.string.live_model_gemini_4_live),
        GeminiModelConfig.EXTENDED_THINKING_LIVE_MODEL to stringResource(R.string.live_model_gemini_4_live_thinking)
    )
    val liveThinkingLevelOptions = listOf(
        "low" to stringResource(R.string.live_thinking_level_low),
        "medium" to stringResource(R.string.live_thinking_level_medium),
        "high" to stringResource(R.string.live_thinking_level_high)
    )
    val themeOptions = listOf(
        ThemeMode.SYSTEM to stringResource(R.string.theme_mode_system),
        ThemeMode.LIGHT to stringResource(R.string.theme_mode_light),
        ThemeMode.DARK to stringResource(R.string.theme_mode_dark),
        ThemeMode.HIGH_CONTRAST to stringResource(R.string.theme_mode_high_contrast)
    )
    val descriptionDetailOptions = listOf(
        DescriptionDetail.EXTENSIVE to stringResource(R.string.description_detail_extensive),
        DescriptionDetail.MEDIUM to stringResource(R.string.description_detail_medium),
        DescriptionDetail.MINIMUM to stringResource(R.string.description_detail_minimum)
    )
    val updateChannelOptions = listOf(
        UpdateChannel.STABLE to stringResource(R.string.update_channel_stable),
        UpdateChannel.BETA to stringResource(R.string.update_channel_beta)
    )

    val apiKeySavedMsg = stringResource(R.string.settings_api_key_saved_message)
    val updateNoUpdatesMsg = stringResource(R.string.update_check_no_updates)
    val updateBetaAvailableMsg = stringResource(R.string.update_check_beta_available)

    LaunchedEffect(uiState.isApiKeySaved) {
        if (uiState.isApiKeySaved) {
            snackbarHostState.showSnackbar(apiKeySavedMsg)
            viewModel.clearApiKeySavedStatus()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.syncAccessibilityQuickCaptureEnabled(
            context.isRayoAccessibilityServiceEnabled()
        )
    }

    LaunchedEffect(updateUiState.lastCheckResult) {
        if (!updatesEnabled || updateViewModel == null) return@LaunchedEffect
        when (updateUiState.lastCheckResult) {
            UpdateCheckResult.UpToDate -> {
                snackbarHostState.showSnackbar(updateNoUpdatesMsg)
                updateViewModel.clearCheckResult()
            }
            UpdateCheckResult.BetaAvailable -> {
                snackbarHostState.showSnackbar(updateBetaAvailableMsg)
                updateViewModel.clearCheckResult()
            }
            null -> Unit
        }
    }

    LaunchedEffect(uiState.navigateTo) {
        uiState.navigateTo?.let { route ->
            if (route == "api_instructions") {
                navController.navigate(Screen.ApiInstructions.route)
            }
            viewModel.onNavigationHandled()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.syncAccessibilityQuickCaptureEnabled(
                    context.isRayoAccessibilityServiceEnabled()
                )
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(title = { Text(stringResource(id = R.string.settings_title)) })
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(modifier = Modifier.height(2.dp))

            ExpandableSettingsSection(
                title = stringResource(R.string.settings_google_section_title),
                description = stringResource(R.string.settings_google_section_description),
                expanded = googleSectionExpanded,
                onExpandedChange = { googleSectionExpanded = it }
            ) {
                SecureTextField(
                    value = uiState.apiKeyInput,
                    onValueChange = { viewModel.onApiKeyChanged(it) },
                    label = stringResource(R.string.settings_api_key_hint),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.saveApiKey(uiState.apiKeyInput) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.settings_api_key_save))
                    }
                    OutlinedButton(
                        onClick = { viewModel.onNavigateToApiInstructions() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.settings_api_key_instructions_button))
                    }
                }

                val selectedModelLabel = modelOptions.firstOrNull { it.first == uiState.currentDefaultModel }?.second
                    ?: uiState.currentDefaultModel
                BoxedDropdownField(
                    value = selectedModelLabel,
                    label = stringResource(R.string.settings_default_model_hint),
                    expanded = isModelMenuExpanded,
                    onExpand = { isModelMenuExpanded = true },
                    onDismiss = { isModelMenuExpanded = false }
                ) {
                    modelOptions.forEach { (value, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                viewModel.saveDefaultModel(value)
                                isModelMenuExpanded = false
                            }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = uiState.maxImagesInChat,
                        onValueChange = { viewModel.onMaxImagesInChatChanged(it) },
                        label = { Text(stringResource(R.string.settings_max_images_label_compact)) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                viewModel.saveMaxImagesInChat()
                                focusManager.clearFocus()
                            }
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            viewModel.saveMaxImagesInChat()
                            focusManager.clearFocus()
                        },
                        modifier = Modifier
                            .weight(0.8f)
                            .height(56.dp)
                    ) {
                        Text(stringResource(R.string.settings_max_images_save_compact))
                    }
                }
            }

            ExpandableSettingsSection(
                title = stringResource(R.string.settings_live_section_title),
                description = stringResource(R.string.settings_live_section_description),
                expanded = liveSectionExpanded,
                onExpandedChange = { liveSectionExpanded = it }
            ) {
                // Modelo Live
                val selectedLiveModelLabel = liveModelOptions.firstOrNull { it.first == uiState.liveModel }?.second
                    ?: uiState.liveModel
                BoxedDropdownField(
                    value = selectedLiveModelLabel,
                    label = stringResource(R.string.live_mode_model_label),
                    expanded = isLiveModelMenuExpanded,
                    onExpand = { isLiveModelMenuExpanded = true },
                    onDismiss = { isLiveModelMenuExpanded = false }
                ) {
                    liveModelOptions.forEach { (model, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                viewModel.saveLiveModel(model)
                                isLiveModelMenuExpanded = false
                            }
                        )
                    }
                }

                // Voz de Gemini
                BoxedDropdownField(
                    value = uiState.liveVoice,
                    label = stringResource(R.string.live_mode_voice_label),
                    expanded = isLiveVoiceMenuExpanded,
                    onExpand = { isLiveVoiceMenuExpanded = true },
                    onDismiss = { isLiveVoiceMenuExpanded = false }
                ) {
                    GeminiModelConfig.liveVoices.forEach { voice ->
                        DropdownMenuItem(
                            text = { Text(voice) },
                            onClick = {
                                viewModel.saveLiveVoice(voice)
                                isLiveVoiceMenuExpanded = false
                            }
                        )
                    }
                }

                // Nivel de Razonamiento (Thinking) — solo para modelos Live que admiten thinkingConfig
                if (GeminiModelConfig.liveModelSupportsThinking(uiState.liveModel)) {
                    val selectedThinkingLabel = liveThinkingLevelOptions
                        .firstOrNull { it.first == uiState.liveThinkingLevel }?.second
                        ?: uiState.liveThinkingLevel.replaceFirstChar { it.uppercase() }
                    BoxedDropdownField(
                        value = selectedThinkingLabel,
                        label = stringResource(R.string.live_mode_thinking_level_label),
                        expanded = isLiveThinkingMenuExpanded,
                        onExpand = { isLiveThinkingMenuExpanded = true },
                        onDismiss = { isLiveThinkingMenuExpanded = false }
                    ) {
                        liveThinkingLevelOptions.forEach { (level, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    viewModel.saveLiveThinkingLevel(level)
                                    isLiveThinkingMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                // Modo de Micrófono
                Text(
                    text = stringResource(R.string.live_mode_mic_mode_label),
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.saveLivePushToTalk(false) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (!uiState.livePushToTalk) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent
                        )
                    ) {
                        Text(stringResource(R.string.live_mode_mic_continuous), style = MaterialTheme.typography.bodySmall)
                    }

                    OutlinedButton(
                        onClick = { viewModel.saveLivePushToTalk(true) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (uiState.livePushToTalk) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent
                        )
                    ) {
                        Text(stringResource(R.string.live_mode_mic_ptt), style = MaterialTheme.typography.bodySmall)
                    }
                }

                // Frecuencia de Captura
                Text(
                    text = stringResource(R.string.live_mode_interval_label),
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.saveLiveCaptureIntervalSeconds(1.0f) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (uiState.liveCaptureIntervalSeconds == 1.0f) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent
                        )
                    ) {
                        Text("1.0s")
                    }
                    OutlinedButton(
                        onClick = { viewModel.saveLiveCaptureIntervalSeconds(1.5f) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (uiState.liveCaptureIntervalSeconds == 1.5f) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent
                        )
                    ) {
                        Text("1.5s")
                    }
                    OutlinedButton(
                        onClick = { viewModel.saveLiveCaptureIntervalSeconds(2.0f) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (uiState.liveCaptureIntervalSeconds == 2.0f) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent
                        )
                    ) {
                        Text("2.0s")
                    }
                }
            }

            ExpandableSettingsSection(
                title = stringResource(R.string.settings_description_section_title),
                description = stringResource(R.string.settings_description_section_description),
                expanded = descriptionSectionExpanded,
                onExpandedChange = { descriptionSectionExpanded = it }
            ) {
                val selectedImageDetail = descriptionDetailOptions
                    .first { it.first == uiState.imageDescriptionDetail }
                    .second
                BoxedDropdownField(
                    value = selectedImageDetail,
                    label = stringResource(R.string.settings_image_description_detail_label),
                    expanded = isImageDetailMenuExpanded,
                    onExpand = { isImageDetailMenuExpanded = true },
                    onDismiss = { isImageDetailMenuExpanded = false }
                ) {
                    descriptionDetailOptions.forEach { (detail, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                viewModel.saveImageDescriptionDetail(detail)
                                isImageDetailMenuExpanded = false
                            }
                        )
                    }
                }

                val selectedVideoDetail = descriptionDetailOptions
                    .first { it.first == uiState.videoDescriptionDetail }
                    .second
                BoxedDropdownField(
                    value = selectedVideoDetail,
                    label = stringResource(R.string.settings_video_description_detail_label),
                    expanded = isVideoDetailMenuExpanded,
                    onExpand = { isVideoDetailMenuExpanded = true },
                    onDismiss = { isVideoDetailMenuExpanded = false }
                ) {
                    descriptionDetailOptions.forEach { (detail, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                viewModel.saveVideoDescriptionDetail(detail)
                                isVideoDetailMenuExpanded = false
                            }
                        )
                    }
                }
            }

            ExpandableSettingsSection(
                title = stringResource(R.string.settings_appearance_design_section_title),
                description = stringResource(R.string.settings_appearance_section_description),
                expanded = appearanceSectionExpanded,
                onExpandedChange = { appearanceSectionExpanded = it }
            ) {
                val selectedThemeLabel = themeOptions.firstOrNull { it.first == uiState.currentThemeMode }?.second
                    ?: uiState.currentThemeMode.name
                BoxedDropdownField(
                    value = selectedThemeLabel,
                    label = stringResource(R.string.settings_theme_label),
                    expanded = isThemeMenuExpanded,
                    onExpand = { isThemeMenuExpanded = true },
                    onDismiss = { isThemeMenuExpanded = false }
                ) {
                    themeOptions.forEach { (value, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                viewModel.saveThemeMode(value)
                                isThemeMenuExpanded = false
                            }
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.settings_text_scale, uiState.currentTextScale),
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = uiState.currentTextScale,
                    onValueChange = { viewModel.saveTextScale(it) },
                    valueRange = 0.8f..1.5f,
                    steps = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            ExpandableSettingsSection(
                title = if (updatesEnabled) {
                    stringResource(R.string.settings_accessibility_updates_section_title)
                } else {
                    stringResource(R.string.settings_accessibility_capture_title)
                },
                description = if (updatesEnabled) {
                    stringResource(R.string.settings_accessibility_updates_section_description)
                } else {
                    stringResource(R.string.settings_accessibility_section_description)
                },
                expanded = accessibilitySectionExpanded,
                onExpandedChange = { accessibilitySectionExpanded = it }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_accessibility_capture_switch),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = stringResource(R.string.settings_accessibility_capture_summary),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.accessibilityQuickCaptureEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                showAccessibilitySetupDialog = true
                            } else {
                                viewModel.saveAccessibilityQuickCaptureEnabled(false)
                                // Turn the system service off too: a preference alone leaves it
                                // enabled, and some banking apps block while it stays on.
                                context.sendBroadcast(
                                    Intent(RayoAccessibilityService.ACTION_DISABLE_SERVICE)
                                        .setPackage(context.packageName)
                                )
                            }
                        }
                    )
                }
                OutlinedButton(
                    onClick = {
                        activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.settings_accessibility_capture_open_settings))
                }
                Text(
                    text = stringResource(R.string.settings_accessibility_capture_banking_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .semantics(mergeDescendants = true) { },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_version_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(
                                R.string.settings_current_version,
                                BuildConfig.VERSION_NAME,
                                BuildConfig.VERSION_CODE
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        navController.navigate(Screen.WhatsNew.createRoute(fromSettings = true)) {
                            launchSingleTop = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.settings_whats_new_button),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = stringResource(R.string.settings_whats_new_summary),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (updatesEnabled && updateViewModel != null) {
                    val selectedChannelLabel = updateChannelOptions.firstOrNull { it.first == uiState.currentUpdateChannel }?.second
                        ?: uiState.currentUpdateChannel.name
                    BoxedDropdownField(
                        value = selectedChannelLabel,
                        label = stringResource(R.string.settings_update_channel_hint),
                        expanded = isUpdateChannelMenuExpanded,
                        onExpand = { isUpdateChannelMenuExpanded = true },
                        onDismiss = { isUpdateChannelMenuExpanded = false }
                    ) {
                        updateChannelOptions.forEach { (value, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    viewModel.saveUpdateChannel(value)
                                    isUpdateChannelMenuExpanded = false
                                    updateViewModel.checkForUpdates(manual = true)
                                }
                            )
                        }
                    }

                    val checkUpdatesLabel = if (updateUiState.isChecking) {
                        stringResource(R.string.update_checking)
                    } else {
                        stringResource(R.string.update_check_now)
                    }
                    OutlinedButton(
                        onClick = { updateViewModel.checkForUpdates(manual = true) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !updateUiState.isChecking
                    ) {
                        Text(checkUpdatesLabel)
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }

    if (showAccessibilitySetupDialog) {
        AlertDialog(
            onDismissRequest = { showAccessibilitySetupDialog = false },
            title = { Text(stringResource(R.string.settings_accessibility_capture_setup_title)) },
            text = { Text(stringResource(R.string.settings_accessibility_capture_setup_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showAccessibilitySetupDialog = false
                        activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                ) {
                    Text(stringResource(R.string.settings_accessibility_capture_open_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccessibilitySetupDialog = false }) {
                    Text(stringResource(R.string.accept))
                }
            }
        )
    }
}

private fun android.content.Context.isRayoAccessibilityServiceEnabled(): Boolean {
    val accessibilityManager = getSystemService(AccessibilityManager::class.java) ?: return false
    val expectedServiceName = RayoAccessibilityService::class.java.name
    return accessibilityManager
        .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        .any { serviceInfo ->
            serviceInfo.resolveInfo.serviceInfo.packageName == packageName &&
                serviceInfo.resolveInfo.serviceInfo.name == expectedServiceName
        }
}

@Composable
private fun ExpandableSettingsSection(
    title: String,
    description: String? = null,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val stateDescription = if (expanded) {
        stringResource(R.string.settings_section_collapse)
    } else {
        stringResource(R.string.settings_section_expand)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { onExpandedChange(!expanded) },
                modifier = Modifier
                    .weight(0.44f)
                    .heightIn(min = 56.dp)
                    .semantics {
                        contentDescription = "$title. $stateDescription"
                    }
            ) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium
                )
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null
                )
            }
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    modifier = Modifier.weight(0.56f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        AnimatedVisibility(visible = expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun BoxedDropdownField(
    value: String,
    label: String,
    expanded: Boolean,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    menuContent: @Composable ColumnScope.() -> Unit
) {
    Column {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onExpand() },
            label = { Text(label) },
            readOnly = true,
            trailingIcon = {
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = null
                )
            }
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismiss
        ) {
            menuContent()
        }
    }
}
