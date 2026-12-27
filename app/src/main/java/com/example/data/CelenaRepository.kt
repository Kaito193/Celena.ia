package com.example.data

import com.example.core.OperationType
import com.example.core.SecretGuard
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private val VALID_ID_REGEX = Regex("""^[a-zA-Z0-9_\-]+$""")

class CelenaRepository(
    private val db: FirebaseFirestore
) {
    private val auth get() = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Utilisateur non connecté.")
        }
        return uid
    }

    private fun requireValidId(id: String, label: String): String {
        require(id.length in 1..128 && VALID_ID_REGEX.matches(id)) { "Identifiant $label invalide." }
        return id
    }

    private fun <T> Flow<T>.logFirestoreErrors(
        uid: String,
        operation: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operation, path)
        }
        throw error
    }

    // --- Profile ---

    fun observeProfile(uid: String): Flow<UserProfile?> = flow {
        require(uid.isNotBlank()) { "UID manquant" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    suspend fun ensureUserProfile(defaultDisplayName: String): Result<UserProfile> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                return Result.success(existing ?: UserProfile(userId = uid, displayName = defaultDisplayName.take(80)))
            }
            val safeName = defaultDisplayName.trim().take(80)
            val payload = mapOf(
                "userId" to uid,
                "displayName" to safeName,
                "persona" to CelenaPersona.EXECUTIF.id,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(UserProfile(userId = uid, displayName = safeName, persona = CelenaPersona.EXECUTIF.id))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(displayName: String, persona: CelenaPersona): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val docRef = db.collection("users").document(uid)
            docRef.update(
                mapOf(
                    "displayName" to displayName.trim().take(80),
                    "persona" to persona.id,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Chats ---

    fun observeChats(uid: String): Flow<List<ChatSession>> = flow {
        require(uid.isNotBlank()) { "UID manquant" }
        val path = "users/$uid/chats"
        emitAll(
            db.collection("users").document(uid).collection("chats")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeMessages(uid: String, chatId: String): Flow<List<ChatMessage>> = flow {
        require(uid.isNotBlank()) { "UID manquant" }
        requireValidId(chatId, "chatId")
        val path = "users/$uid/chats/$chatId/messages"
        emitAll(
            db.collection("users").document(uid)
                .collection("chats").document(chatId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun createChat(
        title: String = "Nouvelle discussion",
        pinned: Boolean = false,
        welcomeText: String? = null
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chats"
        return try {
            val uid = requireUserId()
            val chatRef = db.collection("users").document(uid).collection("chats").document()
            path = chatRef.path
            val safeTitle = title.trim().ifBlank { "Nouvelle discussion" }.take(80)
            val safeWelcome = welcomeText?.take(20000)
            val batch = db.batch()
            batch.set(
                chatRef,
                mapOf(
                    "userId" to uid,
                    "title" to safeTitle,
                    "pinned" to pinned,
                    "preview" to (safeWelcome?.take(180) ?: ""),
                    "messageCount" to if (safeWelcome != null) 1L else 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (safeWelcome != null) {
                val msgRef = chatRef.collection("messages").document()
                batch.set(
                    msgRef,
                    mapOf(
                        "userId" to uid,
                        "role" to "ai",
                        "text" to safeWelcome,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(chatRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun renameChat(chatId: String, newTitle: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chats/$chatId"
        return try {
            val uid = requireUserId()
            requireValidId(chatId, "chatId")
            val safeTitle = newTitle.trim().take(80)
            require(safeTitle.isNotEmpty()) { "Le titre ne peut pas être vide." }
            val docRef = db.collection("users").document(uid).collection("chats").document(chatId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "title" to safeTitle,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun togglePinChat(chatId: String, pinned: Boolean): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chats/$chatId"
        return try {
            val uid = requireUserId()
            requireValidId(chatId, "chatId")
            val docRef = db.collection("users").document(uid).collection("chats").document(chatId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "pinned" to pinned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteChat(chatId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chats/$chatId"
        return try {
            val uid = requireUserId()
            requireValidId(chatId, "chatId")
            val chatRef = db.collection("users").document(uid).collection("chats").document(chatId)
            path = chatRef.path
            val messages = chatRef.collection("messages").get().await()
            val batch = db.batch()
            for (doc in messages.documents) {
                batch.delete(doc.reference)
            }
            batch.delete(chatRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        chatId: String,
        role: String,
        text: String,
        attachment: PendingAttachment? = null,
        newTitleIfFirst: String? = null
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chats/$chatId/messages"
        return try {
            val uid = requireUserId()
            requireValidId(chatId, "chatId")
            require(role == "user" || role == "ai") { "Rôle invalide." }
            val safeText = text.take(20000)
            val chatRef = db.collection("users").document(uid).collection("chats").document(chatId)
            val msgRef = chatRef.collection("messages").document()
            path = msgRef.path

            val msgPayload = mapOf(
                "userId" to uid,
                "role" to role,
                "text" to safeText,
                "attachmentName" to attachment?.name?.take(200),
                "attachmentType" to attachment?.mimeType?.take(100),
                "attachmentSize" to attachment?.sizeBytes?.coerceIn(0L, 25_000_000L),
                "attachmentIsImage" to attachment?.isImage,
                "attachmentUri" to attachment?.uriString?.take(1000),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val batch = db.batch()
            batch.set(msgRef, msgPayload)

            val preview = safeText.ifBlank { attachment?.name ?: "" }.take(180)
            val chatUpdate = mutableMapOf<String, Any>(
                "preview" to preview,
                "messageCount" to FieldValue.increment(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val safeTitle = newTitleIfFirst?.trim()?.take(80)
            if (!safeTitle.isNullOrEmpty()) {
                chatUpdate["title"] = safeTitle
            }
            batch.update(chatRef, chatUpdate)

            if (attachment != null && role == "user") {
                val libRef = db.collection("users").document(uid).collection("libraryItems").document()
                batch.set(
                    libRef,
                    mapOf(
                        "userId" to uid,
                        "name" to attachment.name.ifBlank { "fichier" }.take(200),
                        "mimeType" to attachment.mimeType.ifBlank { "application/octet-stream" }.take(100),
                        "sizeBytes" to attachment.sizeBytes.coerceIn(0L, 25_000_000L),
                        "imageAttachment" to attachment.isImage,
                        "localUri" to attachment.uriString.take(1000),
                        "chatId" to chatId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Memories ---

    fun observeMemories(uid: String): Flow<List<MemoryItem>> = flow {
        require(uid.isNotBlank()) { "UID manquant" }
        val path = "users/$uid/memories"
        emitAll(
            db.collection("users").document(uid).collection("memories")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(MemoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun addMemory(category: MemoryCategory, key: String, value: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/memories"
        return try {
            val uid = requireUserId()
            val cleanKey = key.trim().take(80)
            val cleanValue = value.trim().take(500)
            require(cleanKey.isNotEmpty() && cleanValue.isNotEmpty()) { "Clé et valeur requises." }
            require(!SecretGuard.hasSecret("$cleanKey $cleanValue")) {
                "Refusé : mots de passe, clés API, codes ou données bancaires interdits."
            }
            val docRef = db.collection("users").document(uid).collection("memories").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "category" to category.id,
                    "key" to cleanKey,
                    "value" to cleanValue,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemory(
        memoryId: String,
        category: MemoryCategory,
        key: String,
        value: String
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/memories/$memoryId"
        return try {
            val uid = requireUserId()
            requireValidId(memoryId, "memoryId")
            val cleanKey = key.trim().take(80)
            val cleanValue = value.trim().take(500)
            require(cleanKey.isNotEmpty() && cleanValue.isNotEmpty()) { "Clé et valeur requises." }
            require(!SecretGuard.hasSecret("$cleanKey $cleanValue")) {
                "Refusé : mots de passe, clés API, codes ou données bancaires interdits."
            }
            val docRef = db.collection("users").document(uid).collection("memories").document(memoryId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "category" to category.id,
                    "key" to cleanKey,
                    "value" to cleanValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(memoryId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/memories/$memoryId"
        return try {
            val uid = requireUserId()
            requireValidId(memoryId, "memoryId")
            val docRef = db.collection("users").document(uid).collection("memories").document(memoryId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Autopilot ---

    fun observeAutopilotSteps(uid: String): Flow<List<AutopilotStep>> = flow {
        require(uid.isNotBlank()) { "UID manquant" }
        val path = "users/$uid/autopilotSteps"
        emitAll(
            db.collection("users").document(uid).collection("autopilotSteps")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AutopilotStep::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun saveAutopilotPlan(
        goal: String,
        steps: List<Pair<String, String>>
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/autopilotSteps"
        return try {
            val uid = requireUserId()
            val cleanGoal = goal.trim().take(160)
            require(cleanGoal.isNotEmpty()) { "Objectif requis." }
            val batch = db.batch()
            val col = db.collection("users").document(uid).collection("autopilotSteps")
            steps.take(8).forEach { (title, detail) ->
                val ref = col.document()
                batch.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "goal" to cleanGoal,
                        "title" to title.trim().ifBlank { "Étape" }.take(200),
                        "detail" to detail.trim().take(500),
                        "status" to "pending_approval",
                        "requiresApproval" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun approveAutopilotStep(stepId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/autopilotSteps/$stepId"
        return try {
            val uid = requireUserId()
            requireValidId(stepId, "stepId")
            val docRef = db.collection("users").document(uid).collection("autopilotSteps").document(stepId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "status" to "done",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAutopilotStep(stepId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/autopilotSteps/$stepId"
        return try {
            val uid = requireUserId()
            requireValidId(stepId, "stepId")
            val docRef = db.collection("users").document(uid).collection("autopilotSteps").document(stepId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Library ---

    fun observeLibraryItems(uid: String): Flow<List<LibraryItem>> = flow {
        require(uid.isNotBlank()) { "UID manquant" }
        val path = "users/$uid/libraryItems"
        emitAll(
            db.collection("users").document(uid).collection("libraryItems")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(LibraryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun deleteLibraryItem(itemId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/libraryItems/$itemId"
        return try {
            val uid = requireUserId()
            requireValidId(itemId, "itemId")
            val docRef = db.collection("users").document(uid).collection("libraryItems").document(itemId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
