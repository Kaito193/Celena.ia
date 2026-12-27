package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CelenaPersona(val id: String, val label: String, val instruction: String) {
    CONCIS(
        id = "concis",
        label = "Direct et concis",
        instruction = "Réponds de façon directe, structurée et concise, sans remplissage."
    ),
    EXECUTIF(
        id = "executif",
        label = "Exécutif HIGH SOCIETY",
        instruction = "Adopte un ton exécutif, raffiné, stratégique et orienté action."
    ),
    TECHNIQUE(
        id = "technique",
        label = "Technique & détaillé",
        instruction = "Fournis des explications techniques précises, rigoureuses et détaillées."
    );

    companion object {
        fun fromId(raw: String?): CelenaPersona =
            entries.firstOrNull { it.id == raw } ?: EXECUTIF
    }
}

enum class MemoryCategory(val id: String, val label: String) {
    PREFERENCE("preference", "Préférence"),
    PROJECT("project", "Projet"),
    PROFILE("profile", "Profil"),
    FACT("fact", "Fait");

    companion object {
        fun fromId(raw: String?): MemoryCategory =
            entries.firstOrNull { it.id == raw } ?: PREFERENCE
    }
}

enum class CelenaDestination {
    CHAT,
    MEMORY,
    LIBRARY,
    PREMIUM,
    SETTINGS
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val userId: String = "",
    val displayName: String = "",
    val persona: String = CelenaPersona.EXECUTIF.id,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "Nouvelle discussion",
    val pinned: Boolean = false,
    val preview: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val text: String = "",
    val attachmentName: String? = null,
    val attachmentType: String? = null,
    val attachmentSize: Long? = null,
    val attachmentIsImage: Boolean? = null,
    val attachmentUri: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = MemoryCategory.PREFERENCE.id,
    val key: String = "",
    val value: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AutopilotStep(
    @DocumentId val id: String = "",
    val userId: String = "",
    val goal: String = "",
    val title: String = "",
    val detail: String = "",
    val status: String = "pending_approval",
    val requiresApproval: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LibraryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val mimeType: String = "application/octet-stream",
    val sizeBytes: Long = 0L,
    val imageAttachment: Boolean = false,
    val localUri: String = "",
    val chatId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class PendingAttachment(
    val uriString: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val isImage: Boolean
)
