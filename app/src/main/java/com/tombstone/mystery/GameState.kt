package com.tombstone.mystery

data class Message(val role: String, val content: String)

class GameState {
    val messages: MutableList<Message> = mutableListOf()

    fun addUserMessage(text: String) {
        messages.add(Message("user", text))
    }

    fun addAssistantMessage(text: String) {
        messages.add(Message("assistant", text))
    }

    fun reset() {
        messages.clear()
    }

    fun toList(): List<Message> = messages.toList()
}
