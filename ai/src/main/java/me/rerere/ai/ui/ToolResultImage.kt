package me.rerere.ai.ui

import kotlinx.serialization.Serializable

@Serializable
data class ToolResultImage(
    val url: String = "",
    val mimeType: String = "image/jpeg",
    val title: String? = null,
    val sourceUrl: String? = null,
    val markdownImage: String? = null,
    val originTool: String? = null,
)
