package me.rerere.ai.provider

import kotlinx.serialization.Serializable

@Serializable
enum class ContextLimitSource {
    PROVIDER,
    RUNTIME,
    MANUAL,
}

/** Best raw provider/runtime-backed capacity available for context management and display. */
val Model.baseCapacityTokens: Int?
    get() = contextLength.takeIf { it > 0 }

/** Effective capacity considering user-defined manual limit override. */
val Model.contextCapacityTokens: Int?
    get() = contextLength.takeIf { it > 0 }
