package com.hakkanshah.wingman.core.context

data class PromptMessage(val role: Role, val text: String) {
    enum class Role { SYSTEM, USER }
}
