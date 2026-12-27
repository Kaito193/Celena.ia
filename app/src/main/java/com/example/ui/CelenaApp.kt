package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOut
import com.example.data.CelenaDestination
import com.example.data.CelenaRepository
import com.example.data.ChatSession
import com.example.data.MemoryItem
import com.example.ui.components.CelenaDrawerContent
import com.example.ui.components.VoiceOverlay
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.PremiumAutopilotScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CelenaGold
import com.example.ui.theme.CelenaGoldTint
import com.example.ui.theme.DangerRed
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianDrawer
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.voice.VoiceController
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

@Composable
fun CelenaApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var checkingSession by remember { mutableStateOf(Firebase.auth.currentUser == null) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
            if (auth.currentUser != null) checkingSession = false
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                    checkingSession = false
                },
                onUnauthenticated = {
                    checkingSession = false
                }
            )
        }
    }

    when {
        checkingSession -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBlack),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = CelenaGold)
            }
        }
        currentUser == null -> {
            AuthScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
        }
        else -> {
            val user = currentUser!!
            val uid = user.uid
            key(uid) {
                CelenaAuthenticatedShell(
                    uid = uid,
                    userEmail = user.email.orEmpty(),
                    userDisplayName = user.displayName.orEmpty(),
                    onSignOut = {
                        signOut(credentialManager, scope) {
                            currentUser = null
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun CelenaAuthenticatedShell(
    uid: String,
    userEmail: String,
    userDisplayName: String,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    val repository = remember(uid) {
        val db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
        CelenaRepository(db)
    }

    val viewModel: CelenaViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                CelenaViewModel(
                    uid = uid,
                    userDisplayName = userDisplayName.ifBlank { userEmail.substringBefore("@") },
                    repository = repository
                )
            }
        }
    )

    val voiceController = remember { VoiceController(context) }
    DisposableEffect(Unit) {
        onDispose { voiceController.release() }
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val chatsState by viewModel.chatsState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val memoriesState by viewModel.memoriesState.collectAsStateWithLifecycle()
    val autopilotState by viewModel.autopilotState.collectAsStateWithLifecycle()
    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()

    val isListening by voiceController.isListening.collectAsStateWithLifecycle()
    val speakingMessageId by voiceController.speakingMessageId.collectAsStateWithLifecycle()

    var pendingVoiceAction by remember { mutableStateOf<String?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            viewModel.showToast(context.getString(R.string.voice_permission_denied))
            pendingVoiceAction = null
            return@rememberLauncherForActivityResult
        }
        when (pendingVoiceAction) {
            "dictate" -> voiceController.startListening(
                onResult = { heard -> viewModel.updatePromptDraft(heard) },
                onError = { err -> viewModel.showToast(err) }
            )
            "overlay" -> voiceController.startListening(
                onResult = { heard ->
                    viewModel.handleVoicePrompt(heard) { reply ->
                        voiceController.speak("voice_reply", reply)
                    }
                },
                onError = { err -> viewModel.showToast(err) }
            )
        }
        pendingVoiceAction = null
    }

    fun triggerVoice(action: String) {
        if (isListening) {
            voiceController.stopListening()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            if (action == "dictate") {
                voiceController.startListening(
                    onResult = { heard -> viewModel.updatePromptDraft(heard) },
                    onError = { err -> viewModel.showToast(err) }
                )
            } else {
                voiceController.startListening(
                    onResult = { heard ->
                        viewModel.handleVoicePrompt(heard) { reply ->
                            voiceController.speak("voice_reply", reply)
                        }
                    },
                    onError = { err -> viewModel.showToast(err) }
                )
            }
        } else {
            pendingVoiceAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Zero-permission Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachUri(context, uri, forceImage = true)
        }
    }

    // Document picker (PDF, text, JSON, CSV)
    val documentPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.attachUri(context, uri, forceImage = false)
        }
    }

    // Toast feedback
    LaunchedEffect(uiState.toastMessage) {
        uiState.toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    // Back navigation handling
    BackHandler(enabled = uiState.voiceOverlayVisible) {
        voiceController.stopListening()
        voiceController.stopSpeaking()
        viewModel.closeVoiceOverlay()
    }
    BackHandler(enabled = !uiState.voiceOverlayVisible && drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }
    BackHandler(
        enabled = !uiState.voiceOverlayVisible &&
            drawerState.isClosed &&
            uiState.currentDestination != CelenaDestination.CHAT
    ) {
        viewModel.navigateTo(CelenaDestination.CHAT)
    }

    val profile = (profileState as? StreamUiState.Success)?.data
    val chats = (chatsState as? StreamUiState.Success)?.data.orEmpty()
    val messages = (messagesState as? StreamUiState.Success)?.data.orEmpty()
    val memories = (memoriesState as? StreamUiState.Success)?.data.orEmpty()
    val autopilotSteps = (autopilotState as? StreamUiState.Success)?.data.orEmpty()
    val libraryItems = (libraryState as? StreamUiState.Success)?.data.orEmpty()

    var chatToRename by remember { mutableStateOf<ChatSession?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var chatToDelete by remember { mutableStateOf<ChatSession?>(null) }
    var memoryToEdit by remember { mutableStateOf<MemoryItem?>(null) }
    var memoryEditDraft by remember { mutableStateOf("") }

    val subtitleRes = when (uiState.currentDestination) {
        CelenaDestination.CHAT -> R.string.subtitle_chat
        CelenaDestination.MEMORY -> R.string.subtitle_memory
        CelenaDestination.LIBRARY -> R.string.subtitle_library
        CelenaDestination.PREMIUM -> R.string.subtitle_premium
        CelenaDestination.SETTINGS -> R.string.subtitle_settings
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                CelenaDrawerContent(
                    userEmail = userEmail,
                    userDisplayName = profile?.displayName.orEmpty().ifBlank { userDisplayName },
                    currentDestination = uiState.currentDestination,
                    activeChatId = uiState.activeChatId,
                    chats = chats,
                    searchQuery = uiState.searchQuery,
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onNavigate = { dest ->
                        viewModel.navigateTo(dest)
                        scope.launch { drawerState.close() }
                    },
                    onSelectChat = { chatId ->
                        viewModel.selectChat(chatId)
                        scope.launch { drawerState.close() }
                    },
                    onNewChat = {
                        viewModel.createNewChat()
                        scope.launch { drawerState.close() }
                    },
                    onTogglePin = viewModel::togglePinChat,
                    onRequestRename = { chat ->
                        renameDraft = chat.title
                        chatToRename = chat
                    },
                    onRequestDelete = { chat -> chatToDelete = chat },
                    onSignOut = {
                        voiceController.stopListening()
                        voiceController.stopSpeaking()
                        scope.launch { drawerState.close() }
                        onSignOut()
                    }
                )
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBlack)
            ) {
                // Header matching Celena obsidian aesthetic
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(ObsidianBlack, ObsidianBlack.copy(alpha = 0.88f), Color.Transparent)
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = ObsidianSurface,
                            border = BorderStroke(1.dp, HairlineBorder)
                        ) {
                            IconButton(
                                onClick = { scope.launch { drawerState.open() } },
                                modifier = Modifier.testTag("open_drawer_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Menu,
                                    contentDescription = stringResource(R.string.cd_open_menu),
                                    tint = TextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.brand_celena),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = CelenaGoldTint,
                                    border = BorderStroke(1.dp, CelenaGold.copy(alpha = 0.35f))
                                ) {
                                    Text(
                                        text = "FREE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CelenaGold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = stringResource(subtitleRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, HairlineBorder)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = viewModel::createNewChat,
                                modifier = Modifier.testTag("new_chat_top_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EditNote,
                                    contentDescription = stringResource(R.string.cd_new_chat),
                                    tint = TextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            IconButton(
                                onClick = { viewModel.navigateTo(CelenaDestination.PREMIUM) },
                                modifier = Modifier.testTag("premium_top_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = stringResource(R.string.cd_premium),
                                    tint = CelenaGold,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // Active destination content
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (uiState.currentDestination) {
                        CelenaDestination.CHAT -> {
                            val streamErr = (messagesState as? StreamUiState.Error)?.message
                                ?: (chatsState as? StreamUiState.Error)?.message
                            ChatScreen(
                                messages = messages,
                                promptDraft = uiState.promptDraft,
                                pendingAttachment = uiState.pendingAttachment,
                                isGenerating = uiState.isGeneratingReply,
                                streamingReplyText = uiState.streamingReplyText,
                                aiError = uiState.aiError ?: streamErr,
                                speakingMessageId = speakingMessageId,
                                isDictating = isListening && !uiState.voiceOverlayVisible,
                                onPromptChange = viewModel::updatePromptDraft,
                                onSend = { viewModel.sendMessage(context) },
                                onPickPhoto = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onPickDocument = {
                                    documentPickerLauncher.launch(
                                        arrayOf("application/pdf", "text/plain", "text/markdown", "application/json", "text/csv")
                                    )
                                },
                                onRemoveAttachment = viewModel::clearAttachment,
                                onDictateClick = { triggerVoice("dictate") },
                                onOpenVoiceMode = {
                                    voiceController.stopSpeaking()
                                    viewModel.openVoiceOverlay()
                                },
                                onSpeakMessage = { msgId, text -> voiceController.speak(msgId, text) },
                                onCopiedToast = { viewModel.showToast(context.getString(R.string.chat_copied)) },
                                onDismissError = viewModel::clearAiError
                            )
                        }

                        CelenaDestination.MEMORY -> {
                            MemoryScreen(
                                memories = memories,
                                memoryError = uiState.memoryError
                                    ?: (memoriesState as? StreamUiState.Error)?.message,
                                onAddMemory = viewModel::addMemory,
                                onRequestEdit = { item ->
                                    memoryEditDraft = item.value
                                    memoryToEdit = item
                                },
                                onDeleteMemory = viewModel::deleteMemory
                            )
                        }

                        CelenaDestination.LIBRARY -> {
                            LibraryScreen(
                                items = libraryItems,
                                onDeleteItem = viewModel::deleteLibraryItem
                            )
                        }

                        CelenaDestination.PREMIUM -> {
                            PremiumAutopilotScreen(
                                steps = autopilotSteps,
                                isGenerating = uiState.isGeneratingAutopilot,
                                autopilotError = uiState.autopilotError
                                    ?: (autopilotState as? StreamUiState.Error)?.message,
                                onGeneratePlan = viewModel::generateAutopilotPlan,
                                onApproveStep = viewModel::approveStep,
                                onDeleteStep = viewModel::deleteAutopilotStep,
                                onBackToChat = { viewModel.navigateTo(CelenaDestination.CHAT) }
                            )
                        }

                        CelenaDestination.SETTINGS -> {
                            SettingsScreen(
                                userEmail = userEmail,
                                profile = profile,
                                chatCount = chats.size,
                                memoryCount = memories.size,
                                libraryCount = libraryItems.size,
                                autopilotCount = autopilotSteps.size,
                                onSave = viewModel::saveSettings,
                                onSignOut = {
                                    voiceController.stopListening()
                                    voiceController.stopSpeaking()
                                    onSignOut()
                                }
                            )
                        }
                    }
                }
            }
        }

        // Fullscreen voice overlay
        AnimatedVisibility(
            visible = uiState.voiceOverlayVisible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            VoiceOverlay(
                isListening = isListening,
                isProcessing = uiState.voiceIsProcessing,
                isSpeaking = speakingMessageId == "voice_reply",
                transcript = uiState.voiceTranscript,
                reply = uiState.voiceReply,
                onMicClick = { triggerVoice("overlay") },
                onClose = {
                    voiceController.stopListening()
                    voiceController.stopSpeaking()
                    viewModel.closeVoiceOverlay()
                }
            )
        }

        // Snackbar / Toast host
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 96.dp, start = 20.dp, end = 20.dp)
        ) { data ->
            Snackbar(
                shape = CircleShape,
                containerColor = ObsidianSurface,
                contentColor = TextPrimary
            ) {
                Text(
                    text = data.visuals.message,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    // Rename Chat Dialog
    chatToRename?.let { target ->
        AlertDialog(
            onDismissRequest = { chatToRename = null },
            containerColor = ObsidianDrawer,
            title = { Text(stringResource(R.string.dialog_rename_title), color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameChat(target.id, renameDraft)
                        chatToRename = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CelenaGold, contentColor = Color.Black)
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { chatToRename = null }) {
                    Text(stringResource(R.string.action_cancel), color = TextSecondary)
                }
            }
        )
    }

    // Delete Chat Confirmation Dialog
    chatToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { chatToDelete = null },
            containerColor = ObsidianDrawer,
            title = { Text(stringResource(R.string.dialog_delete_chat_title), color = TextPrimary) },
            text = { Text(stringResource(R.string.dialog_delete_chat_msg), color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteChat(target.id)
                        chatToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed, contentColor = Color.White)
                ) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { chatToDelete = null }) {
                    Text(stringResource(R.string.action_cancel), color = TextSecondary)
                }
            }
        )
    }

    // Edit Memory Dialog
    memoryToEdit?.let { target ->
        AlertDialog(
            onDismissRequest = { memoryToEdit = null },
            containerColor = ObsidianDrawer,
            title = { Text(stringResource(R.string.dialog_edit_memory_title), color = TextPrimary) },
            text = {
                Column {
                    Text(
                        text = target.key,
                        style = MaterialTheme.typography.labelSmall,
                        color = CelenaGold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = memoryEditDraft,
                        onValueChange = { memoryEditDraft = it },
                        minLines = 2,
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateMemory(target, memoryEditDraft)
                        memoryToEdit = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CelenaGold, contentColor = Color.Black)
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { memoryToEdit = null }) {
                    Text(stringResource(R.string.action_cancel), color = TextSecondary)
                }
            }
        )
    }
}
