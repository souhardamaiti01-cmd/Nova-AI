package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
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
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.auth.signOut
import com.example.data.ChatMessage
import com.example.data.MessageRole
import com.example.data.ModelMode
import com.example.data.StreamState
import com.example.data.UiState
import com.example.firebase.getDebugAppCheckToken
import com.example.ui.NovaViewModel
import com.example.ui.components.AssistantMessageRow
import com.example.ui.components.ChatDrawerContent
import com.example.ui.components.ComposerBar
import com.example.ui.components.SettingsSheet
import com.example.ui.components.UserMessageBubble
import com.google.firebase.auth.FirebaseUser
import java.util.Locale
import kotlinx.coroutines.launch

private data class PromptStarter(
    val icon: ImageVector,
    val title: String,
    val prompt: String
)

private val PROMPT_STARTERS = listOf(
    PromptStarter(
        icon = Icons.Outlined.School,
        title = "Explain simply",
        prompt = "Explain how quantum computers work in simple everyday terms."
    ),
    PromptStarter(
        icon = Icons.Outlined.Code,
        title = "Write Kotlin code",
        prompt = "Write a clean Jetpack Compose animated shimmer loading card in Kotlin."
    ),
    PromptStarter(
        icon = Icons.Outlined.Explore,
        title = "Plan a trip",
        prompt = "Create a relaxed 3-day Kolkata food and heritage itinerary."
    ),
    PromptStarter(
        icon = Icons.Outlined.Translate,
        title = "বাংলায় গল্প",
        prompt = "বর্ষার সন্ধ্যা নিয়ে একটি ছোট ও সুন্দর বাংলা গল্প লিখে দাও।"
    )
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    user: FirebaseUser?,
    viewModel: NovaViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val selectedConversationId by viewModel.selectedConversationId.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val activeModelMode by viewModel.activeModelMode.collectAsStateWithLifecycle()
    val inputText by viewModel.inputText.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val pendingAttachment by viewModel.pendingAttachment.collectAsStateWithLifecycle()
    val streamState by viewModel.streamState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var showSettingsSheet by remember { mutableStateOf(false) }
    var speakingMessageKey by remember { mutableStateOf<String?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var ttsInstance by remember { mutableStateOf<TextToSpeech?>(null) }

    val copiedText = stringResource(R.string.copied)
    val voiceUnavailableText = stringResource(R.string.voice_unavailable)
    val ttsUnavailableText = stringResource(R.string.tts_unavailable)

    // Safe TextToSpeech lifecycle
    DisposableEffect(context) {
        val engine = TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                speakingMessageKey = null
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                speakingMessageKey = null
            }
        })
        ttsInstance = engine
        onDispose {
            engine.stop()
            engine.shutdown()
            ttsInstance = null
        }
    }

    // Zero-permission Android Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachImage(context, uri)
        }
    }

    // System Speech Recognizer Intent (no RECORD_AUDIO runtime permission needed)
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim()
            if (!spoken.isNullOrEmpty()) {
                val combined = if (inputText.isBlank()) spoken else "$inputText $spoken"
                viewModel.onInputTextChange(combined)
            }
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    fun toggleSpeak(key: String, text: String) {
        val engine = ttsInstance
        if (engine == null || !ttsReady) {
            scope.launch { snackbarHostState.showSnackbar(ttsUnavailableText) }
            return
        }
        if (speakingMessageKey == key) {
            engine.stop()
            speakingMessageKey = null
        } else {
            val hasBengali = text.any { it in '\u0980'..'\u09FF' }
            engine.language = if (hasBengali) Locale("bn", "IN") else Locale.getDefault()
            val plain = text
                .replace(Regex("```[\\s\\S]*?```"), " code block omitted. ")
                .replace(Regex("[*#`_]"), "")
                .take(3500)
            speakingMessageKey = key
            engine.speak(plain, TextToSpeech.QUEUE_FLUSH, null, key)
        }
    }

    fun launchVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Nova AI")
        }
        try {
            voiceLauncher.launch(intent)
        } catch (_: Exception) {
            scope.launch { snackbarHostState.showSnackbar(voiceUnavailableText) }
        }
    }

    fun shareText(content: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, content)
        }
        context.startActivity(Intent.createChooser(sendIntent, "Share via"))
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val usePermanentDrawer = maxWidth >= 840.dp
        val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

        if (!usePermanentDrawer) {
            BackHandler(enabled = drawerState.isOpen) {
                scope.launch { drawerState.close() }
            }
        }

        val drawerContent: @Composable () -> Unit = {
            ChatDrawerContent(
                user = user,
                conversationsState = conversationsState,
                selectedConversationId = selectedConversationId,
                searchQuery = searchQuery,
                onSearchQueryChange = viewModel::onSearchQueryChange,
                onNewChat = {
                    viewModel.startNewChat()
                    if (!usePermanentDrawer) scope.launch { drawerState.close() }
                },
                onSelectConversation = { conversation ->
                    viewModel.selectConversation(conversation)
                    if (!usePermanentDrawer) scope.launch { drawerState.close() }
                },
                onRenameConversation = viewModel::renameConversation,
                onTogglePinConversation = viewModel::togglePinConversation,
                onDeleteConversation = viewModel::deleteConversation,
                onOpenSettings = {
                    if (!usePermanentDrawer) scope.launch { drawerState.close() }
                    showSettingsSheet = true
                }
            )
        }

        val mainContent: @Composable () -> Unit = {
            ChatScaffold(
                user = user,
                selectedConversationId = selectedConversationId,
                messagesState = messagesState,
                streamState = streamState,
                activeModelMode = activeModelMode,
                inputText = inputText,
                pendingAttachment = pendingAttachment,
                speakingMessageKey = speakingMessageKey,
                showMenuIcon = !usePermanentDrawer,
                snackbarHostState = snackbarHostState,
                onOpenDrawer = { scope.launch { drawerState.open() } },
                onSelectMode = viewModel::setModelMode,
                onNewChat = viewModel::startNewChat,
                onInputChange = viewModel::onInputTextChange,
                onPickPhoto = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onRemovePhoto = viewModel::removeAttachment,
                onVoiceInput = ::launchVoiceInput,
                onSend = { viewModel.sendMessage() },
                onStarterClick = { starterPrompt -> viewModel.sendMessage(starterPrompt) },
                onStop = viewModel::stopGeneration,
                onRetry = viewModel::retryLastPrompt,
                onDismissError = viewModel::dismissError,
                onCopy = { reply ->
                    clipboard.setText(AnnotatedString(reply))
                    scope.launch { snackbarHostState.showSnackbar(copiedText) }
                },
                onToggleSpeak = ::toggleSpeak,
                onShare = ::shareText,
                onRegenerate = viewModel::regenerateLastReply
            )
        }

        if (usePermanentDrawer) {
            PermanentNavigationDrawer(
                drawerContent = drawerContent,
                content = mainContent
            )
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = drawerContent,
                content = mainContent
            )
        }
    }

    if (showSettingsSheet) {
        SettingsSheet(
            preferences = preferences,
            userEmail = user?.email,
            onSelectTheme = viewModel::updateThemeMode,
            onSelectDefaultMode = viewModel::updateDefaultModelMode,
            onSelectLanguage = viewModel::updateReplyLanguage,
            onSignOut = {
                viewModel.stopGeneration()
                signOut(credentialManager = credentialManager, scope = scope)
            },
            onDismiss = { showSettingsSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatScaffold(
    user: FirebaseUser?,
    selectedConversationId: String?,
    messagesState: UiState<List<ChatMessage>>,
    streamState: StreamState,
    activeModelMode: ModelMode,
    inputText: String,
    pendingAttachment: com.example.ui.PendingAttachment?,
    speakingMessageKey: String?,
    showMenuIcon: Boolean,
    snackbarHostState: SnackbarHostState,
    onOpenDrawer: () -> Unit,
    onSelectMode: (ModelMode) -> Unit,
    onNewChat: () -> Unit,
    onInputChange: (String) -> Unit,
    onPickPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onVoiceInput: () -> Unit,
    onSend: () -> Unit,
    onStarterClick: (String) -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    onDismissError: () -> Unit,
    onCopy: (String) -> Unit,
    onToggleSpeak: (String, String) -> Unit,
    onShare: (String) -> Unit,
    onRegenerate: () -> Unit
) {
    val isGenerating = streamState is StreamState.Thinking || streamState is StreamState.Streaming
    var modeMenuExpanded by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    if (showMenuIcon) {
                        IconButton(
                            onClick = onOpenDrawer,
                            modifier = Modifier.testTag("open_drawer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Menu,
                                contentDescription = stringResource(R.string.open_drawer),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                },
                title = {
                    Box {
                        Surface(
                            onClick = { modeMenuExpanded = true },
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.testTag("model_mode_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (activeModelMode == ModelMode.FAST) {
                                        Icons.Outlined.Bolt
                                    } else {
                                        Icons.Outlined.AutoAwesome
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${stringResource(R.string.app_name)} · ${activeModelMode.label}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDropDown,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = modeMenuExpanded,
                            onDismissRequest = { modeMenuExpanded = false }
                        ) {
                            ModelMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                text = mode.label,
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = mode.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (mode == ModelMode.FAST) {
                                                Icons.Outlined.Bolt
                                            } else {
                                                Icons.Outlined.AutoAwesome
                                            },
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    trailingIcon = {
                                        if (activeModelMode == mode) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    },
                                    onClick = {
                                        modeMenuExpanded = false
                                        onSelectMode(mode)
                                    }
                                )
                            }
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onNewChat,
                        modifier = Modifier.testTag("top_new_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddComment,
                            contentDescription = stringResource(R.string.new_chat),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                ComposerBar(
                    text = inputText,
                    attachment = pendingAttachment,
                    isGenerating = isGenerating,
                    onTextChange = onInputChange,
                    onPickPhoto = onPickPhoto,
                    onRemovePhoto = onRemovePhoto,
                    onVoiceInput = onVoiceInput,
                    onSend = onSend,
                    onStop = onStop,
                    modifier = Modifier.widthIn(max = 760.dp)
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedVisibility(visible = streamState is StreamState.Error) {
                val errorState = streamState as? StreamState.Error
                if (errorState != null) {
                    ErrorBanner(
                        message = errorState.message,
                        onRetry = onRetry,
                        onDismiss = onDismissError,
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                when (messagesState) {
                    is UiState.Loading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    is UiState.Error -> {
                        ErrorBanner(
                            message = messagesState.message,
                            onRetry = onNewChat,
                            onDismiss = onDismissError,
                            modifier = Modifier
                                .widthIn(max = 760.dp)
                                .padding(16.dp)
                        )
                    }
                    is UiState.Success -> {
                        val messages = messagesState.data
                        val showStreamRow = (streamState is StreamState.Thinking &&
                            streamState.conversationId == selectedConversationId) ||
                            (streamState is StreamState.Streaming &&
                                streamState.conversationId == selectedConversationId)

                        if (messages.isEmpty() && !showStreamRow) {
                            EmptyChatWelcome(
                                userFirstName = user?.displayName?.substringBefore(" "),
                                onStarterClick = onStarterClick,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = 680.dp)
                            )
                        } else {
                            val listState = rememberLazyListState()
                            val streamingTextLength = (streamState as? StreamState.Streaming)?.text?.length ?: 0

                            LaunchedEffect(messages.size, streamingTextLength, streamState) {
                                val targetIndex = (messages.size + if (showStreamRow) 1 else 0) - 1
                                if (targetIndex >= 0) {
                                    listState.animateScrollToItem(targetIndex)
                                }
                            }

                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = 760.dp)
                                    .testTag("messages_list")
                            ) {
                                itemsIndexed(
                                    items = messages,
                                    key = { _, msg -> msg.id }
                                ) { index, msg ->
                                    if (msg.resolvedRole == MessageRole.USER) {
                                        UserMessageBubble(message = msg)
                                    } else {
                                        val isLatest = index == messages.lastIndex && !showStreamRow
                                        val badgeLabel = when {
                                            msg.modelName.contains("flash-lite") -> "Fast"
                                            msg.modelName.isNotBlank() -> "Smart"
                                            else -> ""
                                        }
                                        AssistantMessageRow(
                                            text = msg.text,
                                            isStreaming = false,
                                            isThinking = false,
                                            isLatest = isLatest,
                                            isSpeaking = speakingMessageKey == msg.id,
                                            modelLabel = badgeLabel,
                                            onCopy = { onCopy(msg.text) },
                                            onToggleSpeak = { onToggleSpeak(msg.id, msg.text) },
                                            onShare = { onShare(msg.text) },
                                            onRegenerate = onRegenerate
                                        )
                                    }
                                }

                                if (showStreamRow) {
                                    item(key = "streaming_reply") {
                                        when (streamState) {
                                            is StreamState.Thinking -> {
                                                AssistantMessageRow(
                                                    text = "",
                                                    isStreaming = true,
                                                    isThinking = true,
                                                    isLatest = true,
                                                    isSpeaking = false,
                                                    modelLabel = "",
                                                    onCopy = {},
                                                    onToggleSpeak = {},
                                                    onShare = {},
                                                    onRegenerate = {}
                                                )
                                            }
                                            is StreamState.Streaming -> {
                                                AssistantMessageRow(
                                                    text = streamState.text,
                                                    isStreaming = true,
                                                    isThinking = false,
                                                    isLatest = true,
                                                    isSpeaking = false,
                                                    modelLabel = "",
                                                    onCopy = {},
                                                    onToggleSpeak = {},
                                                    onShare = {},
                                                    onRegenerate = {}
                                                )
                                            }
                                            else -> Unit
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyChatWelcome(
    userFirstName: String?,
    onStarterClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val greeting = if (!userFirstName.isNullOrBlank()) {
        "Hello, $userFirstName"
    } else {
        "Hello there"
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Spacer(modifier = Modifier.height(24.dp))

        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(132.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.08f),
                                Color.Transparent
                            )
                        )
                    )
            )
            Image(
                painter = painterResource(id = R.drawable.img_nova_welcome_1797696630994),
                contentDescription = stringResource(R.string.welcome_art_desc),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(104.dp)
                    .clip(CircleShape)
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = greeting,
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.empty_greeting_suffix),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = stringResource(R.string.empty_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(28.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PROMPT_STARTERS.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { starter ->
                        StarterCard(
                            starter = starter,
                            onClick = { onStarterClick(starter.prompt) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun StarterCard(
    starter: PromptStarter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp,
        modifier = modifier.testTag("starter_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = starter.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = starter.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = starter.prompt,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ErrorBanner(
    message: String,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var tokenCopied by remember { mutableStateOf(false) }
    val showDebugTokenAction = BuildConfig.DEBUG &&
        message.contains("app check", ignoreCase = true)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    if (showDebugTokenAction) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (tokenCopied) {
                                "Debug token copied! Paste it in Firebase Console → App Check → Manage debug tokens, then tap Retry."
                            } else {
                                "On a debug APK, register this phone's App Check debug token in Firebase Console once."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showDebugTokenAction) {
                    TextButton(
                        onClick = {
                            val token = getDebugAppCheckToken(context)
                            if (!token.isNullOrBlank()) {
                                clipboard.setText(AnnotatedString(token))
                                tokenCopied = true
                            }
                        },
                        modifier = Modifier.testTag("copy_debug_token_button")
                    ) {
                        Text(
                            text = if (tokenCopied) "Copied!" else "Copy Token",
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
                TextButton(onClick = onRetry) {
                    Text(
                        text = stringResource(R.string.retry),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.dismiss),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }
}

