package me.rerere.ai.util

import kotlin.uuid.Uuid

/**
 * Represents an active key in a provider's key pool with its priority and metadata.
 */
data class PooledKey(
    val id: Uuid,
    val name: String,
    val value: String,
    val priority: Int,
    val providerId: Uuid = Uuid.NIL,
    val providerName: String = "",
)
