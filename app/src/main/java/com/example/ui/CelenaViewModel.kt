package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.CelenaAiService
import com.example.ai.MediaPayload
import com.example.core.SecretGuard
import com.example.data.AutopilotStep
import com.example.data.CelenaDestination
import com.example.data.CelenaPersona
import com.example.data.CelenaRepository
import com.example.data.ChatMessage
import com.example.data.ChatSession
import com.example.data.LibraryItem
import com.example.data.MemoryCategory
import com.example.data.MemoryItem
import com.example.data.PendingAttachment
import com.example.data.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

private const val TAG = "CelenaViewModel"
private const val MAX_ATTACHMENT_BYTES = 15L * 1024L * 1024L
private const val MAX_IMAGE_DIM = 1280

sealed interface StreamUiState<out T> {
    data object Loading : StreamUiState<Nothing>
    data class Success<T>(val data: T) : StreamUiState<T>
    data class Error(val message: String) : StreamUiState<Nothing>
}

data class CelenaUiState(
    val currentDestination: CelenaDestination = CelenaDestination.CHAT,
    val activeChatId: String? = null,
    val searchQuery: String = "",
    val promptDraft: String = "",
    val pendingAttachment: PendingAttachment? = null,
    val isGeneratingReply: Boolean = false,
    val streamingReplyText: String = "",
    val aiError: String? = null,
    val isGeneratingAutopilot: Boolean = false,
    val autopilotError: String? = null,
    val memoryError: String? = null,
    val voiceOverlayVisible: Boolean = false,
    val voiceTranscript: String = "",
    val voiceReply: String = "",
    val voiceIsProcessing: Boolean = false,
    val toastMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class CelenaViewModel(
    private val uid: String,
    private val userDisplayName: String,
    private val repository: CelenaRepository,
    private val aiService: CelenaAiService = CelenaAiService()
) : ViewModel() {

    private val _uiState = MutableStateFlow(CelenaUiState())
    val uiState: StateFlow<CelenaUiState> = _uiState.asStateFlow()

    private val _activeChatId = MutableStateFlow<String?>(null)
    private var hasEnsuredInitialChat = false

    val profileState: StateFlow<StreamUiState<UserProfile?>> =
        repository.observeProfile(uid)
            .map<UserProfile?, StreamUiState<UserProfile?>> { StreamUiState.Success(it) }
            .catch { error -> handleFlowError(error, "Impossible de charger le profil.") }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), StreamUiState.Loading)

    val chatsState: StateFlow<StreamUiState<List<ChatSession>>> =
        repository.observeChats(uid)
            .map<List<ChatSession>, StreamUiState<List<ChatSession>>> { list ->
                if (list.isNotEmpty() && (_activeChatId.value == null || list.none { it.id == _activeChatId.value })) {
                    val nextId = list.first().id
                    _activeChatId.value = nextId
                    _uiState.update { it.copy(activeChatId = nextId) }
                } else if (list.isEmpty() && !hasEnsuredInitialChat) {
                    hasEnsuredInitialChat = true
                    createInitialWelcomeChat()
                }
                StreamUiState.Success(list)
            }
            .catch { error -> handleFlowError(error, "Impossible de charger les conversations.") }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), StreamUiState.Loading)

    val messagesState: StateFlow<StreamUiState<List<ChatMessage>>> =
        _activeChatId.flatMapLatest { chatId ->
            if (chatId.isNullOrBlank()) {
                flowOf(StreamUiState.Success(emptyList()))
            } else {
                repository.observeMessages(uid, chatId)
                    .map<List<ChatMessage>, StreamUiState<List<ChatMessage>>> { StreamUiState.Success(it) }
                    .catch { error -> handleFlowError(error, "Impossible de charger les messages.") }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), StreamUiState.Success(emptyList()))

    val memoriesState: StateFlow<StreamUiState<List<MemoryItem>>> =
        repository.observeMemories(uid)
            .map<List<MemoryItem>, StreamUiState<List<MemoryItem>>> { StreamUiState.Success(it) }
            .catch { error -> handleFlowError(error, "Impossible de charger la mémoire.") }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), StreamUiState.Loading)

    val autopilotState: StateFlow<StreamUiState<List<AutopilotStep>>> =
        repository.observeAutopilotSteps(uid)
            .map<List<AutopilotStep>, StreamUiState<List<AutopilotStep>>> { StreamUiState.Success(it) }
            .catch { error -> handleFlowError(error, "Impossible de charger Autopilot.") }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), StreamUiState.Loading)

    val libraryState: StateFlow<StreamUiState<List<LibraryItem>>> =
        repository.observeLibraryItems(uid)
            .map<List<LibraryItem>, StreamUiState<List<LibraryItem>>> { StreamUiState.Success(it) }
            .catch { error -> handleFlowError(error, "Impossible de charger la bibliothèque.") }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), StreamUiState.Loading)

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(userDisplayName)
        }
    }

    private suspend fun kotlinx.coroutines.flow.FlowCollector<StreamUiState<Nothing>>.handleFlowError(
        error: Throwable,
        fallback: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        emit(StreamUiState.Error(rootError.localizedMessage ?: fallback))
    }

    private fun currentPersona(): CelenaPersona {
        val profile = (profileState.value as? StreamUiState.Success)?.data
        return CelenaPersona.fromId(profile?.persona)
    }

    private fun currentMemories(): List<MemoryItem> =
        (memoriesState.value as? StreamUiState.Success)?.data.orEmpty()

    private fun currentMessages(): List<ChatMessage> =
        (messagesState.value as? StreamUiState.Success)?.data.orEmpty()

    private fun currentChats(): List<ChatSession> =
        (chatsState.value as? StreamUiState.Success)?.data.orEmpty()

    private fun createInitialWelcomeChat() {
        viewModelScope.launch {
            val welcome = "Bienvenue${if (userDisplayName.isNotBlank()) " $userDisplayName" else ""}. Je suis CELENA AI — BY HIGH SOCIETY. Comment puis-je t'assister aujourd'hui ?"
            val res = repository.createChat(
                title = "Bienvenue HIGH SOCIETY",
                pinned = true,
                welcomeText = welcome
            )
            res.onSuccess { chatId ->
                _activeChatId.value = chatId
                _uiState.update { it.copy(activeChatId = chatId) }
            }.onFailure { e ->
                showToast(e.localizedMessage ?: "Erreur d'initialisation du chat.")
            }
        }
    }

    fun navigateTo(destination: CelenaDestination) {
        _uiState.update { it.copy(currentDestination = destination, memoryError = null, autopilotError = null) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun updatePromptDraft(text: String) {
        _uiState.update { it.copy(promptDraft = text) }
    }

    fun clearAiError() {
        _uiState.update { it.copy(aiError = null) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    fun selectChat(chatId: String) {
        _activeChatId.value = chatId
        _uiState.update {
            it.copy(
                activeChatId = chatId,
                currentDestination = CelenaDestination.CHAT,
                aiError = null
            )
        }
    }

    fun createNewChat() {
        viewModelScope.launch {
            val res = repository.createChat(
                title = "Nouvelle discussion",
                pinned = false,
                welcomeText = "Nouvelle session ouverte. Quel est ton objectif ?"
            )
            res.onSuccess { chatId ->
                _activeChatId.value = chatId
                _uiState.update {
                    it.copy(
                        activeChatId = chatId,
                        currentDestination = CelenaDestination.CHAT,
                        aiError = null
                    )
                }
            }.onFailure { e ->
                showToast(e.localizedMessage ?: "Impossible de créer la conversation.")
            }
        }
    }

    fun renameChat(chatId: String, newTitle: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch {
            repository.renameChat(chatId, newTitle)
                .onSuccess { showToast("Conversation renommée") }
                .onFailure { showToast(it.localizedMessage ?: "Erreur lors du renommage.") }
        }
    }

    fun togglePinChat(chat: ChatSession) {
        viewModelScope.launch {
            repository.togglePinChat(chat.id, !chat.pinned)
                .onFailure { showToast(it.localizedMessage ?: "Erreur d'épinglage.") }
        }
    }

    fun deleteChat(chatId: String) {
        val chats = currentChats()
        if (chats.size <= 1) {
            showToast("Au moins une conversation est requise.")
            return
        }
        viewModelScope.launch {
            repository.deleteChat(chatId)
                .onSuccess {
                    if (_activeChatId.value == chatId) {
                        val next = currentChats().firstOrNull { it.id != chatId }?.id
                        _activeChatId.value = next
                        _uiState.update { it.copy(activeChatId = next) }
                    }
                    showToast("Conversation supprimée")
                }
                .onFailure { showToast(it.localizedMessage ?: "Erreur de suppression.") }
        }
    }

    fun attachUri(context: Context, uri: Uri, forceImage: Boolean = false) {
        viewModelScope.launch {
            val attachment = withContext(Dispatchers.IO) {
                runCatching {
                    val cr = context.contentResolver
                    val mime = cr.getType(uri) ?: if (forceImage) "image/jpeg" else "application/octet-stream"
                    var displayName = if (forceImage) "image.jpg" else "document"
                    var sizeBytes = 0L
                    cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                            if (nameIdx >= 0) c.getString(nameIdx)?.let { displayName = it }
                            if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sizeBytes = c.getLong(sizeIdx)
                        }
                    }
                    PendingAttachment(
                        uriString = uri.toString(),
                        name = displayName.take(200),
                        mimeType = mime.take(100),
                        sizeBytes = sizeBytes,
                        isImage = forceImage || mime.startsWith("image/")
                    )
                }.getOrNull()
            }
            if (attachment == null) {
                showToast("Impossible de lire ce fichier.")
                return@launch
            }
            if (attachment.sizeBytes > MAX_ATTACHMENT_BYTES) {
                showToast("Fichier trop volumineux (max 15 Mo).")
                return@launch
            }
            _uiState.update { it.copy(pendingAttachment = attachment) }
        }
    }

    fun clearAttachment() {
        _uiState.update { it.copy(pendingAttachment = null) }
    }

    fun sendMessage(context: Context) {
        val state = _uiState.value
        val promptText = state.promptDraft.trim()
        val attachment = state.pendingAttachment
        if ((promptText.isEmpty() && attachment == null) || state.isGeneratingReply) return

        viewModelScope.launch {
            val chatId = _activeChatId.value ?: run {
                val created = repository.createChat(title = (promptText.ifBlank { attachment?.name ?: "Chat" }).take(40))
                created.getOrNull() ?: run {
                    _uiState.update { it.copy(aiError = "Impossible de démarrer la conversation.") }
                    return@launch
                }
            }
            _activeChatId.value = chatId

            val historySnapshot = currentMessages()
            val shouldRetitle = historySnapshot.size <= 1
            val newTitle = if (shouldRetitle) {
                promptText.ifBlank { attachment?.name ?: "Nouvelle discussion" }.take(36)
            } else null

            _uiState.update {
                it.copy(
                    promptDraft = "",
                    pendingAttachment = null,
                    isGeneratingReply = true,
                    streamingReplyText = "",
                    aiError = null
                )
            }

            val mediaPayload = attachment?.let { loadMediaPayload(context, it) }

            val saveUser = repository.addMessage(
                chatId = chatId,
                role = "user",
                text = promptText,
                attachment = attachment,
                newTitleIfFirst = newTitle
            )
            if (saveUser.isFailure) {
                _uiState.update {
                    it.copy(
                        isGeneratingReply = false,
                        aiError = saveUser.exceptionOrNull()?.localizedMessage ?: "Échec de l'envoi."
                    )
                }
                return@launch
            }

            try {
                val reply = aiService.streamReply(
                    promptText = promptText,
                    historyMessages = historySnapshot,
                    persona = currentPersona(),
                    memories = currentMemories(),
                    media = mediaPayload,
                    onChunk = { accumulated ->
                        _uiState.update { it.copy(streamingReplyText = accumulated) }
                    }
                )
                repository.addMessage(chatId = chatId, role = "ai", text = reply)
                _uiState.update { it.copy(isGeneratingReply = false, streamingReplyText = "") }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI streaming timed out", e)
                _uiState.update {
                    it.copy(
                        isGeneratingReply = false,
                        streamingReplyText = "",
                        aiError = "Délai dépassé lors de la réponse Gemini. Veuillez réessayer."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI streaming failed", e)
                _uiState.update {
                    it.copy(
                        isGeneratingReply = false,
                        streamingReplyText = "",
                        aiError = e.localizedMessage ?: "Erreur Gemini. Veuillez réessayer."
                    )
                }
            }
        }
    }

    private suspend fun loadMediaPayload(context: Context, attachment: PendingAttachment): MediaPayload? =
        withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(attachment.uriString)
                val cr = context.contentResolver
                if (attachment.isImage) {
                    val raw = cr.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
                    var sample = 1
                    val maxSide = max(bounds.outWidth, bounds.outHeight)
                    while (maxSide / sample > MAX_IMAGE_DIM) sample *= 2
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                    val bmp: Bitmap? = BitmapFactory.decodeByteArray(raw, 0, raw.size, opts)
                    val jpegBytes = bmp?.let {
                        ByteArrayOutputStream().use { out ->
                            it.compress(Bitmap.CompressFormat.JPEG, 85, out)
                            out.toByteArray()
                        }
                    }
                    MediaPayload(
                        bitmap = bmp,
                        inlineBytes = jpegBytes,
                        mimeType = "image/jpeg",
                        fileName = attachment.name
                    )
                } else {
                    val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
                    if (bytes.size > MAX_ATTACHMENT_BYTES) return@runCatching null
                    MediaPayload(
                        inlineBytes = bytes,
                        mimeType = attachment.mimeType,
                        fileName = attachment.name
                    )
                }
            }.getOrNull()
        }

    // --- Voice Overlay ---

    fun openVoiceOverlay() {
        _uiState.update {
            it.copy(
                voiceOverlayVisible = true,
                voiceTranscript = "",
                voiceReply = "",
                voiceIsProcessing = false
            )
        }
    }

    fun closeVoiceOverlay() {
        _uiState.update { it.copy(voiceOverlayVisible = false, voiceIsProcessing = false) }
    }

    fun handleVoicePrompt(heardText: String, onSpeakReply: (String) -> Unit) {
        if (heardText.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(voiceTranscript = heardText, voiceIsProcessing = true, voiceReply = "") }
            val chatId = _activeChatId.value
            if (chatId != null) {
                repository.addMessage(chatId = chatId, role = "user", text = heardText)
            }
            try {
                val reply = aiService.streamReply(
                    promptText = heardText,
                    historyMessages = currentMessages(),
                    persona = currentPersona(),
                    memories = currentMemories(),
                    media = null,
                    onChunk = { accumulated ->
                        _uiState.update { it.copy(voiceReply = accumulated) }
                    }
                )
                if (chatId != null) {
                    repository.addMessage(chatId = chatId, role = "ai", text = reply)
                }
                _uiState.update { it.copy(voiceIsProcessing = false, voiceReply = reply) }
                onSpeakReply(reply)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Voice AI timed out", e)
                _uiState.update {
                    it.copy(voiceIsProcessing = false, voiceReply = "Délai dépassé. Réessayez.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice AI failed", e)
                _uiState.update {
                    it.copy(
                        voiceIsProcessing = false,
                        voiceReply = e.localizedMessage ?: "Erreur Gemini."
                    )
                }
            }
        }
    }

    // --- Memory ---

    fun addMemory(category: MemoryCategory, key: String, value: String, onDone: () -> Unit) {
        val cleanKey = key.trim()
        val cleanValue = value.trim()
        if (cleanKey.isEmpty() || cleanValue.isEmpty()) {
            _uiState.update { it.copy(memoryError = "Renseignez une clé et une valeur.") }
            return
        }
        if (SecretGuard.hasSecret("$cleanKey $cleanValue")) {
            _uiState.update {
                it.copy(memoryError = "Refusé : mots de passe, clés API, codes ou données bancaires interdits.")
            }
            return
        }
        _uiState.update { it.copy(memoryError = null) }
        viewModelScope.launch {
            repository.addMemory(category, cleanKey, cleanValue)
                .onSuccess {
                    showToast("Souvenir enregistré")
                    onDone()
                }
                .onFailure { e ->
                    _uiState.update { it.copy(memoryError = e.localizedMessage ?: "Échec d'enregistrement.") }
                }
        }
    }

    fun updateMemory(item: MemoryItem, newValue: String) {
        val cleanValue = newValue.trim()
        if (cleanValue.isEmpty()) return
        if (SecretGuard.hasSecret("${item.key} $cleanValue")) {
            showToast("Secret bloqué")
            return
        }
        viewModelScope.launch {
            repository.updateMemory(item.id, MemoryCategory.fromId(item.category), item.key, cleanValue)
                .onSuccess { showToast("Souvenir mis à jour") }
                .onFailure { showToast(it.localizedMessage ?: "Échec de mise à jour.") }
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            repository.deleteMemory(memoryId)
                .onFailure { showToast(it.localizedMessage ?: "Échec de suppression.") }
        }
    }

    // --- Autopilot ---

    fun generateAutopilotPlan(goal: String, onSuccess: () -> Unit) {
        val cleanGoal = goal.trim()
        if (cleanGoal.isEmpty() || _uiState.value.isGeneratingAutopilot) return
        viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingAutopilot = true, autopilotError = null) }
            try {
                val steps = aiService.generateAutopilotPlan(
                    goal = cleanGoal,
                    persona = currentPersona(),
                    memories = currentMemories()
                )
                val saveRes = repository.saveAutopilotPlan(
                    goal = cleanGoal,
                    steps = steps.map { it.title to it.detail }
                )
                if (saveRes.isFailure) {
                    _uiState.update {
                        it.copy(
                            isGeneratingAutopilot = false,
                            autopilotError = saveRes.exceptionOrNull()?.localizedMessage ?: "Échec de sauvegarde."
                        )
                    }
                    return@launch
                }
                _uiState.update { it.copy(isGeneratingAutopilot = false) }
                showToast("Plan Autopilot généré")
                onSuccess()
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Autopilot timed out", e)
                _uiState.update {
                    it.copy(
                        isGeneratingAutopilot = false,
                        autopilotError = "Délai dépassé lors de la planification."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Autopilot failed", e)
                _uiState.update {
                    it.copy(
                        isGeneratingAutopilot = false,
                        autopilotError = e.localizedMessage ?: "Impossible de générer le plan Autopilot."
                    )
                }
            }
        }
    }

    fun approveStep(stepId: String) {
        viewModelScope.launch {
            repository.approveAutopilotStep(stepId)
                .onSuccess { showToast("Étape approuvée") }
                .onFailure { showToast(it.localizedMessage ?: "Échec de validation.") }
        }
    }

    fun deleteAutopilotStep(stepId: String) {
        viewModelScope.launch {
            repository.deleteAutopilotStep(stepId)
                .onFailure { showToast(it.localizedMessage ?: "Échec de suppression.") }
        }
    }

    // --- Library ---

    fun deleteLibraryItem(itemId: String) {
        viewModelScope.launch {
            repository.deleteLibraryItem(itemId)
                .onFailure { showToast(it.localizedMessage ?: "Échec de suppression.") }
        }
    }

    // --- Settings ---

    fun saveSettings(displayName: String, persona: CelenaPersona) {
        viewModelScope.launch {
            repository.updateProfile(displayName, persona)
                .onSuccess { showToast("Paramètres enregistrés") }
                .onFailure { showToast(it.localizedMessage ?: "Erreur d'enregistrement.") }
        }
    }
}
