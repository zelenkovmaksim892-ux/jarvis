package com.jarvis.assistant.core

import java.util.UUID

/** Immutable state exposed to the UI. */
sealed interface AssistantState {
    data object Idle : AssistantState
    data class Listening(val sessionId: String, val startedAtMillis: Long) : AssistantState
    data class Thinking(val requestId: String) : AssistantState
    data class Speaking(val messageId: String) : AssistantState
    data class Executing(val actionId: String, val description: String) : AssistantState
    data class Failed(val userMessage: String, val recoverable: Boolean = true) : AssistantState
}

enum class ListeningMode(val maxDurationMillis: Long) {
    FIXED_15_SECONDS(15_000L),
    FIXED_30_SECONDS(30_000L),
    VOICE_ACTIVITY(60_000L),
}

enum class MessageRole { USER, ASSISTANT, SYSTEM }

data class ConversationMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val text: String,
    val createdAtMillis: Long,
) {
    init {
        require(text.isNotBlank()) { "Message text must not be blank" }
        require(text.length <= MAX_MESSAGE_LENGTH) { "Message is too long" }
    }

    companion object { const val MAX_MESSAGE_LENGTH = 8_000 }
}

sealed interface AssistantCommand {
    data class Ask(val text: String) : AssistantCommand
    data object Stop : AssistantCommand
    data class SetListeningMode(val mode: ListeningMode) : AssistantCommand
    data class SetAlwaysListening(val enabled: Boolean) : AssistantCommand
}

sealed interface AssistantEvent {
    data class StateChanged(val state: AssistantState) : AssistantEvent
    data class MessageReceived(val message: ConversationMessage) : AssistantEvent
    data class Error(val safeMessage: String) : AssistantEvent
}

/** Core boundary. Android services, speech engines and AI providers implement adapters outside this package. */
interface AssistantEngine {
    val state: AssistantState
    suspend fun dispatch(command: AssistantCommand)
}
