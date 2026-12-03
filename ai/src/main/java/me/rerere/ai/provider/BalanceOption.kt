package me.rerere.ai.provider

import kotlinx.serialization.Serializable

@Serializable
data class BalanceOption(
    val enabled: Boolean = false,
    val apiPath: String = "/credits",
    val resultPath: String = "data.total_usage",
)
