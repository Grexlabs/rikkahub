package me.rerere.ai.ui

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
sealed class UIMessageAnnotation {
    @Serializable
    @SerialName("url_citation")
    data class UrlCitation(
        val title: String,
        val url: String
    ) : UIMessageAnnotation()

    @Serializable
    data class OcrActivity(
        val source: Source,
        val fileName: String? = null,
        val pageNumbers: List<Int> = emptyList(),
    ) : UIMessageAnnotation() {
        @Serializable
        enum class Source {
            @SerialName("image")
            IMAGE,

            @SerialName("pdf")
            PDF,
        }
    }
}
