package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PublicOff
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.ThemePreference
import androidx.compose.material.icons.rounded.Key
import com.example.domain.WebSearchMode
import com.example.ui.components.ApiKeySettingsSheet
import com.example.ui.components.ChatDrawerContent
import com.example.ui.components.MessageBubble
import com.example.ui.components.StudyProfileSheet
import com.example.ui.components.WelcomeEmptyState
import com.example.ui.theme.IndiaGreen
import com.example.ui.theme.SaffronPrimary
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    signedInEmail: String = "",
    onSignOut: () -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val generationState by viewModel.generationState.collectAsStateWithLifecycle()
    val pendingImagePath by viewModel.pendingImagePath.collectAsStateWithLifecycle()
    val isAttachingImage by viewModel.isAttachingImage.collectAsStateWithLifecycle()
    val copiedMessageId by viewModel.copiedMessageId.collectAsStateWithLifecycle()
    val composerText by viewModel.composerText.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val speakingMessageId by viewModel.speakingMessageId.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()
    val apiKeyConfig by viewModel.apiKeyConfig.collectAsStateWithLifecycle()
    val apiKeyTestStatus by viewModel.apiKeyTestStatus.collectAsStateWithLifecycle()

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    var showStudyProfileSheet by remember { mutableStateOf(false) }
    var showApiKeySheet by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val listState = rememberLazyListState()

    val isDarkActive = when (settings.themePreference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }

    // Photo Picker (Zero-permission per Play Policy)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachImageFromUri(uri)
        }
    }

    // Camera capture launcher
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            viewModel.attachImageFromUri(uri)
        }
        pendingCameraUri = null
    }

    // Camera runtime permission launcher
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = viewModel.createCameraUri()
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            scope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.camera_permission_denied))
            }
        }
    }

    // Microphone runtime permission launcher
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceConversation(autoSend = true)
        } else {
            scope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.mic_permission_denied))
            }
        }
    }

    // Surface voice errors cleanly
    LaunchedEffect(voiceError) {
        val err = voiceError
        if (!err.isNullOrBlank()) {
            snackbarHostState.showSnackbar(err)
            viewModel.clearVoiceError()
        }
    }

    // Surface general error state cleanly
    LaunchedEffect(generationState) {
        val st = generationState
        if (st is GenerationUiState.Error) {
            snackbarHostState.showSnackbar(st.message)
            viewModel.dismissErrorBanner()
        }
    }

    // Auto-scroll when messages or streaming chunk updates
    val streamingTextLength = (generationState as? GenerationUiState.Streaming)?.text?.length ?: 0
    LaunchedEffect(messages.size, streamingTextLength, generationState) {
        val total = messages.size + if (generationState !is GenerationUiState.Idle) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    // Back handler for drawer / sheets
    BackHandler(enabled = drawerState.isOpen || showStudyProfileSheet || showApiKeySheet || showAboutDialog) {
        when {
            showAboutDialog -> showAboutDialog = false
            showApiKeySheet -> showApiKeySheet = false
            showStudyProfileSheet -> showStudyProfileSheet = false
            drawerState.isOpen -> scope.launch { drawerState.close() }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ChatDrawerContent(
                sessions = sessions,
                activeSessionId = activeSessionId,
                themePreference = settings.themePreference,
                isCustomKeyActive = apiKeyConfig.isCustomActive,
                signedInEmail = signedInEmail,
                onNewChat = {
                    viewModel.startNewChat()
                    scope.launch { drawerState.close() }
                },
                onSelectSession = { id ->
                    viewModel.selectSession(id)
                    scope.launch { drawerState.close() }
                },
                onDeleteSession = { id -> viewModel.deleteSession(id) },
                onClearAllHistory = { viewModel.clearAllHistory() },
                onThemeChanged = { mode -> viewModel.setThemePreference(mode) },
                onOpenApiKeySettings = {
                    scope.launch { drawerState.close() }
                    showApiKeySheet = true
                },
                onOpenAbout = {
                    scope.launch { drawerState.close() }
                    showAboutDialog = true
                },
                onSignOut = {
                    scope.launch { drawerState.close() }
                    viewModel.stopGenerating()
                    viewModel.stopSpeaking()
                    onSignOut()
                }
            )
        }
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Column {
                    CenterAlignedTopAppBar(
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        navigationIcon = {
                            IconButton(
                                onClick = { scope.launch { drawerState.open() } },
                                modifier = Modifier.testTag("drawer_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Menu,
                                    contentDescription = "Open chat history drawer"
                                )
                            }
                        },
                        title = {
                            Surface(
                                onClick = { showStudyProfileSheet = true },
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.testTag("study_profile_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Shivam",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "• Class ${settings.studyProfile.classLevel} ${settings.studyProfile.board.shortLabel}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Change class and board",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { showApiKeySheet = true },
                                modifier = Modifier.testTag("top_api_key_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Key,
                                    contentDescription = stringResource(R.string.api_key_option),
                                    tint = if (apiKeyConfig.isCustomActive) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                            IconButton(
                                onClick = {
                                    val next = if (isDarkActive) {
                                        ThemePreference.LIGHT
                                    } else {
                                        ThemePreference.DARK
                                    }
                                    viewModel.setThemePreference(next)
                                },
                                modifier = Modifier.testTag("theme_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (isDarkActive) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                    contentDescription = "Toggle light or dark mode"
                                )
                            }
                            IconButton(
                                onClick = { viewModel.startNewChat() },
                                modifier = Modifier.testTag("top_new_chat_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EditNote,
                                    contentDescription = stringResource(R.string.new_chat)
                                )
                            }
                        }
                    )
                    // Subtle Indian Tricolour hairline accent
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(SaffronPrimary, Color.White, IndiaGreen)
                                )
                            )
                    )
                }
            },
            bottomBar = {
                ChatComposerBar(
                    text = composerText,
                    onTextChanged = viewModel::onComposerTextChanged,
                    pendingImagePath = pendingImagePath,
                    isAttachingImage = isAttachingImage,
                    isGenerating = generationState is GenerationUiState.SearchingWeb ||
                        generationState is GenerationUiState.Thinking ||
                        generationState is GenerationUiState.Streaming,
                    isListening = isListening,
                    partialTranscript = partialTranscript,
                    webSearchMode = settings.webSearchMode,
                    voiceAutoSpeak = settings.voiceAutoSpeak,
                    showAttachMenu = showAttachMenu,
                    onToggleAttachMenu = { showAttachMenu = it },
                    onPickGalleryImage = {
                        showAttachMenu = false
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onTakeCameraPhoto = {
                        showAttachMenu = false
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            val uri = viewModel.createCameraUri()
                            pendingCameraUri = uri
                            cameraLauncher.launch(uri)
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    onClearPendingImage = viewModel::clearPendingImage,
                    onCycleWebSearchMode = {
                        val next = when (settings.webSearchMode) {
                            WebSearchMode.AUTO -> WebSearchMode.ALWAYS
                            WebSearchMode.ALWAYS -> WebSearchMode.OFF
                            WebSearchMode.OFF -> WebSearchMode.AUTO
                        }
                        viewModel.setWebSearchMode(next)
                    },
                    onToggleVoiceAutoSpeak = {
                        viewModel.setVoiceAutoSpeak(!settings.voiceAutoSpeak)
                    },
                    onMicClick = {
                        if (isListening) {
                            viewModel.stopVoiceInput()
                        } else {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                viewModel.startVoiceConversation(autoSend = true)
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                    onSendOrStopClick = {
                        val generating = generationState is GenerationUiState.SearchingWeb ||
                            generationState is GenerationUiState.Thinking ||
                            generationState is GenerationUiState.Streaming
                        if (generating) {
                            viewModel.stopGenerating()
                        } else {
                            viewModel.sendMessage()
                        }
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                if (messages.isEmpty() && generationState is GenerationUiState.Idle) {
                    WelcomeEmptyState(
                        studyProfile = settings.studyProfile,
                        onOpenStudyProfile = { showStudyProfileSheet = true },
                        onSuggestionClick = { suggestion ->
                            viewModel.updateStudyProfile(
                                settings.studyProfile.copy(subject = suggestion.subject)
                            )
                            viewModel.sendMessage(rawPrompt = suggestion.prompt)
                        },
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            MessageBubble(
                                message = msg,
                                isCopied = copiedMessageId == msg.id,
                                isSpeaking = speakingMessageId == msg.id,
                                isStreamingNow = false,
                                onCopy = {
                                    clipboard.setText(AnnotatedString(msg.content))
                                    viewModel.markMessageCopied(msg.id)
                                },
                                onSpeakToggle = {
                                    viewModel.toggleSpeakMessage(msg.id, msg.content)
                                },
                                onRegenerate = {
                                    viewModel.regenerateAnswer(msg.id)
                                }
                            )
                        }

                        when (val state = generationState) {
                            GenerationUiState.SearchingWeb -> {
                                item(key = "status_searching") {
                                    StatusIndicatorRow(label = stringResource(R.string.searching_web_label))
                                }
                            }
                            GenerationUiState.Thinking -> {
                                item(key = "status_thinking") {
                                    StatusIndicatorRow(label = stringResource(R.string.thinking_label))
                                }
                            }
                            is GenerationUiState.Streaming -> {
                                item(key = "streaming_message") {
                                    MessageBubble(
                                        message = ChatMessageUi(
                                            id = state.messageId,
                                            sessionId = activeSessionId,
                                            isUser = false,
                                            content = state.text,
                                            sources = state.sources,
                                            searchUnavailable = state.searchUnavailable,
                                            timestamp = System.currentTimeMillis()
                                        ),
                                        isCopied = false,
                                        isSpeaking = false,
                                        isStreamingNow = true,
                                        onCopy = {},
                                        onSpeakToggle = {},
                                        onRegenerate = {}
                                    )
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }
        }
    }

    if (showStudyProfileSheet) {
        StudyProfileSheet(
            currentProfile = settings.studyProfile,
            onSaveProfile = viewModel::updateStudyProfile,
            onDismiss = { showStudyProfileSheet = false }
        )
    }

    if (showApiKeySheet) {
        ApiKeySettingsSheet(
            currentConfig = apiKeyConfig,
            testStatus = apiKeyTestStatus,
            onTestKey = viewModel::testCustomApiKey,
            onSaveConfig = viewModel::saveApiKeyConfig,
            onClearKey = viewModel::clearCustomApiKey,
            onResetTestStatus = viewModel::resetApiKeyTestStatus,
            onDismiss = { showApiKeySheet = false }
        )
    }

    if (showAboutDialog) {
        AboutIaioDialog(onDismiss = { showAboutDialog = false })
    }
}

@Composable
private fun StatusIndicatorRow(label: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.2.dp,
            color = MaterialTheme.colorScheme.secondary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ChatComposerBar(
    text: String,
    onTextChanged: (String) -> Unit,
    pendingImagePath: String?,
    isAttachingImage: Boolean,
    isGenerating: Boolean,
    isListening: Boolean,
    partialTranscript: String,
    webSearchMode: WebSearchMode,
    voiceAutoSpeak: Boolean,
    showAttachMenu: Boolean,
    onToggleAttachMenu: (Boolean) -> Unit,
    onPickGalleryImage: () -> Unit,
    onTakeCameraPhoto: () -> Unit,
    onClearPendingImage: () -> Unit,
    onCycleWebSearchMode: () -> Unit,
    onToggleVoiceAutoSpeak: () -> Unit,
    onMicClick: () -> Unit,
    onSendOrStopClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(modifier = Modifier.widthIn(max = 760.dp)) {
                // Live Voice Listening Indicator
                AnimatedVisibility(visible = isListening) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = partialTranscript.ifBlank {
                                    stringResource(R.string.listening_placeholder)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(onClick = onMicClick) {
                                Text("Stop")
                            }
                        }
                    }
                }

                // Pending image preview
                AnimatedVisibility(visible = pendingImagePath != null || isAttachingImage) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isAttachingImage) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Preparing image…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (!pendingImagePath.isNullOrBlank()) {
                            Box(modifier = Modifier.size(72.dp)) {
                                AsyncImage(
                                    model = File(pendingImagePath),
                                    contentDescription = "Attached question photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outline,
                                            RoundedCornerShape(12.dp)
                                        )
                                )
                                Surface(
                                    onClick = onClearPendingImage,
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp)
                                        .size(22.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.clear_image),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick mode toggles (Web Search + Voice Auto-Read)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val webActive = webSearchMode != WebSearchMode.OFF
                    Surface(
                        onClick = onCycleWebSearchMode,
                        shape = RoundedCornerShape(50),
                        color = if (webActive) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        modifier = Modifier.testTag("web_search_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (webActive) Icons.Rounded.Public else Icons.Rounded.PublicOff,
                                contentDescription = stringResource(R.string.web_search_label),
                                tint = if (webActive) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = webSearchMode.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (webActive) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }

                    Surface(
                        onClick = onToggleVoiceAutoSpeak,
                        shape = RoundedCornerShape(50),
                        color = if (voiceAutoSpeak) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        modifier = Modifier.testTag("voice_mode_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (voiceAutoSpeak) {
                                    Icons.AutoMirrored.Rounded.VolumeUp
                                } else {
                                    Icons.AutoMirrored.Rounded.VolumeOff
                                },
                                contentDescription = stringResource(R.string.voice_mode_label),
                                tint = if (voiceAutoSpeak) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (voiceAutoSpeak) "Voice Reply On" else "Voice Reply Off",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (voiceAutoSpeak) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }

                // Rounded ChatGPT-style Input Pill
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(26.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline,
                            RoundedCornerShape(26.dp)
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Box {
                            IconButton(
                                onClick = { onToggleAttachMenu(true) },
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("attach_image_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddPhotoAlternate,
                                    contentDescription = "Attach question photo",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = showAttachMenu,
                                onDismissRequest = { onToggleAttachMenu(false) }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.attach_gallery)) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                                    },
                                    onClick = onPickGalleryImage
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.attach_camera)) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                                    },
                                    onClick = onTakeCameraPhoto
                                )
                            }
                        }

                        TextField(
                            value = text,
                            onValueChange = onTextChanged,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.ask_placeholder),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            maxLines = 5,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (!isGenerating && (text.isNotBlank() || pendingImagePath != null)) {
                                        onSendOrStopClick()
                                    }
                                }
                            ),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_input_field")
                        )

                        IconButton(
                            onClick = onMicClick,
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("mic_button")
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = "Voice input microphone",
                                tint = if (isListening) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        val canSend = isGenerating || text.isNotBlank() || pendingImagePath != null
                        Surface(
                            onClick = { if (canSend) onSendOrStopClick() },
                            enabled = canSend,
                            shape = CircleShape,
                            color = if (canSend) {
                                if (isGenerating) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                            modifier = Modifier
                                .padding(end = 2.dp, bottom = 2.dp)
                                .size(42.dp)
                                .testTag("send_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isGenerating) {
                                        Icons.Rounded.Stop
                                    } else {
                                        Icons.AutoMirrored.Rounded.Send
                                    },
                                    contentDescription = if (isGenerating) "Stop generating" else "Send question",
                                    tint = if (canSend) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutIaioDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Image(
                painter = painterResource(id = R.drawable.img_iaio_logo),
                contentDescription = "IAIO Logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
            )
        },
        title = {
            Text(
                text = "IAIO — Indian AI Organisation",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.creator_exact_answer),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "App Name: Shivam\nCreated By: SHIVANSHU\nSupports Class 1 to 12 (CBSE, UP Board, ICSE) in Hindi & English medium, step-by-step Maths, Science, Humanities, Computer Science, Voice Q&A, Photo solving, and live Web Search.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
